package com.example

import com.example.data.cloud.VehicleCloudReconciler
import com.example.data.local.TmsVehVikas1MasterData
import com.example.data.local.VehicleDao
import com.example.data.model.VehicleRecord
import com.example.data.repository.VehicleRepository
import com.example.data.util.VehicleNormalizer
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure-JVM verification suite proving cross-device synchronization between
 * Phone A (Admin edit) and Phone B (separate device seeded locally with TMS VEH VIKAS 1):
 * - Canonical doc IDs remain stable across rawVehicleNumber edits.
 * - Both directory-only (/vehicle_directory) and detail-permitted (/vehicles) reconciliations
 *   replace edited seeded rows in place on Phone B without duplicates or stale numbers.
 */
class CrossDeviceVehicleSyncTest {

    @Test
    fun resolveVehicleDocId_isInvariantWhenEditingVehicleNumberInCategorizedSlot() {
        val original = TmsVehVikas1MasterData.getAllRecords().first {
            it.pageNumber == 1 && it.vehicleCategory == "VEH 1"
        }
        val edited = original.copy(
            rawVehicleNumber = "5866-5867",
            normalizedVehicles = VehicleNormalizer.getNormalizedStorageString("5866-5867")
        )

        val originalId = VehicleCloudReconciler.resolveVehicleDocId(original)
        val editedId = VehicleCloudReconciler.resolveVehicleDocId(edited)

        assertEquals("Categorized doc ID must not drift when vehicle number changes", originalId, editedId)

        val preserved = original.copy(cloudDocId = "p1_VEH_1_5866_345_Sunil_Singh_Pan")
        val preservedEdit = preserved.copy(rawVehicleNumber = "5866-5867")
        assertEquals(
            "Explicit cloudDocId must always be preserved across edits",
            "p1_VEH_1_5866_345_Sunil_Singh_Pan",
            VehicleCloudReconciler.resolveVehicleDocId(preservedEdit)
        )
    }

    @Test
    fun phoneB_directoryMode_reconcilesAdminEditFromSingleOrFullCloudSnapshotWithoutDuplicates() = runBlocking {
        // Fresh Phone B starts with all 465 seeded local rows (cloudDocId == "")
        val phoneBDao = FakeVehicleDao(TmsVehVikas1MasterData.getAllRecords())
        val phoneBRepo = VehicleRepository(vehicleDao = phoneBDao)

        // Verify initial local state on Phone B has 5866 and NOT 5867
        assertTrue(phoneBRepo.searchVehicles("5866", onlyVehicleNumbers = true).first().any { it.pageNumber == 1 })
        assertFalse(phoneBRepo.searchVehicles("5867", onlyVehicleNumbers = true).first().any { it.pageNumber == 1 })

        // Case A: Admin on Phone A edited Page 1 VEH 1 ("5866" -> "5866-5867") under a legacy or canonical docId
        val cloudDirectoryDelta = listOf(
            VehicleRecord(
                id = 0,
                pageNumber = 1,
                rawVehicleNumber = "5866-5867",
                normalizedVehicles = "5866,5867",
                teamMemberNumber = "",
                teamMemberName = "",
                mobileNumber = "",
                department = "",
                vehicleLabel = "",
                vehicleCategory = "VEH 1",
                sourceBlock = 1,
                sourceFileName = TmsVehVikas1MasterData.SOURCE_FILE_NAME,
                cloudDocId = "p1_VEH_1_5866_345_Sunil_Singh_Pan"
            )
        )

        VehicleCloudReconciler.reconcileDirectory(phoneBDao, cloudDirectoryDelta)

        // Phone B record count must stay 465 (no duplicate Row 466!)
        assertEquals(465, phoneBDao.getRecordCount())

        // Searching "5867", "5866", or "5866-5867" must return the updated Page 1 VEH 1 record
        val match5867 = phoneBRepo.searchVehicles("5867", onlyVehicleNumbers = true).first()
        assertEquals(1, match5867.size)
        assertEquals("5866-5867", match5867.first().rawVehicleNumber)
        assertEquals("p1_VEH_1_5866_345_Sunil_Singh_Pan", match5867.first().cloudDocId)

        // Original "5866" slot must no longer exist separately
        val match5866 = phoneBRepo.searchVehicles("5866", onlyVehicleNumbers = true).first()
        assertEquals(1, match5866.size)
        assertEquals("5866-5867", match5866.first().rawVehicleNumber)

        // Case B: Subsequent full-465 cloud directory snapshot & follow-up Admin edit ("5866-5867-9999")
        val fullCloudDir = TmsVehVikas1MasterData.getAllRecords().map { rec ->
            val docId = if (rec.pageNumber == 1 && rec.vehicleCategory == "VEH 1") {
                "p1_VEH_1_5866_345_Sunil_Singh_Pan"
            } else {
                VehicleCloudReconciler.resolveVehicleDocId(rec)
            }
            val raw = if (rec.pageNumber == 1 && rec.vehicleCategory == "VEH 1") {
                "5866-5867-9999"
            } else {
                rec.rawVehicleNumber
            }
            rec.copy(
                id = 0,
                rawVehicleNumber = raw,
                normalizedVehicles = VehicleNormalizer.getNormalizedStorageString(raw),
                teamMemberNumber = "",
                teamMemberName = "",
                mobileNumber = "",
                department = "",
                cloudDocId = docId
            )
        }
        VehicleCloudReconciler.reconcileDirectory(phoneBDao, fullCloudDir)

        assertEquals(465, phoneBDao.getRecordCount())
        val match9999 = phoneBRepo.searchVehicles("9999", onlyVehicleNumbers = true).first()
        assertTrue(match9999.any { it.pageNumber == 1 && it.rawVehicleNumber == "5866-5867-9999" })
    }

    @Test
    fun phoneB_permittedVehicleMode_reconcilesAdminEditInPlaceAndPropagatesDeletes() = runBlocking {
        val phoneBDao = FakeVehicleDao(TmsVehVikas1MasterData.getAllRecords())
        val phoneBRepo = VehicleRepository(vehicleDao = phoneBDao)

        // Admin edits Page 1 VEH 1 and pushes full 465 records to /vehicles
        val cloudVehicles = TmsVehVikas1MasterData.getAllRecords().map { rec ->
            val docId = VehicleCloudReconciler.resolveVehicleDocId(rec)
            val raw = if (rec.pageNumber == 1 && rec.vehicleCategory == "VEH 1") "5866-5867" else rec.rawVehicleNumber
            rec.copy(
                id = 0,
                rawVehicleNumber = raw,
                normalizedVehicles = VehicleNormalizer.getNormalizedStorageString(raw),
                cloudDocId = docId
            )
        }
        VehicleCloudReconciler.reconcileVehicles(phoneBDao, cloudVehicles)

        assertEquals(465, phoneBDao.getRecordCount())
        val hit = phoneBRepo.searchVehicles("5867", onlyVehicleNumbers = true).first()
        assertEquals(1, hit.size)
        assertEquals("5866-5867", hit.first().rawVehicleNumber)
        assertEquals("Sunil Singh Panwar", hit.first().teamMemberName)

        // Admin deletes Page 155 VEH 3 from cloud -> Phone B removes it cleanly
        val afterDeleteCloud = cloudVehicles.filterNot { it.pageNumber == 155 && it.vehicleCategory == "VEH 3" }
        VehicleCloudReconciler.reconcileVehicles(phoneBDao, afterDeleteCloud)

        assertEquals(464, phoneBDao.getRecordCount())
        assertTrue(phoneBDao.getAllRecords().none { it.pageNumber == 155 && it.vehicleCategory == "VEH 3" })
    }

    private class FakeVehicleDao(initial: List<VehicleRecord> = emptyList()) : VehicleDao {
        private var nextId = 1L
        private val store = MutableStateFlow(
            initial.map { if (it.id == 0L) it.copy(id = nextId++) else it }
        )

        override fun getAllRecordsFlow(): Flow<List<VehicleRecord>> = store
        override suspend fun getAllRecords(): List<VehicleRecord> = store.value
        override suspend fun getRecordById(id: Long): VehicleRecord? = store.value.firstOrNull { it.id == id }
        override fun searchVehiclesFlow(query: String): Flow<List<VehicleRecord>> = store
        override suspend fun searchVehiclesDirect(query: String): List<VehicleRecord> = store.value
        override suspend fun getRecordsByPage(page: Int): List<VehicleRecord> =
            store.value.filter { it.pageNumber == page }
        override suspend fun searchTeamMembersDirect(query: String): List<VehicleRecord> = store.value
        override suspend fun searchByTeamMemberName(name: String): List<VehicleRecord> = store.value
        override fun searchTeamMembersFlow(query: String): Flow<List<VehicleRecord>> = store
        override fun searchAllFieldsFlow(query: String): Flow<List<VehicleRecord>> = store
        override suspend fun findDuplicate(
            pageNumber: Int,
            rawVehicle: String,
            memberNo: String,
            memberName: String
        ): VehicleRecord? = null

        override suspend fun insertRecord(record: VehicleRecord): Long {
            val id = if (record.id == 0L) nextId++ else record.id
            store.value = store.value.filterNot { it.id == id } + record.copy(id = id)
            return id
        }

        override suspend fun insertRecords(records: List<VehicleRecord>): List<Long> {
            val ids = mutableListOf<Long>()
            val added = records.map { rec ->
                val id = nextId++
                ids.add(id)
                rec.copy(id = id)
            }
            store.value = store.value + added
            return ids
        }

        override suspend fun updateRecord(record: VehicleRecord) {
            store.value = store.value.map { if (it.id == record.id) record else it }
        }

        override suspend fun deleteRecord(record: VehicleRecord) {
            store.value = store.value.filterNot { it.id == record.id }
        }

        override suspend fun getByCloudDocId(cloudDocId: String): VehicleRecord? =
            store.value.firstOrNull { it.cloudDocId == cloudDocId }

        override suspend fun deleteRecordsByIds(ids: List<Long>) {
            val idSet = ids.toSet()
            store.value = store.value.filterNot { it.id in idSet }
        }

        override suspend fun deleteRecordById(id: Long) {
            store.value = store.value.filterNot { it.id == id }
        }

        override suspend fun deleteAllRecords() {
            store.value = emptyList()
        }

        override fun getRecordCountFlow(): Flow<Int> = store.map { it.size }
        override suspend fun getRecordCount(): Int = store.value.size
    }
}
