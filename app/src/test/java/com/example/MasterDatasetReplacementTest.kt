package com.example

import com.example.data.local.MasterDatasetDao
import com.example.data.local.TmsVehVikas1MasterData
import com.example.data.local.VehicleDao
import com.example.data.model.DatasetImportHistory
import com.example.data.model.VehicleDatasetBackup
import com.example.data.model.VehicleRecord
import com.example.data.repository.VehicleRepository
import com.example.data.util.MasterDatasetValidator
import com.example.data.util.PdfRegisterParser
import com.example.data.util.VehicleNormalizer
import com.example.data.util.VehicleReconciliationEngine
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/**
 * Pure-JVM verification suite for DNHA ACADEMY Old-vs-New PDF Reconciliation,
 * 6-block full-width PDF extraction (465 complete records), search accuracy across
 * hyphen/slash multi-vehicle formats, verified backup/restore, and rollback safety.
 */
class MasterDatasetReplacementTest {

    private fun resolveAssetPdf(relativeFromModule: String, fallbackFromRoot: String): File {
        val candidates = listOf(File(relativeFromModule), File(fallbackFromRoot))
        return candidates.firstOrNull { it.exists() }
            ?: error("PDF not found in ${candidates.map { it.absolutePath }}")
    }

    @Test
    fun liveKotlinPdfParser_extractsFullWidth6BlocksAnd465CompleteRecords() {
        val pdfFile = resolveAssetPdf(
            "src/main/assets/TMS_VEH_VIKAS_1.pdf",
            "app/src/main/assets/TMS_VEH_VIKAS_1.pdf"
        )
        val parsed = PdfRegisterParser.parsePdf(pdfFile.readBytes(), TmsVehVikas1MasterData.SOURCE_FILE_NAME)

        assertNull("Expected zero parser errors, got: ${parsed.errorMessage}", parsed.errorMessage)
        assertEquals("Total populated records extracted must be 465", 465, parsed.records.size)
        assertEquals(0, parsed.emptyRowsSkipped)

        val report = parsed.validationReport
        assertNotNull("Validation report must be generated", report)
        report!!
        assertTrue("Report must be ready for replacement", report.isReadyForReplacement)
        assertEquals(465, report.totalExtracted)
        assertEquals(1, report.minPageNumber)
        assertEquals(155, report.maxPageNumber)
        assertEquals(155, report.uniquePagesCount)
        assertTrue("No pages should be missing in 1..155", report.missingPagesInRange.isEmpty())

        // Verify all 6 parallel blocks independently
        assertEquals(76, report.recordsByBlock[1])
        assertEquals(76, report.recordsByBlock[2])
        assertEquals(76, report.recordsByBlock[3])
        assertEquals(79, report.recordsByBlock[4])
        assertEquals(79, report.recordsByBlock[5])
        assertEquals(79, report.recordsByBlock[6])

        // Verify all 3 vehicle categories
        assertEquals(155, report.recordsByCategory["VEH 1"])
        assertEquals(155, report.recordsByCategory["VEH 2"])
        assertEquals(155, report.recordsByCategory["VEH 3"])

        // Verify 100% exact field-for-field equality on all 465 records
        val masterRecords = TmsVehVikas1MasterData.getAllRecords()
        assertEquals(465, masterRecords.size)
        val (matches, msg) = MasterDatasetValidator.verifyPersistedMatchesStaging(
            staging = masterRecords,
            persisted = parsed.records
        )
        assertTrue("Live full-width PDF parser output must match bundled master dataset 100%: $msg", matches)
    }

    @Test
    fun oldVsNewPdfReconciliation_linksEmployeesVehiclesAndAppliesConfirmedRules() {
        val oldFullPdf = resolveAssetPdf(
            "../public/assets/aistudio/TMS_VEH_VIKAS_1_685408a6.pdf",
            "public/assets/aistudio/TMS_VEH_VIKAS_1_685408a6.pdf"
        )
        val newFullPdf = resolveAssetPdf(
            "src/main/assets/TMS_VEH_VIKAS_1.pdf",
            "app/src/main/assets/TMS_VEH_VIKAS_1.pdf"
        )

        val oldParsed = PdfRegisterParser.parsePdf(oldFullPdf.readBytes(), "OLD_TMS_VEH_VIKAS_1.pdf")
        val newParsed = PdfRegisterParser.parsePdf(newFullPdf.readBytes(), TmsVehVikas1MasterData.SOURCE_FILE_NAME)

        assertEquals(459, oldParsed.records.size)
        assertEquals(465, newParsed.records.size)

        val reconciliation = VehicleReconciliationEngine.reconcile(
            oldRecords = oldParsed.records,
            newRecords = newParsed.records,
            sourceFileName = TmsVehVikas1MasterData.SOURCE_FILE_NAME
        )
        val report = reconciliation.report

        // Total counts
        assertEquals(459, report.oldTotalCount)
        assertEquals(465, report.newTotalCount)
        assertEquals(465, report.reconciledTotalCount)

        // Matched employees across both PDFs (452 numeric emp ID matches + 3 blank emp matches including duplicates = 456 pairs)
        assertTrue(report.matchedEmployees.size >= 455)

        // Newly added employees (9 completed/new employees across Pages 150-155)
        assertEquals(9, report.newlyAddedEmployees.size)
        val newEmpNos = report.newlyAddedEmployees.map { it.teamMemberNumber }.toSet()
        assertTrue(newEmpNos.containsAll(listOf("2292", "3325", "2449", "1745", "422", "2584", "1121", "3310", "2330")))

        // Newly added vehicles to existing employees (including Garry Gill, Baldev Kumar, Shiv Kumar, Abhishek Biswas, Amit, Vikram Verma, Vikas Anand, Sachin Surya, Deepak, Farman Ali, Ashish Narayan Singh)
        val addedVehEmps = report.newlyAddedVehicles.map { it.teamMemberNumber }.toSet()
        assertTrue(addedVehEmps.containsAll(listOf("3410", "3499", "3337", "491", "3348", "2268", "1982", "2213", "1091", "3071", "3544")))

        // Changed vehicle assignments use New PDF numbers cleanly per confirmed rule
        val vikrant = reconciliation.reconciledRecords.single { it.teamMemberNumber == "3206" }
        assertEquals("6359", vikrant.rawVehicleNumber)
        val balraj = reconciliation.reconciledRecords.single { it.teamMemberNumber == "1655" }
        assertEquals("9225", balraj.rawVehicleNumber)
        assertTrue(report.changedVehicleAssignments.any { it.teamMemberNumber == "3206" && it.oldVehicleNumber == "6659" && it.newVehicleNumber == "6359" })

        // Changed VEH Category detected: GAGANDEEP (1170) moved from VEH 1 -> VEH 3 on Page 154
        assertTrue(
            report.changedPageOrCategoryAssignments.any {
                it.teamMemberNumber == "1170" &&
                    it.oldVehicleCategory == "VEH 1" &&
                    it.vehicleCategory == "VEH 3"
            }
        )

        // Page 150 VEH 3 outdated typo "3189 / GAJENDER SHARMA" removed per confirmed rule
        assertFalse(reconciliation.reconciledRecords.any { it.rawVehicleNumber == "3189" || it.teamMemberName.contains("GAJENDER", ignoreCase = true) })
        assertTrue(report.missingOrRemovedAssignments.any { it.oldVehicleNumber == "3189" })
        val p150v3 = reconciliation.reconciledRecords.single { it.pageNumber == 150 && it.vehicleCategory == "VEH 3" }
        assertEquals("2330", p150v3.teamMemberNumber)
        assertEquals("RAMESH", p150v3.teamMemberName)
        assertEquals("9407", p150v3.rawVehicleNumber)

        // Complete Block 6 on Pages 152-155 (no blank fields)
        val p152v3 = reconciliation.reconciledRecords.single { it.pageNumber == 152 && it.vehicleCategory == "VEH 3" }
        assertEquals("3325", p152v3.teamMemberNumber)
        assertEquals("AMAN GAUTAM", p152v3.teamMemberName)

        val p155v3 = reconciliation.reconciledRecords.single { it.pageNumber == 155 && it.vehicleCategory == "VEH 3" }
        assertEquals("3310", p155v3.teamMemberNumber)
        assertEquals("RAJAN CHAUHAN", p155v3.teamMemberName)
        assertEquals("8683025122", p155v3.mobileNumber)
        assertEquals("PRD-ECU-CS", p155v3.department)

        // Only 3 source rows in the complete dataset require manual review
        assertEquals(3, report.manualReviewRecords.size)
    }

    @Test
    fun allRequiredSearchTests_passAcrossHyphenSlashMultiVehiclesAndAllCategories() = runBlocking {
        val fakeVehicleDao = InMemoryVehicleDao(TmsVehVikas1MasterData.getAllRecords())
        val repo = VehicleRepository(vehicleDao = fakeVehicleDao)

        // 1. Vehicle 5181 exact match
        val res5181 = repo.searchVehicles("5181", onlyVehicleNumbers = true).first()
        assertEquals(1, res5181.size)
        assertEquals("Vimal Singh", res5181.first().teamMemberName)
        assertEquals("1113", res5181.first().teamMemberNumber)

        // 2. Last 4 digits & individual token searches on hyphen/slash multi-vehicle records
        assertTrue(repo.searchVehicles("HR26DQ1091", onlyVehicleNumbers = true).first().any { it.teamMemberNumber == "491" && it.rawVehicleNumber == "9933-1091" })
        assertTrue(repo.searchVehicles("9631", onlyVehicleNumbers = true).first().any { it.teamMemberNumber == "1982" && it.rawVehicleNumber == "8508-9631" })
        assertTrue(repo.searchVehicles("8613", onlyVehicleNumbers = true).first().any { it.teamMemberNumber == "2213" && it.rawVehicleNumber == "3971-8613" })
        assertTrue(repo.searchVehicles("HR26AB4780", onlyVehicleNumbers = true).first().any { it.teamMemberNumber == "3410" && it.rawVehicleNumber == "5217/0072/4780" })
        assertTrue(repo.searchVehicles("0249", onlyVehicleNumbers = true).first().any { it.teamMemberNumber == "3544" && it.rawVehicleNumber == "0822/9354/3179/0249" })
        assertTrue(repo.searchVehicles("5941", onlyVehicleNumbers = true).first().any { it.teamMemberNumber == "3718" && it.rawVehicleNumber == "7948-5941" })
        assertTrue(repo.searchVehicles("5404", onlyVehicleNumbers = true).first().any { it.teamMemberNumber == "843" && it.rawVehicleNumber == "5891-5404" })

        // 3. Employee number & name & department
        assertTrue(repo.searchVehicles("3310", onlyVehicleNumbers = false).first().any { it.teamMemberName == "RAJAN CHAUHAN" })
        assertTrue(repo.searchVehicles("0595", onlyVehicleNumbers = false).first().any { it.teamMemberName == "Dheeraj Kumar" })
        assertTrue(repo.searchVehicles("Aditya Sai Siddesh", onlyVehicleNumbers = false).first().any { it.rawVehicleNumber == "6325 BIKE" })
        assertTrue(repo.searchVehicles("PRD-ECU-CS", onlyVehicleNumbers = false).first().any { it.rawVehicleNumber == "9236" })

        // 4. Duplicate vehicle numbers return ALL employees
        val dup9225 = repo.searchVehicles("9225", onlyVehicleNumbers = true).first()
        assertEquals(2, dup9225.size)
        assertTrue(dup9225.any { it.teamMemberName == "Rajendra Kumar" && it.vehicleCategory == "VEH 1" })
        assertTrue(dup9225.any { it.teamMemberName == "Balraj Singh" && it.vehicleCategory == "VEH 2" })

        val dup7076 = repo.searchVehicles("7076", onlyVehicleNumbers = true).first()
        assertEquals(2, dup7076.size)

        // 5. VEH 1, VEH 2, VEH 3 categories & Pages 153-155
        assertEquals(155, repo.searchVehicles("VEH 1", onlyVehicleNumbers = false).first().size)
        assertEquals(155, repo.searchVehicles("VEH 2", onlyVehicleNumbers = false).first().size)
        assertEquals(155, repo.searchVehicles("VEH 3", onlyVehicleNumbers = false).first().size)

        val p153 = repo.searchVehicles("Page 153", onlyVehicleNumbers = true).first()
        val p154 = repo.searchVehicles("Page 154", onlyVehicleNumbers = true).first()
        val p155 = repo.searchVehicles("P155", onlyVehicleNumbers = true).first()
        assertEquals(3, p153.size)
        assertEquals(3, p154.size)
        assertEquals(3, p155.size)
        assertTrue(p153.all { it.teamMemberName.isNotBlank() && it.teamMemberNumber.isNotBlank() })
        assertTrue(p154.all { it.teamMemberName.isNotBlank() && it.teamMemberNumber.isNotBlank() })
        assertTrue(p155.all { it.teamMemberName.isNotBlank() && it.teamMemberNumber.isNotBlank() })
    }

    @Test
    fun safeReplacement_createsVerifiedBackupReplacesOnlyVehicleRecordsRestoresAndRollsBack() = runBlocking {
        val oldLegacyRecords = listOf(
            VehicleRecord(
                id = 1,
                pageNumber = 150,
                rawVehicleNumber = "3189",
                normalizedVehicles = "3189",
                teamMemberNumber = "GAJENDER SHARMA",
                teamMemberName = "GAJENDER SHARMA",
                mobileNumber = "",
                department = "",
                sourceFileName = "OLD_LEGACY.pdf"
            )
        )

        val fakeVehicleDao = InMemoryVehicleDao(oldLegacyRecords)
        val fakeMasterDao = InMemoryMasterDatasetDao()
        val repo = VehicleRepository(
            vehicleDao = fakeVehicleDao,
            masterDatasetDao = fakeMasterDao
        )

        val newMaster = TmsVehVikas1MasterData.getAllRecords()
        val replaceResult = repo.replaceMasterDatasetSafely(
            stagedRecords = newMaster,
            sourceFileName = TmsVehVikas1MasterData.SOURCE_FILE_NAME,
            emptyRowsSkipped = 0
        )
        assertTrue("Safe replacement must succeed: ${replaceResult.exceptionOrNull()}", replaceResult.isSuccess)

        val completion = replaceResult.getOrThrow()
        assertEquals(1, completion.previousRecordCount)
        assertEquals(465, completion.extractedCount)
        assertEquals(465, completion.importedCount)
        assertEquals(465, completion.verifiedCount)
        assertEquals(3, completion.reviewRequiredCount)
        assertNotNull(completion.backupId)

        val activeAfter = fakeVehicleDao.getAllRecords()
        assertEquals(465, activeAfter.size)
        assertFalse(activeAfter.any { it.rawVehicleNumber == "3189" })

        // Verify restore
        val restoreResult = repo.restoreFromBackup(completion.backupId!!)
        assertTrue(restoreResult.isSuccess)
        assertEquals(1, fakeVehicleDao.getAllRecords().size)

        // Verify automatic rollback on write failure
        fakeVehicleDao.dropLastRecordOnBulkInsert = true
        val failingReplace = repo.replaceMasterDatasetSafely(
            stagedRecords = newMaster,
            sourceFileName = "CORRUPT_SIMULATION.pdf",
            emptyRowsSkipped = 0
        )
        assertTrue(failingReplace.isFailure)
        assertEquals(1, fakeVehicleDao.getAllRecords().size)
        assertEquals("ROLLED_BACK", fakeMasterDao.getAllImportHistory().first().status)
    }

    // ---- In-Memory Fake DAOs for Pure-JVM Testing ----

    private class InMemoryVehicleDao(initial: List<VehicleRecord> = emptyList()) : VehicleDao {
        private var nextId = 1L
        private val store = MutableStateFlow(
            initial.map { if (it.id == 0L) it.copy(id = nextId++) else it }
        )
        var dropLastRecordOnBulkInsert = false

        override fun getAllRecordsFlow(): Flow<List<VehicleRecord>> = store
        override suspend fun getAllRecords(): List<VehicleRecord> = store.value
        override suspend fun getRecordById(id: Long): VehicleRecord? = store.value.firstOrNull { it.id == id }
        override fun searchVehiclesFlow(query: String): Flow<List<VehicleRecord>> =
            store.map { list -> list.filter { it.rawVehicleNumber.contains(query, true) } }
        override suspend fun searchVehiclesDirect(query: String): List<VehicleRecord> =
            store.value.filter { it.rawVehicleNumber.contains(query, true) }
        override suspend fun getRecordsByPage(page: Int): List<VehicleRecord> =
            store.value.filter { it.pageNumber == page }
        override suspend fun searchTeamMembersDirect(query: String): List<VehicleRecord> =
            store.value.filter { it.teamMemberName.contains(query, true) }
        override suspend fun searchByTeamMemberName(name: String): List<VehicleRecord> =
            store.value.filter { it.teamMemberName.contains(name, true) }
        override fun searchTeamMembersFlow(query: String): Flow<List<VehicleRecord>> =
            store.map { list -> list.filter { it.teamMemberName.contains(query, true) } }
        override fun searchAllFieldsFlow(query: String): Flow<List<VehicleRecord>> = store
        override suspend fun findDuplicate(
            pageNumber: Int,
            rawVehicle: String,
            memberNo: String,
            memberName: String
        ): VehicleRecord? = store.value.firstOrNull {
            it.pageNumber == pageNumber &&
                it.rawVehicleNumber == rawVehicle &&
                it.teamMemberNumber == memberNo &&
                it.teamMemberName == memberName
        }

        override suspend fun insertRecord(record: VehicleRecord): Long {
            val id = if (record.id == 0L) nextId++ else record.id
            store.value = store.value.filterNot { it.id == id } + record.copy(id = id)
            return id
        }

        override suspend fun insertRecords(records: List<VehicleRecord>): List<Long> {
            val toInsert = if (dropLastRecordOnBulkInsert && records.size > 1) {
                dropLastRecordOnBulkInsert = false
                records.dropLast(1)
            } else {
                records
            }
            val ids = mutableListOf<Long>()
            val added = toInsert.map { rec ->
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

    private class InMemoryMasterDatasetDao : MasterDatasetDao {
        private var nextBackupId = 1L
        private var nextHistoryId = 1L
        private val backups = MutableStateFlow<List<VehicleDatasetBackup>>(emptyList())
        private val history = MutableStateFlow<List<DatasetImportHistory>>(emptyList())

        override fun getAllBackupsFlow(): Flow<List<VehicleDatasetBackup>> = backups
        override suspend fun getAllBackups(): List<VehicleDatasetBackup> = backups.value
        override suspend fun getBackupById(backupId: Long): VehicleDatasetBackup? =
            backups.value.firstOrNull { it.id == backupId }
        override suspend fun getLatestBackup(): VehicleDatasetBackup? = backups.value.firstOrNull()
        override suspend fun insertBackup(backup: VehicleDatasetBackup): Long {
            val id = if (backup.id == 0L) nextBackupId++ else backup.id
            backups.value = listOf(backup.copy(id = id)) + backups.value.filterNot { it.id == id }
            return id
        }
        override suspend fun deleteBackupById(backupId: Long) {
            backups.value = backups.value.filterNot { it.id == backupId }
        }
        override fun getAllImportHistoryFlow(): Flow<List<DatasetImportHistory>> = history
        override suspend fun getAllImportHistory(): List<DatasetImportHistory> = history.value
        override suspend fun insertImportHistory(entry: DatasetImportHistory): Long {
            val id = if (entry.id == 0L) nextHistoryId++ else entry.id
            history.value = listOf(entry.copy(id = id)) + history.value.filterNot { it.id == id }
            return id
        }
    }
}
