package com.example.data.repository

import androidx.room.withTransaction
import com.example.data.cloud.CloudSyncManager
import com.example.data.cloud.CloudSyncStatus
import com.example.data.local.AppDatabase
import com.example.data.local.MasterDatasetDao
import com.example.data.local.VehicleDao
import com.example.data.model.DatasetImportHistory
import com.example.data.model.VehicleDatasetBackup
import com.example.data.model.VehicleRecord
import com.example.data.util.MasterDatasetValidator
import com.example.data.util.ReplacementCompletionReport
import com.example.data.util.VehicleNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

data class ParsedRecordPreview(
    val lineIndex: Int,
    val pageNumber: Int,
    val rawVehicleNumber: String,
    val teamMemberNumber: String,
    val teamMemberName: String,
    val mobileNumber: String,
    val department: String,
    val isValid: Boolean,
    val validationMessage: String = "",
    val vehicleCategory: String = "",
    val sourceBlock: Int = 0,
    val needsReview: Boolean = false
)

data class ImportSummary(
    val totalProcessed: Int,
    val addedCount: Int,
    val updatedCount: Int,
    val skippedDuplicates: Int,
    val warnings: List<String>
)

class VehicleRepository(
    private val vehicleDao: VehicleDao,
    val cloudSyncManager: CloudSyncManager? = null,
    private val masterDatasetDao: MasterDatasetDao? = null,
    private val appDatabase: AppDatabase? = null
) {

    val cloudSyncStatus: StateFlow<CloudSyncStatus>? = cloudSyncManager?.syncStatus

    fun getAllRecordsFlow(): Flow<List<VehicleRecord>> = vehicleDao.getAllRecordsFlow()

    suspend fun getAllRecordsSnapshot(): List<VehicleRecord> = withContext(Dispatchers.IO) {
        vehicleDao.getAllRecords()
    }

    fun getRecordCountFlow(): Flow<Int> = vehicleDao.getRecordCountFlow()

    fun getBackupsFlow(): Flow<List<VehicleDatasetBackup>> =
        masterDatasetDao?.getAllBackupsFlow() ?: flowOf(emptyList())

    fun getImportHistoryFlow(): Flow<List<DatasetImportHistory>> =
        masterDatasetDao?.getAllImportHistoryFlow() ?: flowOf(emptyList())

    suspend fun syncAllLocalToCloud(): Result<Int> = withContext(Dispatchers.IO) {
        cloudSyncManager?.syncAllLocalToCloud() ?: Result.success(0)
    }

    fun restartCloudSync() {
        cloudSyncManager?.startRealtimeListeners(forceReattach = true)
    }

    suspend fun verifyManualSync(): Result<Int> = withContext(Dispatchers.IO) {
        cloudSyncManager?.verifyServerSync() ?: Result.success(vehicleDao.getRecordCount())
    }

    /**
     * Parses content into preview rows for live table display before importing.
     */
    fun parsePreviewRows(content: String): List<ParsedRecordPreview> {
        val lines = content.lines().filter { it.isNotBlank() }
        val previews = mutableListOf<ParsedRecordPreview>()

        for ((index, line) in lines.withIndex()) {
            val trimmed = line.trim()
            if (trimmed.startsWith("Page", ignoreCase = true) ||
                trimmed.startsWith("SN", ignoreCase = true) ||
                trimmed.startsWith("S.No", ignoreCase = true)
            ) {
                continue
            }

            val tokens = when {
                trimmed.contains(",") -> trimmed.split(",").map { it.trim().trim('"', '\'') }
                trimmed.contains("\t") -> trimmed.split("\t").map { it.trim() }
                trimmed.contains("|") -> trimmed.split("|").map { it.trim() }
                else -> trimmed.split("\\s{2,}".toRegex()).map { it.trim() }
            }

            if (tokens.size < 2) {
                previews.add(
                    ParsedRecordPreview(
                        lineIndex = index + 1,
                        pageNumber = 1,
                        rawVehicleNumber = trimmed,
                        teamMemberNumber = "",
                        teamMemberName = "",
                        mobileNumber = "",
                        department = "",
                        isValid = false,
                        validationMessage = "Insufficient columns"
                    )
                )
                continue
            }

            val page = tokens.getOrNull(0)?.toIntOrNull() ?: 1
            val veh = tokens.getOrNull(1) ?: ""
            val memberNo = tokens.getOrNull(2) ?: ""
            val memberName = tokens.getOrNull(3) ?: ""
            val mobile = tokens.getOrNull(4) ?: ""
            val dept = tokens.getOrNull(5) ?: ""

            val isValid = veh.isNotBlank()
            val msg = if (!isValid) "Missing vehicle number" else "Ready to import"

            previews.add(
                ParsedRecordPreview(
                    lineIndex = index + 1,
                    pageNumber = page,
                    rawVehicleNumber = veh,
                    teamMemberNumber = memberNo,
                    teamMemberName = memberName,
                    mobileNumber = mobile,
                    department = dept,
                    isValid = isValid,
                    validationMessage = msg
                )
            )
        }
        return previews
    }

    /**
     * Intelligent search tailored to user access level and search mode.
     * Supports:
     * - Vehicle Number & Last 4 Digits (all users)
     * - Page Number (explicit "Page 152" / "P152" or numeric page match in full search)
     * - Team Member Number, Team Member Name, Contact Number, Department (when permitted / Admin)
     * Always returns ALL matching records including legitimate duplicates.
     */
    fun searchVehicles(
        query: String,
        onlyVehicleNumbers: Boolean = true,
        onlyNames: Boolean = false
    ): Flow<List<VehicleRecord>> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return vehicleDao.getAllRecordsFlow()
        }

        val explicitPage = VehicleNormalizer.isExplicitPageQuery(cleanQuery)
        val explicitCategory = VehicleNormalizer.extractExplicitCategoryQuery(cleanQuery)

        return vehicleDao.getAllRecordsFlow().map { records ->
            records.filter { record ->
                if (explicitPage) {
                    VehicleNormalizer.matchesPageNumber(record.pageNumber, cleanQuery)
                } else if (explicitCategory != null) {
                    record.vehicleCategory.equals(explicitCategory, ignoreCase = true)
                } else if (onlyNames) {
                    VehicleNormalizer.matchesName(record.teamMemberName, cleanQuery) ||
                        VehicleNormalizer.matchesTeamMember(
                            record.teamMemberNumber,
                            record.teamMemberName,
                            record.mobileNumber,
                            record.department,
                            cleanQuery
                        ) ||
                        VehicleNormalizer.matchesPageNumber(record.pageNumber, cleanQuery)
                } else if (onlyVehicleNumbers) {
                    VehicleNormalizer.matchesVehicle(
                        record.rawVehicleNumber,
                        record.normalizedVehicles,
                        cleanQuery
                    )
                } else {
                    VehicleNormalizer.matchesVehicle(
                        record.rawVehicleNumber,
                        record.normalizedVehicles,
                        cleanQuery
                    ) || VehicleNormalizer.matchesTeamMember(
                        record.teamMemberNumber,
                        record.teamMemberName,
                        record.mobileNumber,
                        record.department,
                        cleanQuery
                    ) || VehicleNormalizer.matchesPageNumber(record.pageNumber, cleanQuery) ||
                        record.vehicleCategory.equals(cleanQuery, ignoreCase = true)
                }
            }
        }
    }

    /**
     * STEP 1 & 2: Creates a complete JSON backup of the active vehicle dataset and verifies
     * that it can be deserialized back with exact record count.
     */
    suspend fun createVerifiedBackup(sourceLabel: String): Result<VehicleDatasetBackup> =
        withContext(Dispatchers.IO) {
            try {
                val dao = masterDatasetDao
                    ?: return@withContext Result.failure(IllegalStateException("Backup DAO unavailable"))
                val existing = vehicleDao.getAllRecords()
                val json = MasterDatasetValidator.serializeRecordsToJson(existing)
                val decoded = MasterDatasetValidator.deserializeRecordsFromJson(json)
                if (decoded.size != existing.size) {
                    return@withContext Result.failure(
                        IllegalStateException("Backup verification failed: expected ${existing.size}, decoded ${decoded.size}")
                    )
                }
                val backup = VehicleDatasetBackup(
                    sourceLabel = sourceLabel,
                    recordCount = existing.size,
                    payloadJson = json,
                    verifiedReadable = true
                )
                val id = dao.insertBackup(backup)
                val stored = dao.getBackupById(id)
                    ?: return@withContext Result.failure(IllegalStateException("Saved backup could not be read back"))
                val verifyStored = MasterDatasetValidator.deserializeRecordsFromJson(stored.payloadJson)
                if (verifyStored.size != existing.size) {
                    return@withContext Result.failure(IllegalStateException("Persisted backup failed readability check"))
                }
                Result.success(stored)
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    /**
     * Executes the complete 10-step Safe Master Data Replacement:
     * 1. Validates staged records (blocks replacement if unreadable or empty)
     * 2. Creates & verifies a restorable backup of existing vehicle records
     * 3. Prepares normalized/annotated staging records
     * 4. Runs atomic Room transaction: delete old records -> insert validated records -> verify count & content
     * 5. Rolls back automatically on any mismatch or error
     * 6. Records full Import Completion Report into `import_history`
     * 7. Replaces cloud vehicle records if Firestore is connected
     */
    suspend fun replaceMasterDatasetSafely(
        stagedRecords: List<VehicleRecord>,
        sourceFileName: String,
        emptyRowsSkipped: Int = 0
    ): Result<ReplacementCompletionReport> = withContext(Dispatchers.IO) {
        val validation = MasterDatasetValidator.validateStagingDataset(
            records = stagedRecords,
            sourceFileName = sourceFileName,
            emptyRowsSkipped = emptyRowsSkipped
        )
        if (!validation.isReadyForReplacement) {
            return@withContext Result.failure(
                IllegalArgumentException(validation.blockingErrors.joinToString(" "))
            )
        }

        val preparedStaging = stagedRecords.map { rec ->
            val normalized = rec.normalizedVehicles.ifBlank {
                VehicleNormalizer.getNormalizedStorageString(rec.rawVehicleNumber)
            }
            val label = rec.vehicleLabel.ifBlank {
                VehicleNormalizer.extractVehicleLabel(rec.rawVehicleNumber)
            }
            val annotated = MasterDatasetValidator.annotateReviewFlags(
                rec.copy(
                    id = 0,
                    normalizedVehicles = normalized,
                    vehicleLabel = label,
                    sourceFileName = sourceFileName
                )
            )
            val resolvedDocId = annotated.cloudDocId.ifBlank {
                cloudSyncManager?.resolveVehicleDocId(annotated) ?: ""
            }
            annotated.copy(cloudDocId = resolvedDocId)
        }

        val previousRecords = vehicleDao.getAllRecords()
        var backupId: Long? = null

        // STEP 1 & 2: Backup & Verify Backup Readability before deleting anything
        if (masterDatasetDao != null) {
            val backupResult = createVerifiedBackup(
                sourceLabel = "Backup before importing $sourceFileName (${previousRecords.size} records)"
            )
            if (backupResult.isFailure) {
                return@withContext Result.failure(
                    IllegalStateException(
                        "Replacement aborted: could not verify backup (${backupResult.exceptionOrNull()?.message})"
                    )
                )
            }
            backupId = backupResult.getOrNull()?.id
        }

        // STEP 4-10: Atomic Transactional Replacement with Verification & Automatic Rollback
        try {
            val db = appDatabase
            if (db != null) {
                db.withTransaction {
                    vehicleDao.deleteAllRecords()
                    vehicleDao.insertRecords(preparedStaging)
                    val persisted = vehicleDao.getAllRecords()
                    val (matches, verifyMsg) = MasterDatasetValidator.verifyPersistedMatchesStaging(
                        staging = preparedStaging,
                        persisted = persisted
                    )
                    if (!matches) {
                        throw IllegalStateException("Post-import verification failed: $verifyMsg")
                    }
                }
            } else {
                // Fallback when running unit tests with a standalone DAO
                vehicleDao.deleteAllRecords()
                vehicleDao.insertRecords(preparedStaging)
                val persisted = vehicleDao.getAllRecords()
                val (matches, verifyMsg) = MasterDatasetValidator.verifyPersistedMatchesStaging(
                    staging = preparedStaging,
                    persisted = persisted
                )
                if (!matches) {
                    vehicleDao.deleteAllRecords()
                    vehicleDao.insertRecords(previousRecords)
                    throw IllegalStateException("Post-import verification failed (rolled back): $verifyMsg")
                }
            }

            val finalVerifiedCount = vehicleDao.getRecordCount()
            val completedAt = System.currentTimeMillis()

            // Log verified completion into Import History
            masterDatasetDao?.insertImportHistory(
                DatasetImportHistory(
                    importedAt = completedAt,
                    sourceFileName = sourceFileName,
                    operationType = "REPLACE",
                    totalExtracted = validation.totalExtracted,
                    totalImported = preparedStaging.size,
                    verifiedCount = finalVerifiedCount,
                    incompleteCount = validation.incompleteRecords.size,
                    duplicateCount = validation.duplicateRecordsTotalMatches,
                    reviewRequiredCount = validation.manualReviewRecords.size,
                    skippedCount = emptyRowsSkipped,
                    blockCountsSummary = validation.blockCountsSummary,
                    categoryCountsSummary = validation.categoryCountsSummary,
                    pageCoverage = validation.pageCoverageSummary,
                    backupId = backupId,
                    status = "COMPLETED",
                    notes = "Replaced ${previousRecords.size} old records with $finalVerifiedCount verified records from $sourceFileName."
                )
            )

            // Await Cloud Firestore replacement if cloud sync is active; rollback local changes if cloud write fails
            if (cloudSyncManager != null) {
                val cloudResult = cloudSyncManager.replaceAllCloudRecords(preparedStaging)
                if (cloudResult.isFailure) {
                    val rollbackDb = appDatabase
                    if (rollbackDb != null) {
                        rollbackDb.withTransaction {
                            vehicleDao.deleteAllRecords()
                            if (previousRecords.isNotEmpty()) vehicleDao.insertRecords(previousRecords)
                        }
                    } else {
                        vehicleDao.deleteAllRecords()
                        if (previousRecords.isNotEmpty()) vehicleDao.insertRecords(previousRecords)
                    }
                    throw cloudResult.exceptionOrNull()
                        ?: IllegalStateException("Cloud database sync failed during master replacement")
                }
            }

            Result.success(
                ReplacementCompletionReport(
                    sourceFileName = sourceFileName,
                    completedAt = completedAt,
                    backupId = backupId,
                    previousRecordCount = previousRecords.size,
                    extractedCount = validation.totalExtracted,
                    importedCount = preparedStaging.size,
                    verifiedCount = finalVerifiedCount,
                    incompleteCount = validation.incompleteRecords.size,
                    reviewRequiredCount = validation.manualReviewRecords.size,
                    duplicateVehicleCount = validation.duplicateVehicleTokens.size,
                    duplicateMemberCount = validation.duplicateTeamMemberNumbers.size,
                    skippedCount = emptyRowsSkipped,
                    blockCountsSummary = validation.blockCountsSummary,
                    categoryCountsSummary = validation.categoryCountsSummary,
                    pageCoverage = validation.pageCoverageSummary,
                    rolledBack = false,
                    statusMessage = "Replacement verified: $finalVerifiedCount/${validation.totalExtracted} records active. Previous dataset safely backed up."
                )
            )
        } catch (e: Exception) {
            masterDatasetDao?.insertImportHistory(
                DatasetImportHistory(
                    sourceFileName = sourceFileName,
                    operationType = "REPLACE",
                    totalExtracted = validation.totalExtracted,
                    totalImported = 0,
                    verifiedCount = 0,
                    incompleteCount = validation.incompleteRecords.size,
                    duplicateCount = validation.duplicateRecordsTotalMatches,
                    reviewRequiredCount = validation.manualReviewRecords.size,
                    skippedCount = emptyRowsSkipped,
                    blockCountsSummary = validation.blockCountsSummary,
                    categoryCountsSummary = validation.categoryCountsSummary,
                    pageCoverage = validation.pageCoverageSummary,
                    backupId = backupId,
                    status = "ROLLED_BACK",
                    notes = "Automatic rollback triggered: ${e.message}"
                )
            )
            Result.failure(e)
        }
    }

    /**
     * Restores the active master vehicle dataset from a verified backup snapshot inside a transaction.
     */
    suspend fun restoreFromBackup(backupId: Long): Result<Int> = withContext(Dispatchers.IO) {
        try {
            val dao = masterDatasetDao
                ?: return@withContext Result.failure(IllegalStateException("Backup storage unavailable"))
            val backup = dao.getBackupById(backupId)
                ?: return@withContext Result.failure(IllegalArgumentException("Backup #$backupId not found"))
            val restoredRecords = MasterDatasetValidator.deserializeRecordsFromJson(backup.payloadJson)
            if (restoredRecords.size != backup.recordCount) {
                return@withContext Result.failure(
                    IllegalStateException("Backup integrity check failed (expected ${backup.recordCount}, found ${restoredRecords.size})")
                )
            }

            val previousForRollback = vehicleDao.getAllRecords()
            val preparedRestored = restoredRecords.map { rec ->
                val resolvedId = rec.cloudDocId.ifBlank {
                    cloudSyncManager?.resolveVehicleDocId(rec) ?: ""
                }
                rec.copy(cloudDocId = resolvedId)
            }

            if (cloudSyncManager != null) {
                val cloudResult = cloudSyncManager.replaceAllCloudRecords(preparedRestored)
                if (cloudResult.isFailure) {
                    return@withContext Result.failure(
                        cloudResult.exceptionOrNull()
                            ?: IllegalStateException("Cloud database restore failed")
                    )
                }
            }

            val db = appDatabase
            if (db != null) {
                db.withTransaction {
                    vehicleDao.deleteAllRecords()
                    if (preparedRestored.isNotEmpty()) {
                        vehicleDao.insertRecords(preparedRestored)
                    }
                    val count = vehicleDao.getRecordCount()
                    if (count != preparedRestored.size) {
                        throw IllegalStateException("Restore verification failed: expected ${preparedRestored.size}, got $count")
                    }
                }
            } else {
                vehicleDao.deleteAllRecords()
                if (preparedRestored.isNotEmpty()) {
                    vehicleDao.insertRecords(preparedRestored)
                }
            }

            val validation = MasterDatasetValidator.validateStagingDataset(
                records = preparedRestored,
                sourceFileName = backup.sourceLabel
            )
            dao.insertImportHistory(
                DatasetImportHistory(
                    sourceFileName = backup.sourceLabel,
                    operationType = "RESTORE",
                    totalExtracted = preparedRestored.size,
                    totalImported = preparedRestored.size,
                    verifiedCount = preparedRestored.size,
                    incompleteCount = validation.incompleteRecords.size,
                    duplicateCount = validation.duplicateRecordsTotalMatches,
                    reviewRequiredCount = validation.manualReviewRecords.size,
                    skippedCount = 0,
                    blockCountsSummary = validation.blockCountsSummary,
                    categoryCountsSummary = validation.categoryCountsSummary,
                    pageCoverage = validation.pageCoverageSummary,
                    backupId = backup.id,
                    status = "COMPLETED",
                    notes = "Restored ${preparedRestored.size} records from Backup #${backup.id} (previous ${previousForRollback.size})."
                )
            )

            Result.success(preparedRestored.size)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun addRecord(record: VehicleRecord): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val normalized = if (record.normalizedVehicles.isBlank()) {
                VehicleNormalizer.getNormalizedStorageString(record.rawVehicleNumber)
            } else {
                record.normalizedVehicles
            }
            val label = if (record.vehicleLabel.isBlank()) {
                VehicleNormalizer.extractVehicleLabel(record.rawVehicleNumber)
            } else {
                record.vehicleLabel
            }

            val toInsert = MasterDatasetValidator.annotateReviewFlags(
                record.copy(
                    normalizedVehicles = normalized,
                    vehicleLabel = label
                )
            )
            val resolvedDocId = if (cloudSyncManager != null) {
                val cloudResult = cloudSyncManager.uploadRecord(toInsert)
                if (cloudResult.isFailure) {
                    return@withContext Result.failure(
                        cloudResult.exceptionOrNull()
                            ?: IllegalStateException("Failed to save vehicle record to Cloud Database")
                    )
                }
                cloudResult.getOrNull() ?: toInsert.cloudDocId
            } else {
                toInsert.cloudDocId
            }
            val id = vehicleDao.insertRecord(toInsert.copy(cloudDocId = resolvedDocId))
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun updateRecord(record: VehicleRecord): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val normalized = VehicleNormalizer.getNormalizedStorageString(record.rawVehicleNumber)
            val label = VehicleNormalizer.extractVehicleLabel(record.rawVehicleNumber)
            val updated = MasterDatasetValidator.annotateReviewFlags(
                record.copy(normalizedVehicles = normalized, vehicleLabel = label)
            )
            val resolvedDocId = if (cloudSyncManager != null) {
                val cloudResult = cloudSyncManager.uploadRecord(updated)
                if (cloudResult.isFailure) {
                    return@withContext Result.failure(
                        cloudResult.exceptionOrNull()
                            ?: IllegalStateException("Failed to update vehicle record in Cloud Database")
                    )
                }
                cloudResult.getOrNull() ?: updated.cloudDocId
            } else {
                updated.cloudDocId
            }
            vehicleDao.updateRecord(updated.copy(cloudDocId = resolvedDocId))
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteRecord(record: VehicleRecord): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (cloudSyncManager != null) {
                val cloudResult = cloudSyncManager.deleteRecord(record)
                if (cloudResult.isFailure) {
                    return@withContext Result.failure(
                        cloudResult.exceptionOrNull()
                            ?: IllegalStateException("Failed to delete vehicle record from Cloud Database")
                    )
                }
            }
            vehicleDao.deleteRecord(record)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteRecordById(id: Long): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val record = vehicleDao.getRecordById(id)
            if (record != null && cloudSyncManager != null) {
                val cloudResult = cloudSyncManager.deleteRecord(record)
                if (cloudResult.isFailure) {
                    return@withContext Result.failure(
                        cloudResult.exceptionOrNull()
                            ?: IllegalStateException("Failed to delete vehicle record from Cloud Database")
                    )
                }
            }
            vehicleDao.deleteRecordById(id)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteAllRecords(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            vehicleDao.deleteAllRecords()
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    /**
     * Appends pre-parsed VehicleRecord items into Room with duplicate handling.
     */
    suspend fun importRecords(records: List<VehicleRecord>, updateDuplicates: Boolean = false): ImportSummary =
        withContext(Dispatchers.IO) {
            var added = 0
            var updated = 0
            var skipped = 0
            val warnings = mutableListOf<String>()
            val validRecordsToCloud = mutableListOf<VehicleRecord>()

            for ((index, record) in records.withIndex()) {
                if (record.rawVehicleNumber.isBlank()) {
                    skipped++
                    warnings.add("Row ${index + 1}: Skipped due to blank vehicle number")
                    continue
                }

                val duplicate = vehicleDao.findDuplicate(
                    record.pageNumber,
                    record.rawVehicleNumber,
                    record.teamMemberNumber,
                    record.teamMemberName
                )

                if (duplicate != null) {
                    if (updateDuplicates) {
                        val baseUpdated = MasterDatasetValidator.annotateReviewFlags(
                            duplicate.copy(
                                mobileNumber = record.mobileNumber.ifBlank { duplicate.mobileNumber },
                                department = record.department.ifBlank { duplicate.department },
                                normalizedVehicles = if (record.normalizedVehicles.isNotBlank()) record.normalizedVehicles else duplicate.normalizedVehicles,
                                vehicleLabel = if (record.vehicleLabel.isNotBlank()) record.vehicleLabel else duplicate.vehicleLabel,
                                vehicleCategory = record.vehicleCategory.ifBlank { duplicate.vehicleCategory },
                                sourceBlock = if (record.sourceBlock > 0) record.sourceBlock else duplicate.sourceBlock,
                                sourceFileName = record.sourceFileName.ifBlank { duplicate.sourceFileName }
                            )
                        )
                        val docId = baseUpdated.cloudDocId.ifBlank {
                            cloudSyncManager?.resolveVehicleDocId(baseUpdated) ?: ""
                        }
                        val updatedRecord = baseUpdated.copy(cloudDocId = docId)
                        vehicleDao.updateRecord(updatedRecord)
                        validRecordsToCloud.add(updatedRecord)
                        updated++
                    } else {
                        skipped++
                        warnings.add("Row ${index + 1}: Duplicate for Page ${record.pageNumber} - ${record.rawVehicleNumber} (${record.teamMemberName}). Skipped.")
                    }
                } else {
                    val normalized = if (record.normalizedVehicles.isBlank()) {
                        VehicleNormalizer.getNormalizedStorageString(record.rawVehicleNumber)
                    } else {
                        record.normalizedVehicles
                    }
                    val label = if (record.vehicleLabel.isBlank()) {
                        VehicleNormalizer.extractVehicleLabel(record.rawVehicleNumber)
                    } else {
                        record.vehicleLabel
                    }

                    val baseNew = MasterDatasetValidator.annotateReviewFlags(
                        record.copy(
                            normalizedVehicles = normalized,
                            vehicleLabel = label
                        )
                    )
                    val docId = baseNew.cloudDocId.ifBlank {
                        cloudSyncManager?.resolveVehicleDocId(baseNew) ?: ""
                    }
                    val newRecord = baseNew.copy(cloudDocId = docId)
                    val insertedId = vehicleDao.insertRecord(newRecord)
                    validRecordsToCloud.add(newRecord.copy(id = insertedId))
                    added++
                }
            }

            if (validRecordsToCloud.isNotEmpty() && cloudSyncManager != null) {
                val batchRes = cloudSyncManager.batchUploadRecords(validRecordsToCloud)
                if (batchRes.isFailure) {
                    warnings.add("Cloud broadcast warning: ${batchRes.exceptionOrNull()?.message ?: "Offline"}")
                }
            }

            ImportSummary(
                totalProcessed = records.size,
                addedCount = added,
                updatedCount = updated,
                skippedDuplicates = skipped,
                warnings = warnings
            )
        }

    /**
     * Parses uploaded text / CSV / TSV file content and imports records with validation & duplicate detection.
     */
    suspend fun importRawContent(content: String, updateDuplicates: Boolean = false): ImportSummary =
        withContext(Dispatchers.IO) {
            val lines = content.lines().filter { it.isNotBlank() }
            var added = 0
            var updated = 0
            var skipped = 0
            val warnings = mutableListOf<String>()

            for ((index, line) in lines.withIndex()) {
                val trimmed = line.trim()
                if (trimmed.startsWith("Page", ignoreCase = true) ||
                    trimmed.startsWith("SN", ignoreCase = true) ||
                    trimmed.startsWith("S.No", ignoreCase = true)
                ) {
                    continue
                }

                val tokens = when {
                    trimmed.contains(",") -> trimmed.split(",").map { it.trim() }
                    trimmed.contains("\t") -> trimmed.split("\t").map { it.trim() }
                    trimmed.contains("|") -> trimmed.split("|").map { it.trim() }
                    else -> trimmed.split("\\s{2,}".toRegex()).map { it.trim() }
                }

                if (tokens.size < 4) {
                    warnings.add("Line ${index + 1}: Insufficient columns (found ${tokens.size}). Skipped.")
                    skipped++
                    continue
                }

                val page = tokens.getOrNull(0)?.toIntOrNull() ?: 1
                val veh = tokens.getOrNull(1) ?: ""
                val memberNo = tokens.getOrNull(2) ?: ""
                val memberName = tokens.getOrNull(3) ?: ""
                val mobile = tokens.getOrNull(4) ?: ""
                val dept = tokens.getOrNull(5) ?: ""

                if (veh.isBlank()) {
                    warnings.add("Line ${index + 1}: Empty vehicle number. Skipped.")
                    skipped++
                    continue
                }

                val duplicate = vehicleDao.findDuplicate(page, veh, memberNo, memberName)
                if (duplicate != null) {
                    if (updateDuplicates) {
                        val updatedRecord = duplicate.copy(
                            mobileNumber = mobile.ifBlank { duplicate.mobileNumber },
                            department = dept.ifBlank { duplicate.department }
                        )
                        vehicleDao.updateRecord(updatedRecord)
                        updated++
                    } else {
                        skipped++
                        warnings.add("Line ${index + 1}: Duplicate for Page $page - $veh ($memberName). Skipped.")
                    }
                } else {
                    val newRecord = MasterDatasetValidator.annotateReviewFlags(
                        VehicleRecord(
                            pageNumber = page,
                            rawVehicleNumber = veh,
                            normalizedVehicles = VehicleNormalizer.getNormalizedStorageString(veh),
                            teamMemberNumber = memberNo,
                            teamMemberName = memberName,
                            mobileNumber = mobile,
                            department = dept,
                            vehicleLabel = VehicleNormalizer.extractVehicleLabel(veh)
                        )
                    )
                    vehicleDao.insertRecord(newRecord)
                    added++
                }
            }

            ImportSummary(
                totalProcessed = lines.size,
                addedCount = added,
                updatedCount = updated,
                skippedDuplicates = skipped,
                warnings = warnings
            )
        }
}
