package com.example.data.util

import com.example.data.model.VehicleRecord

data class ReconciledVehicleChange(
    val pageNumber: Int,
    val oldPageNumber: Int? = null,
    val vehicleCategory: String,
    val oldVehicleCategory: String? = null,
    val teamMemberNumber: String,
    val teamMemberName: String,
    val department: String,
    val oldVehicleNumber: String = "",
    val newVehicleNumber: String = "",
    val addedTokens: List<String> = emptyList(),
    val summary: String
)

data class ReconciliationConflict(
    val pageNumber: Int,
    val vehicleCategory: String,
    val teamMemberNumber: String,
    val oldName: String,
    val newName: String,
    val oldDepartment: String,
    val newDepartment: String,
    val reason: String
)

/**
 * Complete 9-section Old-PDF vs New-PDF Employee & Vehicle Reconciliation Report.
 */
data class ReconciliationReport(
    val sourceFileName: String,
    val oldTotalCount: Int,
    val newTotalCount: Int,
    val reconciledTotalCount: Int,
    val matchedEmployees: List<ReconciledVehicleChange>,
    val newlyAddedEmployees: List<ReconciledVehicleChange>,
    val newlyAddedVehicles: List<ReconciledVehicleChange>,
    val multiVehicleEmployees: List<VehicleRecord>,
    val changedVehicleAssignments: List<ReconciledVehicleChange>,
    val changedPageOrCategoryAssignments: List<ReconciledVehicleChange>,
    val missingOrRemovedAssignments: List<ReconciledVehicleChange>,
    val conflictingRecords: List<ReconciliationConflict>,
    val manualReviewRecords: List<VehicleRecord>
)

data class ReconciliationResult(
    val reconciledRecords: List<VehicleRecord>,
    val report: ReconciliationReport
)

/**
 * Reconciles an existing (Old PDF / active DB) dataset with a newly extracted PDF dataset
 * using Team Member Number as primary matching key and Team Member Name + Department + Page Number
 * as secondary verification keys.
 */
object VehicleReconciliationEngine {

    private fun normText(s: String): String =
        s.trim().lowercase().replace(Regex("\\s+"), " ")

    private fun isValidMemberNumber(empNo: String): Boolean {
        val t = empNo.trim()
        return t.isNotBlank() && t.all { it.isDigit() }
    }

    /**
     * Identifies legacy invalid/unnumbered slot typos superseded by a real employee in the new PDF
     * (e.g., Page 150 VEH 3 "3189 | GAJENDER SHARMA | GAJENDER SHARMA | | ").
     */
    private fun isOutdatedInvalidSlotTypo(
        oldRec: VehicleRecord,
        newRecords: List<VehicleRecord>
    ): Boolean {
        val nonNumericEmp = oldRec.teamMemberNumber.isNotBlank() && !isValidMemberNumber(oldRec.teamMemberNumber)
        val hasReplacementAtSameSlot = newRecords.any {
            it.pageNumber == oldRec.pageNumber &&
                it.vehicleCategory.equals(oldRec.vehicleCategory, ignoreCase = true) &&
                isValidMemberNumber(it.teamMemberNumber)
        }
        return nonNumericEmp && oldRec.department.isBlank() && hasReplacementAtSameSlot
    }

    fun reconcile(
        oldRecords: List<VehicleRecord>,
        newRecords: List<VehicleRecord>,
        sourceFileName: String = "TMS VEH VIKAS 1.pdf"
    ): ReconciliationResult {
        val matchedEmployees = mutableListOf<ReconciledVehicleChange>()
        val newlyAddedEmployees = mutableListOf<ReconciledVehicleChange>()
        val newlyAddedVehicles = mutableListOf<ReconciledVehicleChange>()
        val changedVehicleAssignments = mutableListOf<ReconciledVehicleChange>()
        val changedPageOrCategoryAssignments = mutableListOf<ReconciledVehicleChange>()
        val missingOrRemovedAssignments = mutableListOf<ReconciledVehicleChange>()
        val conflictingRecords = mutableListOf<ReconciliationConflict>()

        val usedOldIndices = BooleanArray(oldRecords.size)
        val usedNewIndices = BooleanArray(newRecords.size)
        val reconciledList = mutableListOf<VehicleRecord>()

        // Index old & new records by normalized numeric Team Member Number
        val oldByEmp = mutableMapOf<String, MutableList<Int>>()
        oldRecords.forEachIndexed { idx, rec ->
            if (isValidMemberNumber(rec.teamMemberNumber)) {
                oldByEmp.getOrPut(rec.teamMemberNumber.trim()) { mutableListOf() }.add(idx)
            }
        }

        val newByEmp = mutableMapOf<String, MutableList<Int>>()
        newRecords.forEachIndexed { idx, rec ->
            if (isValidMemberNumber(rec.teamMemberNumber)) {
                newByEmp.getOrPut(rec.teamMemberNumber.trim()) { mutableListOf() }.add(idx)
            }
        }

        // 1. Pair records sharing exact Team Member Number (primary key)
        for ((empNo, newIdxList) in newByEmp) {
            val oldIdxList = oldByEmp[empNo]?.toMutableList() ?: continue
            for (newIdx in newIdxList) {
                if (oldIdxList.isEmpty()) break
                val newRec = newRecords[newIdx]
                // Choose best matching old record (prefer same Page + Category, then Page, then Category, then first)
                val bestOldIdx = oldIdxList.maxByOrNull { oIdx ->
                    val oRec = oldRecords[oIdx]
                    var score = 0
                    if (oRec.pageNumber == newRec.pageNumber) score += 4
                    if (oRec.vehicleCategory.equals(newRec.vehicleCategory, ignoreCase = true)) score += 2
                    if (normText(oRec.teamMemberName) == normText(newRec.teamMemberName)) score += 1
                    score
                } ?: continue

                oldIdxList.remove(bestOldIdx)
                usedOldIndices[bestOldIdx] = true
                usedNewIndices[newIdx] = true

                val oldRec = oldRecords[bestOldIdx]
                processMatchedPair(
                    oldRec = oldRec,
                    newRec = newRec,
                    matchedEmployees = matchedEmployees,
                    newlyAddedVehicles = newlyAddedVehicles,
                    changedVehicleAssignments = changedVehicleAssignments,
                    changedPageOrCategoryAssignments = changedPageOrCategoryAssignments,
                    missingOrRemovedAssignments = missingOrRemovedAssignments,
                    conflictingRecords = conflictingRecords
                )

                val annotated = MasterDatasetValidator.annotateReviewFlags(
                    newRec.copy(
                        id = 0,
                        normalizedVehicles = VehicleNormalizer.getNormalizedStorageString(newRec.rawVehicleNumber),
                        vehicleLabel = VehicleNormalizer.extractVehicleLabel(newRec.rawVehicleNumber),
                        sourceFileName = sourceFileName
                    )
                )
                reconciledList.add(annotated)
            }
        }

        // 2. Fallback pairing for records without numeric Team Member Numbers (match by Name + Page + Category)
        for (newIdx in newRecords.indices) {
            if (usedNewIndices[newIdx]) continue
            val newRec = newRecords[newIdx]
            if (isValidMemberNumber(newRec.teamMemberNumber)) continue

            val fallbackOldIdx = oldRecords.indices.firstOrNull { oIdx ->
                !usedOldIndices[oIdx] &&
                    !isValidMemberNumber(oldRecords[oIdx].teamMemberNumber) &&
                    normText(oldRecords[oIdx].teamMemberName).isNotBlank() &&
                    normText(oldRecords[oIdx].teamMemberName) == normText(newRec.teamMemberName) &&
                    oldRecords[oIdx].pageNumber == newRec.pageNumber
            } ?: continue

            usedOldIndices[fallbackOldIdx] = true
            usedNewIndices[newIdx] = true
            val oldRec = oldRecords[fallbackOldIdx]
            processMatchedPair(
                oldRec = oldRec,
                newRec = newRec,
                matchedEmployees = matchedEmployees,
                newlyAddedVehicles = newlyAddedVehicles,
                changedVehicleAssignments = changedVehicleAssignments,
                changedPageOrCategoryAssignments = changedPageOrCategoryAssignments,
                missingOrRemovedAssignments = missingOrRemovedAssignments,
                conflictingRecords = conflictingRecords
            )
            reconciledList.add(
                MasterDatasetValidator.annotateReviewFlags(
                    newRec.copy(
                        id = 0,
                        normalizedVehicles = VehicleNormalizer.getNormalizedStorageString(newRec.rawVehicleNumber),
                        vehicleLabel = VehicleNormalizer.extractVehicleLabel(newRec.rawVehicleNumber),
                        sourceFileName = sourceFileName
                    )
                )
            )
        }

        // 3. Remaining unmatched New PDF records -> Newly Added Employees (also check same-name diff-empNo conflict)
        val oldNamesMap = oldRecords
            .filter { normText(it.teamMemberName).isNotBlank() && isValidMemberNumber(it.teamMemberNumber) }
            .groupBy { normText(it.teamMemberName) }

        for (newIdx in newRecords.indices) {
            if (usedNewIndices[newIdx]) continue
            val newRec = newRecords[newIdx]

            val nameKey = normText(newRec.teamMemberName)
            val sameNameOld = oldNamesMap[nameKey]?.firstOrNull {
                it.teamMemberNumber != newRec.teamMemberNumber && it.department.equals(newRec.department, ignoreCase = true)
            }
            if (sameNameOld != null) {
                conflictingRecords.add(
                    ReconciliationConflict(
                        pageNumber = newRec.pageNumber,
                        vehicleCategory = newRec.vehicleCategory,
                        teamMemberNumber = newRec.teamMemberNumber,
                        oldName = "${sameNameOld.teamMemberName} (#${sameNameOld.teamMemberNumber})",
                        newName = "${newRec.teamMemberName} (#${newRec.teamMemberNumber})",
                        oldDepartment = sameNameOld.department,
                        newDepartment = newRec.department,
                        reason = "Same name & department with different Team Member Number (${sameNameOld.teamMemberNumber} vs ${newRec.teamMemberNumber})"
                    )
                )
            }

            newlyAddedEmployees.add(
                ReconciledVehicleChange(
                    pageNumber = newRec.pageNumber,
                    vehicleCategory = newRec.vehicleCategory,
                    teamMemberNumber = newRec.teamMemberNumber,
                    teamMemberName = newRec.teamMemberName,
                    department = newRec.department,
                    newVehicleNumber = newRec.rawVehicleNumber,
                    addedTokens = VehicleNormalizer.extractNumericTokens(newRec.rawVehicleNumber),
                    summary = "New employee ${newRec.teamMemberName} (#${newRec.teamMemberNumber}) with ${newRec.rawVehicleNumber}"
                )
            )

            reconciledList.add(
                MasterDatasetValidator.annotateReviewFlags(
                    newRec.copy(
                        id = 0,
                        normalizedVehicles = VehicleNormalizer.getNormalizedStorageString(newRec.rawVehicleNumber),
                        vehicleLabel = VehicleNormalizer.extractVehicleLabel(newRec.rawVehicleNumber),
                        sourceFileName = sourceFileName
                    )
                )
            )
        }

        // 4. Remaining unmatched Old records -> Flag or remove outdated typos safely
        for (oIdx in oldRecords.indices) {
            if (usedOldIndices[oIdx]) continue
            val oldRec = oldRecords[oIdx]

            if (isOutdatedInvalidSlotTypo(oldRec, newRecords)) {
                missingOrRemovedAssignments.add(
                    ReconciledVehicleChange(
                        pageNumber = oldRec.pageNumber,
                        vehicleCategory = oldRec.vehicleCategory,
                        teamMemberNumber = oldRec.teamMemberNumber,
                        teamMemberName = oldRec.teamMemberName,
                        department = oldRec.department,
                        oldVehicleNumber = oldRec.rawVehicleNumber,
                        summary = "Removed outdated slot typo (${oldRec.rawVehicleNumber} / ${oldRec.teamMemberName}) replaced in New PDF"
                    )
                )
            } else {
                // Record missing old assignment for manual review without silently deleting
                val flagged = MasterDatasetValidator.annotateReviewFlags(
                    oldRec.copy(
                        id = 0,
                        needsReview = true,
                        reviewNotes = listOfNotNull(
                            oldRec.reviewNotes.takeIf { it.isNotBlank() },
                            "Missing from New PDF — retained pending Admin verification"
                        ).joinToString("; ")
                    )
                )
                missingOrRemovedAssignments.add(
                    ReconciledVehicleChange(
                        pageNumber = oldRec.pageNumber,
                        vehicleCategory = oldRec.vehicleCategory,
                        teamMemberNumber = oldRec.teamMemberNumber,
                        teamMemberName = oldRec.teamMemberName,
                        department = oldRec.department,
                        oldVehicleNumber = oldRec.rawVehicleNumber,
                        summary = "Old record absent from New PDF (${oldRec.teamMemberName} #${oldRec.teamMemberNumber}: ${oldRec.rawVehicleNumber})"
                    )
                )
                // Only keep unmatched old records if they don't collide with a populated slot in newRecords
                val slotOccupiedInNew = newRecords.any {
                    it.pageNumber == oldRec.pageNumber &&
                        it.vehicleCategory.equals(oldRec.vehicleCategory, ignoreCase = true)
                }
                if (!slotOccupiedInNew) {
                    reconciledList.add(flagged)
                }
            }
        }

        val sortedReconciled = reconciledList.sortedWith(
            compareBy<VehicleRecord>({ it.pageNumber }, { it.vehicleCategory }, { it.sourceBlock })
        )

        val multiVehicleEmployees = sortedReconciled.filter {
            VehicleNormalizer.extractNumericTokens(it.rawVehicleNumber).size > 1
        }
        val manualReviewRecords = sortedReconciled.filter { it.needsReview }

        val report = ReconciliationReport(
            sourceFileName = sourceFileName,
            oldTotalCount = oldRecords.size,
            newTotalCount = newRecords.size,
            reconciledTotalCount = sortedReconciled.size,
            matchedEmployees = matchedEmployees,
            newlyAddedEmployees = newlyAddedEmployees,
            newlyAddedVehicles = newlyAddedVehicles,
            multiVehicleEmployees = multiVehicleEmployees,
            changedVehicleAssignments = changedVehicleAssignments,
            changedPageOrCategoryAssignments = changedPageOrCategoryAssignments,
            missingOrRemovedAssignments = missingOrRemovedAssignments,
            conflictingRecords = conflictingRecords,
            manualReviewRecords = manualReviewRecords
        )

        return ReconciliationResult(
            reconciledRecords = sortedReconciled,
            report = report
        )
    }

    private fun processMatchedPair(
        oldRec: VehicleRecord,
        newRec: VehicleRecord,
        matchedEmployees: MutableList<ReconciledVehicleChange>,
        newlyAddedVehicles: MutableList<ReconciledVehicleChange>,
        changedVehicleAssignments: MutableList<ReconciledVehicleChange>,
        changedPageOrCategoryAssignments: MutableList<ReconciledVehicleChange>,
        missingOrRemovedAssignments: MutableList<ReconciledVehicleChange>,
        conflictingRecords: MutableList<ReconciliationConflict>
    ) {
        val oldTokens = VehicleNormalizer.extractNumericTokens(oldRec.rawVehicleNumber)
        val newTokens = VehicleNormalizer.extractNumericTokens(newRec.rawVehicleNumber)
        val addedTokens = newTokens.filter { it !in oldTokens }
        val removedTokens = oldTokens.filter { it !in newTokens }

        matchedEmployees.add(
            ReconciledVehicleChange(
                pageNumber = newRec.pageNumber,
                oldPageNumber = oldRec.pageNumber,
                vehicleCategory = newRec.vehicleCategory,
                oldVehicleCategory = oldRec.vehicleCategory,
                teamMemberNumber = newRec.teamMemberNumber,
                teamMemberName = newRec.teamMemberName,
                department = newRec.department,
                oldVehicleNumber = oldRec.rawVehicleNumber,
                newVehicleNumber = newRec.rawVehicleNumber,
                addedTokens = addedTokens,
                summary = if (oldRec.rawVehicleNumber == newRec.rawVehicleNumber) {
                    "Retained ${newRec.rawVehicleNumber}"
                } else {
                    "${oldRec.rawVehicleNumber} -> ${newRec.rawVehicleNumber}"
                }
            )
        )

        // Check name / department conflicts on same Team Member Number
        val nameDiffers = oldRec.teamMemberName.isNotBlank() &&
            newRec.teamMemberName.isNotBlank() &&
            normText(oldRec.teamMemberName) != normText(newRec.teamMemberName)
        val deptDiffers = oldRec.department.isNotBlank() &&
            newRec.department.isNotBlank() &&
            normText(oldRec.department) != normText(newRec.department)

        if (nameDiffers || deptDiffers) {
            conflictingRecords.add(
                ReconciliationConflict(
                    pageNumber = newRec.pageNumber,
                    vehicleCategory = newRec.vehicleCategory,
                    teamMemberNumber = newRec.teamMemberNumber,
                    oldName = oldRec.teamMemberName,
                    newName = newRec.teamMemberName,
                    oldDepartment = oldRec.department,
                    newDepartment = newRec.department,
                    reason = buildString {
                        if (nameDiffers) append("Name differs (${oldRec.teamMemberName} vs ${newRec.teamMemberName})")
                        if (nameDiffers && deptDiffers) append("; ")
                        if (deptDiffers) append("Department differs (${oldRec.department} vs ${newRec.department})")
                    }
                )
            )
        }

        // Check Page Number or VEH Category changes
        val pageChanged = oldRec.pageNumber != newRec.pageNumber
        val catChanged = oldRec.vehicleCategory.isNotBlank() &&
            newRec.vehicleCategory.isNotBlank() &&
            !oldRec.vehicleCategory.equals(newRec.vehicleCategory, ignoreCase = true)

        if (pageChanged || catChanged) {
            changedPageOrCategoryAssignments.add(
                ReconciledVehicleChange(
                    pageNumber = newRec.pageNumber,
                    oldPageNumber = oldRec.pageNumber,
                    vehicleCategory = newRec.vehicleCategory,
                    oldVehicleCategory = oldRec.vehicleCategory,
                    teamMemberNumber = newRec.teamMemberNumber,
                    teamMemberName = newRec.teamMemberName,
                    department = newRec.department,
                    oldVehicleNumber = oldRec.rawVehicleNumber,
                    newVehicleNumber = newRec.rawVehicleNumber,
                    summary = "Page ${oldRec.pageNumber} (${oldRec.vehicleCategory}) -> Page ${newRec.pageNumber} (${newRec.vehicleCategory})"
                )
            )
        }

        // Classify vehicle differences
        val overlapsOldToken = oldTokens.any { it in newTokens }
        if (addedTokens.isNotEmpty() && overlapsOldToken && removedTokens.isEmpty()) {
            // Cleanly appended additional vehicle(s) to existing employee
            newlyAddedVehicles.add(
                ReconciledVehicleChange(
                    pageNumber = newRec.pageNumber,
                    vehicleCategory = newRec.vehicleCategory,
                    teamMemberNumber = newRec.teamMemberNumber,
                    teamMemberName = newRec.teamMemberName,
                    department = newRec.department,
                    oldVehicleNumber = oldRec.rawVehicleNumber,
                    newVehicleNumber = newRec.rawVehicleNumber,
                    addedTokens = addedTokens,
                    summary = "Added ${addedTokens.joinToString(", ")}: ${oldRec.rawVehicleNumber} -> ${newRec.rawVehicleNumber}"
                )
            )
        } else if (oldRec.rawVehicleNumber != newRec.rawVehicleNumber) {
            // Vehicle assignment changed (e.g., 6659 -> 6359, 9175 -> 9225, 1 -> 7948-5941, or partial suffix swap)
            if (addedTokens.isNotEmpty() && overlapsOldToken) {
                newlyAddedVehicles.add(
                    ReconciledVehicleChange(
                        pageNumber = newRec.pageNumber,
                        vehicleCategory = newRec.vehicleCategory,
                        teamMemberNumber = newRec.teamMemberNumber,
                        teamMemberName = newRec.teamMemberName,
                        department = newRec.department,
                        oldVehicleNumber = oldRec.rawVehicleNumber,
                        newVehicleNumber = newRec.rawVehicleNumber,
                        addedTokens = addedTokens,
                        summary = "Updated & added ${addedTokens.joinToString(", ")}: ${oldRec.rawVehicleNumber} -> ${newRec.rawVehicleNumber}"
                    )
                )
            }
            changedVehicleAssignments.add(
                ReconciledVehicleChange(
                    pageNumber = newRec.pageNumber,
                    vehicleCategory = newRec.vehicleCategory,
                    teamMemberNumber = newRec.teamMemberNumber,
                    teamMemberName = newRec.teamMemberName,
                    department = newRec.department,
                    oldVehicleNumber = oldRec.rawVehicleNumber,
                    newVehicleNumber = newRec.rawVehicleNumber,
                    addedTokens = addedTokens,
                    summary = "Changed: ${oldRec.rawVehicleNumber} -> ${newRec.rawVehicleNumber} (using New PDF number)"
                )
            )
            if (removedTokens.isNotEmpty()) {
                missingOrRemovedAssignments.add(
                    ReconciledVehicleChange(
                        pageNumber = oldRec.pageNumber,
                        vehicleCategory = oldRec.vehicleCategory,
                        teamMemberNumber = oldRec.teamMemberNumber,
                        teamMemberName = oldRec.teamMemberName,
                        department = oldRec.department,
                        oldVehicleNumber = removedTokens.joinToString(", "),
                        newVehicleNumber = newRec.rawVehicleNumber,
                        summary = "Replaced/Removed token(s) [${removedTokens.joinToString(", ")}] from ${oldRec.rawVehicleNumber} -> ${newRec.rawVehicleNumber}"
                    )
                )
            }
        }
    }
}
