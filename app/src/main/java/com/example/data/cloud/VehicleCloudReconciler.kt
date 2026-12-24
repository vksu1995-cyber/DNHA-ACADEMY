package com.example.data.cloud

import com.example.data.local.VehicleDao
import com.example.data.model.VehicleRecord

/**
 * Pure, testable reconciliation and canonical document-ID engine for vehicle records.
 *
 * Ensures that:
 * - Edits on Device A (Admin) preserve or resolve canonical Firestore document IDs without
 *   including mutable `rawVehicleNumber` in newly assigned categorized IDs.
 * - Device B (Normal User, both non-PII Directory and detail-permitted Vehicle modes) matches
 *   locally seeded rows (`cloudDocId == ""`) in two passes: exact identity first, then stable
 *   `(pageNumber, teamMember, vehicleCategory)` / `(pageNumber, vehicleCategory)` slot fallback
 *   so modified vehicle numbers (e.g. "5866" -> "5866-5867") update in place with zero duplicates.
 */
object VehicleCloudReconciler {

    private val VALID_ID_REGEX = Regex("^[a-zA-Z0-9_\\-]{1,128}$")

    fun resolveVehicleDocId(record: VehicleRecord): String {
        if (record.cloudDocId.isNotBlank() && VALID_ID_REGEX.matches(record.cloudDocId)) {
            return record.cloudDocId
        }
        val cleanPage = record.pageNumber.coerceIn(1, 1000)
        val cleanCat = record.vehicleCategory.replace("[^a-zA-Z0-9]".toRegex(), "_").trim('_').take(12)
        val cleanVeh = record.rawVehicleNumber.replace("[^a-zA-Z0-9]".toRegex(), "_").trim('_').take(32)
        val cleanMem = record.teamMemberNumber.replace("[^a-zA-Z0-9]".toRegex(), "_").trim('_').take(20)
        val cleanName = record.teamMemberName.replace("[^a-zA-Z0-9]".toRegex(), "_").trim('_').take(15)

        // When vehicleCategory is present (e.g. VEH 1 / VEH 2 / VEH 3), omit mutable rawVehicleNumber
        // so vehicle number edits continue targeting the same canonical slot ID across devices.
        val rawId = if (cleanCat.isNotBlank()) {
            "p${cleanPage}_${cleanCat}_${cleanMem.ifBlank { cleanName }}"
        } else {
            "p${cleanPage}_${cleanVeh}_${cleanMem}_${cleanName}"
        }
            .replace("_+".toRegex(), "_")
            .trim('_')
            .take(120)

        return rawId.ifBlank { "veh_${System.currentTimeMillis()}" }
    }

    suspend fun reconcileVehicles(vehicleDao: VehicleDao, cloudRecords: List<VehicleRecord>) {
        if (cloudRecords.isEmpty()) return

        val existingList = vehicleDao.getAllRecords()
        val byDocId = existingList.filter { it.cloudDocId.isNotBlank() }.associateBy { it.cloudDocId }
        val remainingUnlinked = existingList.filter { it.cloudDocId.isBlank() }.toMutableList()

        val unmatchedAfterPass1 = mutableListOf<VehicleRecord>()
        val activeCloudIds = HashSet<String>(cloudRecords.size)
        val consumedIds = HashSet<Long>()

        // Pass 1: Match by exact cloudDocId or exact composite key (preserving untouched rows first)
        val unlinkedByComposite = remainingUnlinked
            .groupBy { compositeVehicleKey(it) }
            .mapValues { it.value.toMutableList() }

        for (cloudRec in cloudRecords) {
            val docId = cloudRec.cloudDocId
            if (docId.isNotBlank()) activeCloudIds.add(docId)

            val byIdMatch = if (docId.isNotBlank()) byDocId[docId] else null
            if (byIdMatch != null) {
                consumedIds.add(byIdMatch.id)
                if (!vehicleFieldsEqual(byIdMatch, cloudRec)) {
                    vehicleDao.updateRecord(cloudRec.copy(id = byIdMatch.id))
                }
            } else {
                val queue = unlinkedByComposite[compositeVehicleKey(cloudRec)]
                val exactMatch = queue?.firstOrNull { it.id !in consumedIds }
                if (exactMatch != null) {
                    queue.remove(exactMatch)
                    consumedIds.add(exactMatch.id)
                    vehicleDao.updateRecord(cloudRec.copy(id = exactMatch.id))
                } else {
                    unmatchedAfterPass1.add(cloudRec)
                }
            }
        }

        // Pass 2: Match edited records against remaining unlinked rows by stable employee/category slot
        val pool = remainingUnlinked.filter { it.id !in consumedIds }.toMutableList()
        val poolByMember = pool
            .filter { it.teamMemberNumber.isNotBlank() || it.teamMemberName.isNotBlank() }
            .groupBy { memberSlotKey(it) }
            .mapValues { it.value.toMutableList() }
        val poolByPageCategory = pool
            .filter { it.vehicleCategory.isNotBlank() }
            .groupBy { pageCategoryKey(it) }
            .mapValues { it.value.toMutableList() }

        val toInsert = mutableListOf<VehicleRecord>()

        for (cloudRec in unmatchedAfterPass1) {
            val memberMatch = if (cloudRec.teamMemberNumber.isNotBlank() || cloudRec.teamMemberName.isNotBlank()) {
                poolByMember[memberSlotKey(cloudRec)]?.firstOrNull { it.id !in consumedIds }
            } else {
                null
            }
            val categoryMatch = if (memberMatch == null && cloudRec.vehicleCategory.isNotBlank()) {
                poolByPageCategory[pageCategoryKey(cloudRec)]?.firstOrNull { it.id !in consumedIds }
            } else {
                null
            }
            val slotMatch = memberMatch ?: categoryMatch
            if (slotMatch != null) {
                consumedIds.add(slotMatch.id)
                vehicleDao.updateRecord(cloudRec.copy(id = slotMatch.id))
            } else {
                toInsert.add(cloudRec.copy(id = 0L))
            }
        }

        if (toInsert.isNotEmpty()) {
            vehicleDao.insertRecords(toInsert)
        }

        // Pass 3: Propagate deletions for records previously linked to cloudDocId
        val deletedIds = existingList
            .filter { it.cloudDocId.isNotBlank() && it.cloudDocId !in activeCloudIds }
            .map { it.id }
        if (deletedIds.isNotEmpty()) {
            deletedIds.chunked(500).forEach { chunk ->
                vehicleDao.deleteRecordsByIds(chunk)
            }
        }
    }

    suspend fun reconcileDirectory(vehicleDao: VehicleDao, dirRecords: List<VehicleRecord>) {
        if (dirRecords.isEmpty()) return

        val existingList = vehicleDao.getAllRecords()
        val byDocId = existingList.filter { it.cloudDocId.isNotBlank() }.associateBy { it.cloudDocId }
        val remainingUnlinked = existingList.filter { it.cloudDocId.isBlank() }.toMutableList()

        val unmatchedAfterPass1 = mutableListOf<VehicleRecord>()
        val activeCloudIds = HashSet<String>(dirRecords.size)
        val consumedIds = HashSet<Long>()

        // Pass 1: Match by exact cloudDocId or exact (pageNumber, rawVehicleNumber, vehicleCategory)
        val unlinkedByVeh = remainingUnlinked
            .groupBy { directoryExactKey(it) }
            .mapValues { it.value.toMutableList() }

        for (dirRec in dirRecords) {
            val docId = dirRec.cloudDocId
            if (docId.isNotBlank()) activeCloudIds.add(docId)

            val byIdMatch = if (docId.isNotBlank()) byDocId[docId] else null
            if (byIdMatch != null) {
                consumedIds.add(byIdMatch.id)
                val merged = mergeDirectoryFields(byIdMatch, dirRec, docId)
                if (merged != byIdMatch) {
                    vehicleDao.updateRecord(merged)
                }
            } else {
                val queue = unlinkedByVeh[directoryExactKey(dirRec)]
                val exactMatch = queue?.firstOrNull { it.id !in consumedIds }
                if (exactMatch != null) {
                    queue.remove(exactMatch)
                    consumedIds.add(exactMatch.id)
                    vehicleDao.updateRecord(mergeDirectoryFields(exactMatch, dirRec, docId))
                } else {
                    unmatchedAfterPass1.add(dirRec)
                }
            }
        }

        // Pass 2: Match edited vehicle numbers on unlinked seeded rows via unique (pageNumber, vehicleCategory)
        val poolByPageCategory = remainingUnlinked
            .filter { it.id !in consumedIds && it.vehicleCategory.isNotBlank() }
            .groupBy { pageCategoryKey(it) }
            .mapValues { it.value.toMutableList() }

        val toInsert = mutableListOf<VehicleRecord>()

        for (dirRec in unmatchedAfterPass1) {
            val docId = dirRec.cloudDocId
            val slotMatch = if (dirRec.vehicleCategory.isNotBlank()) {
                poolByPageCategory[pageCategoryKey(dirRec)]?.firstOrNull { it.id !in consumedIds }
            } else {
                null
            }
            if (slotMatch != null) {
                consumedIds.add(slotMatch.id)
                vehicleDao.updateRecord(mergeDirectoryFields(slotMatch, dirRec, docId))
            } else {
                toInsert.add(dirRec.copy(id = 0L))
            }
        }

        if (toInsert.isNotEmpty()) {
            vehicleDao.insertRecords(toInsert)
        }

        // Pass 3: Propagate deletions for records linked to cloudDocId
        val deletedIds = existingList
            .filter { it.cloudDocId.isNotBlank() && it.cloudDocId !in activeCloudIds }
            .map { it.id }
        if (deletedIds.isNotEmpty()) {
            deletedIds.chunked(500).forEach { chunk ->
                vehicleDao.deleteRecordsByIds(chunk)
            }
        }
    }

    private fun mergeDirectoryFields(
        existing: VehicleRecord,
        dirRec: VehicleRecord,
        docId: String
    ): VehicleRecord = existing.copy(
        pageNumber = dirRec.pageNumber,
        rawVehicleNumber = dirRec.rawVehicleNumber,
        normalizedVehicles = dirRec.normalizedVehicles,
        vehicleLabel = dirRec.vehicleLabel,
        vehicleCategory = dirRec.vehicleCategory,
        sourceBlock = dirRec.sourceBlock,
        sourceFileName = dirRec.sourceFileName,
        cloudDocId = docId
    )

    private fun compositeVehicleKey(rec: VehicleRecord): String =
        "${rec.pageNumber}|${rec.rawVehicleNumber.trim()}|${rec.teamMemberNumber.trim()}|${rec.teamMemberName.trim()}"

    private fun memberSlotKey(rec: VehicleRecord): String =
        "${rec.pageNumber}|${rec.teamMemberNumber.trim()}|${rec.teamMemberName.trim().lowercase()}|${rec.vehicleCategory.trim().uppercase()}"

    private fun directoryExactKey(rec: VehicleRecord): String =
        "${rec.pageNumber}|${rec.rawVehicleNumber.trim()}|${rec.vehicleCategory.trim().uppercase()}"

    private fun pageCategoryKey(rec: VehicleRecord): String =
        "${rec.pageNumber}|${rec.vehicleCategory.trim().uppercase()}"

    private fun vehicleFieldsEqual(a: VehicleRecord, b: VehicleRecord): Boolean {
        return a.cloudDocId == b.cloudDocId &&
            a.pageNumber == b.pageNumber &&
            a.rawVehicleNumber == b.rawVehicleNumber &&
            a.normalizedVehicles == b.normalizedVehicles &&
            a.teamMemberNumber == b.teamMemberNumber &&
            a.teamMemberName == b.teamMemberName &&
            a.mobileNumber == b.mobileNumber &&
            a.department == b.department &&
            a.vehicleLabel == b.vehicleLabel &&
            a.vehicleCategory == b.vehicleCategory &&
            a.sourceBlock == b.sourceBlock &&
            a.needsReview == b.needsReview &&
            a.reviewNotes == b.reviewNotes &&
            a.sourceFileName == b.sourceFileName
    }
}
