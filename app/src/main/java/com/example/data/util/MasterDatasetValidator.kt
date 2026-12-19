package com.example.data.util

import com.example.data.model.VehicleRecord
import com.squareup.moshi.Moshi
import com.squareup.moshi.Types
import com.squareup.moshi.kotlin.reflect.KotlinJsonAdapterFactory

/**
 * Comprehensive Pre-Import Validation & Staging Report generated before any database replacement.
 */
data class ImportValidationReport(
    val sourceFileName: String,
    val totalExtracted: Int,
    val emptyRowsSkipped: Int,
    val recordsByBlock: Map<Int, Int>,
    val recordsByCategory: Map<String, Int>,
    val minPageNumber: Int,
    val maxPageNumber: Int,
    val uniquePagesCount: Int,
    val missingPagesInRange: List<Int>,
    val validatedCompleteCount: Int,
    val incompleteRecords: List<VehicleRecord>,
    val blankOrNaContactCount: Int,
    val duplicateVehicleTokens: Map<String, Int>,
    val duplicateTeamMemberNumbers: Map<String, Int>,
    val multiVehicleRecordsCount: Int,
    val leadingZeroVehicleCount: Int,
    val leadingZeroMemberNoCount: Int,
    val manualReviewRecords: List<VehicleRecord>,
    val blockingErrors: List<String>
) {
    val isReadyForReplacement: Boolean
        get() = blockingErrors.isEmpty() && totalExtracted > 0

    val pageCoverageSummary: String
        get() = if (totalExtracted == 0) "None"
        else "Pages $minPageNumber–$maxPageNumber ($uniquePagesCount unique)"

    val blockCountsSummary: String
        get() = if (recordsByBlock.isEmpty()) "Single Stream"
        else (1..6).filter { recordsByBlock.containsKey(it) }
            .joinToString(" | ") { "B$it: ${recordsByBlock[it] ?: 0}" }

    val categoryCountsSummary: String
        get() = listOf("VEH 1", "VEH 2", "VEH 3")
            .filter { (recordsByCategory[it] ?: 0) > 0 }
            .joinToString(" | ") { "$it: ${recordsByCategory[it] ?: 0}" }
            .ifBlank { "Unclassified: $totalExtracted" }

    val duplicateRecordsTotalMatches: Int
        get() = duplicateVehicleTokens.size + duplicateTeamMemberNumbers.size
}

/**
 * Final verified completion report produced after a safe transactional replacement.
 */
data class ReplacementCompletionReport(
    val sourceFileName: String,
    val completedAt: Long,
    val backupId: Long?,
    val previousRecordCount: Int,
    val extractedCount: Int,
    val importedCount: Int,
    val verifiedCount: Int,
    val incompleteCount: Int,
    val reviewRequiredCount: Int,
    val duplicateVehicleCount: Int,
    val duplicateMemberCount: Int,
    val skippedCount: Int,
    val blockCountsSummary: String,
    val categoryCountsSummary: String,
    val pageCoverage: String,
    val rolledBack: Boolean = false,
    val statusMessage: String = ""
)

object MasterDatasetValidator {

    private val phoneAllowedRegex = Regex("""^[\d/\s\-+]+$""")

    /**
     * Evaluates a record without modifying or inventing any original source value.
     * Returns an updated copy with accurate review flags and notes.
     */
    fun annotateReviewFlags(record: VehicleRecord): VehicleRecord {
        val issues = mutableListOf<String>()
        val veh = record.rawVehicleNumber.trim()
        val emp = record.teamMemberNumber.trim()
        val name = record.teamMemberName.trim()
        val contact = record.mobileNumber.trim()
        val dept = record.department.trim()

        if (veh.isBlank()) {
            issues.add("Missing vehicle number")
        } else if (veh.length < 4 && veh.all { it.isDigit() }) {
            issues.add("Short vehicle number ($veh)")
        }

        if (emp.isBlank()) {
            issues.add("Missing team member number")
        } else if (!emp.all { it.isDigit() }) {
            issues.add("Non-numeric team member number ($emp)")
        }

        if (name.isBlank()) {
            issues.add("Missing team member name")
        }

        if (contact.isBlank()) {
            issues.add("Blank contact number")
        } else if (contact.equals("NA", ignoreCase = true) ||
            contact.equals("#N/A", ignoreCase = true) ||
            contact.equals("N/A", ignoreCase = true)
        ) {
            issues.add("Source contact marked $contact")
        } else if (!phoneAllowedRegex.matches(contact)) {
            issues.add("Non-phone text in contact ($contact)")
        }

        if (dept.isBlank()) {
            issues.add("Missing department")
        }

        val existingExtraNote = record.reviewNotes
            .takeIf { it.contains("Block 6", ignoreCase = true) || it.contains("cropped", ignoreCase = true) }
            ?.trim()
            .orEmpty()
        if (existingExtraNote.isNotBlank() && issues.none { it.equals(existingExtraNote, ignoreCase = true) }) {
            issues.add(existingExtraNote)
        }

        val joined = issues.joinToString("; ")
        val needsReview = (record.needsReview && existingExtraNote.isNotBlank()) ||
            issues.any { issue ->
                issue.startsWith("Missing") ||
                    issue.startsWith("Non-numeric") ||
                    issue.startsWith("Non-phone") ||
                    issue.startsWith("Short vehicle") ||
                    issue.contains("cropped", ignoreCase = true)
            }

        return record.copy(
            needsReview = needsReview,
            reviewNotes = joined
        )
    }

    /**
     * Validates a staged dataset before replacing the active database.
     * Preserves legitimate duplicates and flags incomplete/unclear rows for review.
     */
    fun validateStagingDataset(
        records: List<VehicleRecord>,
        sourceFileName: String,
        emptyRowsSkipped: Int = 0
    ): ImportValidationReport {
        val blockingErrors = mutableListOf<String>()
        if (records.isEmpty()) {
            blockingErrors.add("No populated records could be extracted from '$sourceFileName'.")
        }

        val annotated = records.map { annotateReviewFlags(it) }

        val byBlock = linkedMapOf<Int, Int>()
        val byCategory = linkedMapOf<String, Int>()
        val pages = mutableSetOf<Int>()
        val vehTokenCounts = linkedMapOf<String, Int>()
        val empCounts = linkedMapOf<String, Int>()

        val incomplete = mutableListOf<VehicleRecord>()
        val reviewNeeded = mutableListOf<VehicleRecord>()
        var blankOrNaContacts = 0
        var multiVehicleCount = 0
        var leadingZeroVehCount = 0
        var leadingZeroEmpCount = 0

        for (rec in annotated) {
            if (rec.sourceBlock in 1..6) {
                byBlock[rec.sourceBlock] = (byBlock[rec.sourceBlock] ?: 0) + 1
            }
            if (rec.vehicleCategory.isNotBlank()) {
                byCategory[rec.vehicleCategory] = (byCategory[rec.vehicleCategory] ?: 0) + 1
            }
            if (rec.pageNumber > 0) {
                pages.add(rec.pageNumber)
            }

            val tokens = VehicleNormalizer.extractNumericTokens(rec.rawVehicleNumber)
            if (tokens.size > 1) {
                multiVehicleCount++
            }
            if (tokens.any { it.startsWith("0") && it.length > 1 }) {
                leadingZeroVehCount++
            }
            for (tok in tokens.distinct()) {
                vehTokenCounts[tok] = (vehTokenCounts[tok] ?: 0) + 1
            }

            val emp = rec.teamMemberNumber.trim()
            if (emp.isNotBlank()) {
                empCounts[emp] = (empCounts[emp] ?: 0) + 1
                if (emp.startsWith("0") && emp.length > 1) {
                    leadingZeroEmpCount++
                }
            }

            val contact = rec.mobileNumber.trim()
            if (contact.isBlank() ||
                contact.equals("NA", ignoreCase = true) ||
                contact.equals("#N/A", ignoreCase = true) ||
                contact.equals("N/A", ignoreCase = true)
            ) {
                blankOrNaContacts++
            }

            val isIncomplete = rec.rawVehicleNumber.isBlank() ||
                rec.teamMemberNumber.isBlank() ||
                rec.teamMemberName.isBlank() ||
                rec.department.isBlank()
            if (isIncomplete) {
                incomplete.add(rec)
            }
            if (rec.needsReview) {
                reviewNeeded.add(rec)
            }
        }

        val minPage = pages.minOrNull() ?: 0
        val maxPage = pages.maxOrNull() ?: 0
        val missingPages = if (minPage > 0 && maxPage >= minPage) {
            (minPage..maxPage).filter { it !in pages }
        } else {
            emptyList()
        }

        val missingVehCount = annotated.count { it.rawVehicleNumber.isBlank() }
        if (missingVehCount > 0) {
            blockingErrors.add("$missingVehCount extracted records are missing a vehicle number.")
        }

        val duplicateVeh = vehTokenCounts.filterValues { it > 1 }
        val duplicateEmp = empCounts.filterValues { it > 1 }
        val validatedComplete = annotated.size - reviewNeeded.size

        return ImportValidationReport(
            sourceFileName = sourceFileName,
            totalExtracted = annotated.size,
            emptyRowsSkipped = emptyRowsSkipped,
            recordsByBlock = byBlock,
            recordsByCategory = byCategory,
            minPageNumber = minPage,
            maxPageNumber = maxPage,
            uniquePagesCount = pages.size,
            missingPagesInRange = missingPages,
            validatedCompleteCount = validatedComplete,
            incompleteRecords = incomplete,
            blankOrNaContactCount = blankOrNaContacts,
            duplicateVehicleTokens = duplicateVeh,
            duplicateTeamMemberNumbers = duplicateEmp,
            multiVehicleRecordsCount = multiVehicleCount,
            leadingZeroVehicleCount = leadingZeroVehCount,
            leadingZeroMemberNoCount = leadingZeroEmpCount,
            manualReviewRecords = reviewNeeded,
            blockingErrors = blockingErrors
        )
    }

    /**
     * Compares persisted database records against the validated staging dataset to guarantee
     * exact record count and exact field fidelity before committing a replacement.
     */
    fun verifyPersistedMatchesStaging(
        staging: List<VehicleRecord>,
        persisted: List<VehicleRecord>
    ): Pair<Boolean, String> {
        if (staging.size != persisted.size) {
            return false to "Count mismatch: staged=${staging.size}, saved=${persisted.size}"
        }

        fun signature(r: VehicleRecord): String = listOf(
            r.pageNumber.toString(),
            r.vehicleCategory,
            r.sourceBlock.toString(),
            r.rawVehicleNumber,
            r.teamMemberNumber,
            r.teamMemberName,
            r.mobileNumber,
            r.department
        ).joinToString("|")

        val stagedMap = staging.groupingBy { signature(it) }.eachCount()
        val persistedMap = persisted.groupingBy { signature(it) }.eachCount()

        if (stagedMap != persistedMap) {
            return false to "Content verification mismatch between staged and persisted records."
        }
        return true to "Verified ${persisted.size}/${staging.size} records match source exactly."
    }

    private data class VehicleBackupRecordDto(
        val pageNumber: Int = 1,
        val rawVehicleNumber: String = "",
        val normalizedVehicles: String = "",
        val teamMemberNumber: String = "",
        val teamMemberName: String = "",
        val mobileNumber: String = "",
        val department: String = "",
        val vehicleLabel: String = "",
        val vehicleCategory: String = "",
        val sourceBlock: Int = 0,
        val needsReview: Boolean = false,
        val reviewNotes: String = "",
        val sourceFileName: String = "",
        val createdAt: Long = 0L
    )

    private val moshi: Moshi by lazy {
        Moshi.Builder()
            .add(KotlinJsonAdapterFactory())
            .build()
    }

    private val listAdapter by lazy {
        val listType = Types.newParameterizedType(List::class.java, VehicleBackupRecordDto::class.java)
        moshi.adapter<List<VehicleBackupRecordDto>>(listType)
    }

    /**
     * Serializes a dataset snapshot to JSON for verified backup and restore.
     */
    fun serializeRecordsToJson(records: List<VehicleRecord>): String {
        val dtos = records.map { r ->
            VehicleBackupRecordDto(
                pageNumber = r.pageNumber,
                rawVehicleNumber = r.rawVehicleNumber,
                normalizedVehicles = r.normalizedVehicles,
                teamMemberNumber = r.teamMemberNumber,
                teamMemberName = r.teamMemberName,
                mobileNumber = r.mobileNumber,
                department = r.department,
                vehicleLabel = r.vehicleLabel,
                vehicleCategory = r.vehicleCategory,
                sourceBlock = r.sourceBlock,
                needsReview = r.needsReview,
                reviewNotes = r.reviewNotes,
                sourceFileName = r.sourceFileName,
                createdAt = r.createdAt
            )
        }
        return listAdapter.toJson(dtos)
    }

    /**
     * Deserializes and verifies a backup JSON snapshot.
     */
    fun deserializeRecordsFromJson(json: String): List<VehicleRecord> {
        val dtos = listAdapter.fromJson(json)
            ?: throw IllegalStateException("Backup JSON could not be parsed.")
        return dtos.map { dto ->
            val rawVeh = dto.rawVehicleNumber
            val norm = dto.normalizedVehicles
                .ifBlank { VehicleNormalizer.getNormalizedStorageString(rawVeh) }
            val label = dto.vehicleLabel
                .ifBlank { VehicleNormalizer.extractVehicleLabel(rawVeh) }
            VehicleRecord(
                id = 0,
                pageNumber = dto.pageNumber,
                rawVehicleNumber = rawVeh,
                normalizedVehicles = norm,
                teamMemberNumber = dto.teamMemberNumber,
                teamMemberName = dto.teamMemberName,
                mobileNumber = dto.mobileNumber,
                department = dto.department,
                vehicleLabel = label,
                vehicleCategory = dto.vehicleCategory,
                sourceBlock = dto.sourceBlock,
                needsReview = dto.needsReview,
                reviewNotes = dto.reviewNotes,
                sourceFileName = dto.sourceFileName,
                createdAt = if (dto.createdAt > 0L) dto.createdAt else System.currentTimeMillis()
            )
        }
    }
}
