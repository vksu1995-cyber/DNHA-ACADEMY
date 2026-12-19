package com.example.ui.viewmodel

import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.viewModelScope
import com.example.data.local.TmsVehVikas1MasterData
import com.example.data.model.DatasetImportHistory
import com.example.data.model.UserAccount
import com.example.data.model.UserPermissionProfile
import com.example.data.model.VehicleDatasetBackup
import com.example.data.model.VehicleRecord
import com.example.data.repository.AuthRepository
import com.example.data.repository.ImportSummary
import com.example.data.repository.ParsedRecordPreview
import com.example.data.repository.VehicleRepository
import com.example.data.util.ImportValidationReport
import com.example.data.util.MasterDatasetValidator
import com.example.data.util.ReconciliationReport
import com.example.data.util.ReplacementCompletionReport
import com.example.data.util.VehicleReconciliationEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class AdminUiState(
    val selectedTab: Int = 0, // 0: Search & Inspect, 1: Member Directory, 2: Upload Data, 3: Permissions, 4: Database Operations
    val isProcessing: Boolean = false,
    val isParsing: Boolean = false,
    val parsingStatus: String? = null,
    val fileTypeDetected: String? = null,
    val actionMessage: String? = null,
    val errorMessage: String? = null,
    val lastImportSummary: ImportSummary? = null,
    val lastReplacementReport: ReplacementCompletionReport? = null,
    val validationReport: ImportValidationReport? = null,
    val reconciliationReport: ReconciliationReport? = null,
    val emptyRowsSkipped: Int = 0,
    val recordBeingEdited: VehicleRecord? = null,
    val uploadedFileName: String? = null,
    val uploadedFileContent: String? = null,
    val parsedPreviewRows: List<ParsedRecordPreview> = emptyList(),
    val parsedRecordsToImport: List<VehicleRecord> = emptyList(),
    val savingPermissionUid: String? = null
)

class AdminViewModel(
    private val vehicleRepository: VehicleRepository,
    private val authRepository: AuthRepository
) : ViewModel() {

    private val _uiState = MutableStateFlow(AdminUiState())
    val uiState: StateFlow<AdminUiState> = _uiState.asStateFlow()

    val normalUsers: StateFlow<List<UserAccount>> = authRepository.getNormalUsersFlow().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val allUserPermissions: StateFlow<List<UserPermissionProfile>> = authRepository.allUserPermissionsFlow

    val allRecords: StateFlow<List<VehicleRecord>> = vehicleRepository.getAllRecordsFlow().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val backups: StateFlow<List<VehicleDatasetBackup>> = vehicleRepository.getBackupsFlow().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    val importHistory: StateFlow<List<DatasetImportHistory>> = vehicleRepository.getImportHistoryFlow().stateIn(
        scope = viewModelScope,
        started = SharingStarted.WhileSubscribed(5000),
        initialValue = emptyList()
    )

    fun setSelectedTab(index: Int) {
        _uiState.update { it.copy(selectedTab = index, actionMessage = null, errorMessage = null) }
    }

    fun saveUserPermissions(profile: UserPermissionProfile) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    savingPermissionUid = profile.uid,
                    actionMessage = null,
                    errorMessage = null
                )
            }
            val result = authRepository.saveUserPermissionProfile(profile)
            if (result.isSuccess) {
                val targetName = profile.displayName.ifBlank { profile.uid }
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        savingPermissionUid = null,
                        actionMessage = "Saved permissions for $targetName."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        savingPermissionUid = null,
                        errorMessage = "Failed to save permissions: ${result.exceptionOrNull()?.message ?: "Permission denied"}"
                    )
                }
            }
        }
    }

    fun setColumnPermission(user: UserAccount, columnKey: String, enabled: Boolean) {
        viewModelScope.launch {
            val result = authRepository.updateColumnPermission(
                userId = user.userId,
                columnKey = columnKey,
                enabled = enabled,
                currentUser = user
            )
            if (result.isSuccess) {
                val fieldLabel = when (columnKey) {
                    "showName" -> "Member Name"
                    "showMemberNo" -> "Member No"
                    "showMobile" -> "Mobile Number"
                    "showDepartment" -> "Department"
                    "showBusRoute" -> "Bus Route Access"
                    "showTransportHelpDesk" -> "Transport Help Desk Access"
                    "showAiAssistant" -> "🤖 AI Assistant Access"
                    "showHamburgerMenu" -> "Hamburger Menu"
                    "showAllTeamMembers" -> "All Team Members"
                    "showHelpMenu" -> "Help Menu"
                    else -> columnKey
                }
                _uiState.update {
                    it.copy(
                        actionMessage = "Updated ${user.userId}: $fieldLabel = ${if (enabled) "ENABLED" else "RESTRICTED"}"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(errorMessage = "Failed to update permission: ${result.exceptionOrNull()?.message}")
                }
            }
        }
    }

    fun setAllPermissionsForUser(userId: String, enabled: Boolean) {
        viewModelScope.launch {
            val result = authRepository.setAllPermissionsForUser(userId, enabled)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        actionMessage = "${if (enabled) "Granted all field" else "Restricted all optional"} permissions for $userId"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(errorMessage = "Failed to update permissions: ${result.exceptionOrNull()?.message}")
                }
            }
        }
    }

    /**
     * Parses binary file (PDF .pdf, Excel .xlsx, CSV, TSV) into a staging dataset and runs
     * full pre-import validation before any database change occurs.
     */
    fun processUploadedFile(fileName: String, fileBytes: ByteArray) {
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isParsing = true,
                    parsingStatus = "Inspecting & validating all blocks in $fileName...",
                    uploadedFileName = fileName,
                    errorMessage = null,
                    actionMessage = null,
                    lastReplacementReport = null
                )
            }

            try {
                val parseResult = com.example.data.util.FileParserManager.parseFile(fileName, fileBytes)

                if (parseResult.errorMessage != null && parseResult.records.isEmpty()) {
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            parsingStatus = null,
                            errorMessage = parseResult.errorMessage,
                            parsedPreviewRows = emptyList(),
                            parsedRecordsToImport = emptyList(),
                            validationReport = null,
                            reconciliationReport = null,
                            emptyRowsSkipped = 0
                        )
                    }
                } else {
                    val activeOldRecords = vehicleRepository.getAllRecordsSnapshot()
                    val reconciled = VehicleReconciliationEngine.reconcile(
                        oldRecords = activeOldRecords,
                        newRecords = parseResult.records,
                        sourceFileName = fileName
                    )
                    val stagedList = reconciled.reconciledRecords
                    val report = MasterDatasetValidator.validateStagingDataset(
                        records = stagedList,
                        sourceFileName = fileName,
                        emptyRowsSkipped = parseResult.emptyRowsSkipped
                    )
                    val previews = stagedList.mapIndexed { idx, rec ->
                        ParsedRecordPreview(
                            lineIndex = idx + 1,
                            pageNumber = rec.pageNumber,
                            rawVehicleNumber = rec.rawVehicleNumber,
                            teamMemberNumber = rec.teamMemberNumber,
                            teamMemberName = rec.teamMemberName,
                            mobileNumber = rec.mobileNumber,
                            department = rec.department,
                            isValid = rec.rawVehicleNumber.isNotBlank(),
                            validationMessage = if (rec.needsReview) "Review: ${rec.reviewNotes}" else "Validated",
                            vehicleCategory = rec.vehicleCategory,
                            sourceBlock = rec.sourceBlock,
                            needsReview = rec.needsReview
                        )
                    }
                    _uiState.update {
                        it.copy(
                            isParsing = false,
                            parsingStatus = null,
                            fileTypeDetected = parseResult.fileType,
                            parsedPreviewRows = previews,
                            parsedRecordsToImport = stagedList,
                            validationReport = report,
                            reconciliationReport = reconciled.report,
                            emptyRowsSkipped = parseResult.emptyRowsSkipped,
                            actionMessage = "Reconciled ${stagedList.size} records from '$fileName' against ${activeOldRecords.size} active records (${report.pageCoverageSummary}).",
                            errorMessage = if (report.blockingErrors.isNotEmpty()) report.blockingErrors.joinToString(" ") else null
                        )
                    }
                }
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isParsing = false,
                        parsingStatus = null,
                        errorMessage = "Error parsing file: ${e.message}",
                        parsedPreviewRows = emptyList(),
                        parsedRecordsToImport = emptyList(),
                        validationReport = null,
                        reconciliationReport = null
                    )
                }
            }
        }
    }

    /**
     * Re-runs pre-import validation on the currently staged records.
     */
    fun revalidateStagedRecords() {
        val state = _uiState.value
        val records = state.parsedRecordsToImport
        if (records.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No staged records to validate. Upload a PDF first.") }
            return
        }
        val fileName = state.uploadedFileName ?: "Staged_Dataset"
        val report = MasterDatasetValidator.validateStagingDataset(
            records = records,
            sourceFileName = fileName,
            emptyRowsSkipped = state.emptyRowsSkipped
        )
        _uiState.update {
            it.copy(
                validationReport = report,
                actionMessage = if (report.isReadyForReplacement) {
                    "Validation passed: ${report.totalExtracted} records ready (${report.manualReviewRecords.size} flagged for manual review)."
                } else null,
                errorMessage = if (report.blockingErrors.isNotEmpty()) report.blockingErrors.joinToString(" ") else null
            )
        }
    }

    /**
     * Creates a verified restorable backup of the currently active vehicle master dataset.
     */
    fun createManualBackup() {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, actionMessage = null) }
            val result = vehicleRepository.createVerifiedBackup("Manual Admin Backup")
            if (result.isSuccess) {
                val backup = result.getOrNull()
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        actionMessage = "Backup #${backup?.id} created and verified (${backup?.recordCount ?: 0} records restorable)."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "Backup failed: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    /**
     * Executes the safe transactional full master replacement using the validated staging dataset.
     * Backs up & verifies old data first, replaces atomically inside Room transaction, verifies count & content,
     * and automatically rolls back on any error.
     */
    fun replaceExistingDatasetWithStaged() {
        val state = _uiState.value
        val records = state.parsedRecordsToImport
        val fileName = state.uploadedFileName ?: "Uploaded_PDF"

        if (records.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No validated staging records ready for replacement.") }
            return
        }

        val currentReport = state.validationReport ?: MasterDatasetValidator.validateStagingDataset(
            records = records,
            sourceFileName = fileName,
            emptyRowsSkipped = state.emptyRowsSkipped
        )
        if (!currentReport.isReadyForReplacement) {
            _uiState.update {
                it.copy(errorMessage = "Replacement blocked by validation: ${currentReport.blockingErrors.joinToString(" ")}")
            }
            return
        }

        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isProcessing = true,
                    errorMessage = null,
                    actionMessage = null,
                    lastReplacementReport = null
                )
            }
            val result = vehicleRepository.replaceMasterDatasetSafely(
                stagedRecords = records,
                sourceFileName = fileName,
                emptyRowsSkipped = state.emptyRowsSkipped
            )
            if (result.isSuccess) {
                val report = result.getOrNull()
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastReplacementReport = report,
                        actionMessage = report?.statusMessage ?: "Master dataset replaced successfully."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "Replacement failed & rolled back safely: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    /**
     * Restores a previous verified backup snapshot into the active database.
     */
    fun restoreFromBackup(backupId: Long) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, actionMessage = null) }
            val result = vehicleRepository.restoreFromBackup(backupId)
            if (result.isSuccess) {
                val count = result.getOrDefault(0)
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        actionMessage = "Restored Backup #$backupId successfully ($count verified records active)."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "Restore failed: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    fun setUploadedFile(fileName: String, content: String) {
        viewModelScope.launch {
            val (records, preview) = com.example.data.util.FileParserManager.parseCsvOrText(content, fileName)
            val activeOldRecords = vehicleRepository.getAllRecordsSnapshot()
            val reconciled = VehicleReconciliationEngine.reconcile(
                oldRecords = activeOldRecords,
                newRecords = records,
                sourceFileName = fileName
            )
            val report = MasterDatasetValidator.validateStagingDataset(reconciled.reconciledRecords, fileName)
            _uiState.update {
                it.copy(
                    uploadedFileName = fileName,
                    uploadedFileContent = content,
                    parsedPreviewRows = preview,
                    parsedRecordsToImport = reconciled.reconciledRecords,
                    validationReport = report,
                    reconciliationReport = reconciled.report,
                    emptyRowsSkipped = 0,
                    fileTypeDetected = "Delimited Text",
                    actionMessage = "Loaded & reconciled '$fileName'! Found ${reconciled.reconciledRecords.size} records for preview.",
                    errorMessage = null
                )
            }
        }
    }

    fun clearUploadedFile() {
        _uiState.update {
            it.copy(
                uploadedFileName = null,
                uploadedFileContent = null,
                parsedPreviewRows = emptyList(),
                parsedRecordsToImport = emptyList(),
                validationReport = null,
                reconciliationReport = null,
                emptyRowsSkipped = 0,
                fileTypeDetected = null,
                actionMessage = null,
                errorMessage = null
            )
        }
    }

    /**
     * Appends already parsed records directly into Room database.
     */
    fun importParsedRecords(updateDuplicates: Boolean) {
        val records = _uiState.value.parsedRecordsToImport
        if (records.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "No valid records to import. Please upload a file with data.") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, lastImportSummary = null) }
            val summary = vehicleRepository.importRecords(records, updateDuplicates)
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    lastImportSummary = summary,
                    actionMessage = "Append import completed! Added: ${summary.addedCount}, Updated: ${summary.updatedCount}, Skipped: ${summary.skippedDuplicates}"
                )
            }
        }
    }

    fun addSingleRecord(
        page: Int,
        veh: String,
        memberNo: String,
        name: String,
        phone: String,
        dept: String,
        onSuccess: () -> Unit
    ) {
        if (veh.isBlank() || name.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Vehicle Number and Member Name are required") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val record = com.example.data.local.InitialDataSeeder.createRecord(
                page = page,
                veh = veh,
                memberNo = memberNo,
                memberName = name,
                contact = phone,
                dept = dept
            )
            val result = vehicleRepository.addRecord(record)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        actionMessage = "Vehicle record '$veh' added successfully on Page $page!"
                    )
                }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "Failed to add record: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    fun updateRecord(record: VehicleRecord, onSuccess: () -> Unit) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val result = vehicleRepository.updateRecord(record)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        actionMessage = "Record ID #${record.id} (${record.rawVehicleNumber}) updated successfully!",
                        recordBeingEdited = null
                    )
                }
                onSuccess()
            } else {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "Failed to update record: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    fun deleteRecord(record: VehicleRecord) {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val result = vehicleRepository.deleteRecord(record)
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        actionMessage = "Deleted record for ${record.rawVehicleNumber} (Page ${record.pageNumber})"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "Failed to delete record: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    fun importRawData(content: String, updateDuplicates: Boolean) {
        if (content.isBlank()) {
            _uiState.update { it.copy(errorMessage = "Please enter data or upload a file first") }
            return
        }

        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, lastImportSummary = null) }
            val summary = vehicleRepository.importRawContent(content, updateDuplicates)
            _uiState.update {
                it.copy(
                    isProcessing = false,
                    lastImportSummary = summary,
                    actionMessage = "Import completed! Added: ${summary.addedCount}, Updated: ${summary.updatedCount}, Skipped: ${summary.skippedDuplicates}"
                )
            }
        }
    }

    /**
     * Safely replaces the active database with the verified official TMS VEH VIKAS 1.pdf dataset
     * after creating a verified backup of the current records.
     */
    fun resetToDefaultDataset() {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null, lastReplacementReport = null) }
            val officialRecords = TmsVehVikas1MasterData.getAllRecords()
            val result = vehicleRepository.replaceMasterDatasetSafely(
                stagedRecords = officialRecords,
                sourceFileName = TmsVehVikas1MasterData.SOURCE_FILE_NAME,
                emptyRowsSkipped = TmsVehVikas1MasterData.EMPTY_PAGE_ONLY_ROWS_SKIPPED
            )
            if (result.isSuccess) {
                val report = result.getOrNull()
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        lastReplacementReport = report,
                        actionMessage = "Official '${TmsVehVikas1MasterData.SOURCE_FILE_NAME}' restored (${report?.verifiedCount ?: officialRecords.size} verified records, Pages 1–155)."
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "Restore official dataset failed: ${result.exceptionOrNull()?.message}"
                    )
                }
            }
        }
    }

    fun syncAllRecordsToCloud() {
        viewModelScope.launch {
            _uiState.update { it.copy(isProcessing = true, errorMessage = null) }
            val result = vehicleRepository.syncAllLocalToCloud()
            if (result.isSuccess) {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        actionMessage = "Successfully synced ${result.getOrDefault(0)} records to Central Cloud Database!"
                    )
                }
            } else {
                _uiState.update {
                    it.copy(
                        isProcessing = false,
                        errorMessage = "Cloud sync warning: ${result.exceptionOrNull()?.message ?: "Check internet/credentials"}"
                    )
                }
            }
        }
    }

    fun restartCloudSync() {
        vehicleRepository.restartCloudSync()
    }

    fun setRecordBeingEdited(record: VehicleRecord?) {
        _uiState.update { it.copy(recordBeingEdited = record) }
    }

    fun reportFileError(message: String) {
        _uiState.update { it.copy(isParsing = false, errorMessage = message) }
    }

    fun clearMessages() {
        _uiState.update { it.copy(actionMessage = null, errorMessage = null) }
    }
}

class AdminViewModelFactory(
    private val vehicleRepository: VehicleRepository,
    private val authRepository: AuthRepository
) : ViewModelProvider.Factory {
    @Suppress("UNCHECKED_CAST")
    override fun <T : ViewModel> create(modelClass: Class<T>): T {
        return AdminViewModel(vehicleRepository, authRepository) as T
    }
}
