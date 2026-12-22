package com.example

import com.example.data.local.InitialDataSeeder
import com.example.data.model.BusShift
import com.example.data.repository.BusRouteRepository
import com.example.data.util.BusRouteTimeNormalizer
import com.example.data.util.VehicleNormalizer
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ExampleUnitTest {

    @Test
    fun testVehicleNormalizerExtractsTokensCorrectly() {
        // Multi-number cell
        val tokens1 = VehicleNormalizer.extractNumericTokens("2350/7076")
        assertEquals(listOf("2350", "7076"), tokens1)

        // Backslash multi-number
        val tokens2 = VehicleNormalizer.extractNumericTokens("5078\\6414")
        assertEquals(listOf("5078", "6414"), tokens2)

        // Number with letters (do NOT count letters as vehicle numbers)
        val tokens3 = VehicleNormalizer.extractNumericTokens("6673 BIKE")
        assertEquals(listOf("6673"), tokens3)
        assertEquals("BIKE", VehicleNormalizer.extractVehicleLabel("6673 BIKE"))

        val tokens4 = VehicleNormalizer.extractNumericTokens("8577 V")
        assertEquals(listOf("8577"), tokens4)
        assertEquals("V", VehicleNormalizer.extractVehicleLabel("8577 V"))

        // Leading zeros preserved as string
        val tokens5 = VehicleNormalizer.extractNumericTokens("0854")
        assertEquals(listOf("0854"), tokens5)
    }

    @Test
    fun testVehicleMatchingLogic() {
        // Search 5866
        assertTrue(VehicleNormalizer.matchesVehicle("5866", "5866", "5866"))

        // Search multi-value 7076 in "2350/7076"
        assertTrue(VehicleNormalizer.matchesVehicle("2350/7076", "2350,7076", "7076"))
        assertTrue(VehicleNormalizer.matchesVehicle("2350/7076", "2350,7076", "2350"))

        // Search 6673 for "6673 BIKE"
        assertTrue(VehicleNormalizer.matchesVehicle("6673 BIKE", "6673", "6673"))

        // Search 0854 with leading zero
        assertTrue(VehicleNormalizer.matchesVehicle("0854", "0854", "0854"))
        assertTrue(VehicleNormalizer.matchesVehicle("0854", "0854", "854"))

        // Non matching
        assertFalse(VehicleNormalizer.matchesVehicle("5866", "5866", "9999"))
    }

    @Test
    fun testPasswordHashing() {
        val sampleSecret = "TestSecret_#9482!"
        val hash1 = VehicleNormalizer.hashPassword(sampleSecret)
        val hash2 = VehicleNormalizer.hashPassword(sampleSecret)

        assertTrue(hash1.startsWith("pbkdf2$"))
        assertTrue(hash2.startsWith("pbkdf2$"))
        // Salted hashes of the same input must differ
        assertFalse(hash1 == hash2)
        // Constant-time PBKDF2 verification must succeed for matching secret and fail for mismatch
        assertTrue(VehicleNormalizer.verifyPassword(sampleSecret, hash1))
        assertTrue(VehicleNormalizer.verifyPassword(sampleSecret, hash2))
        assertFalse(VehicleNormalizer.verifyPassword("WrongSecret_000", hash1))
    }

    @Test
    fun testInitialDataSeederContainsOfficialPDFDataset() {
        val records = InitialDataSeeder.getInitialVehicleRecords()
        assertTrue(records.size >= 150)
        // Verify key records
        assertTrue(records.any { it.pageNumber == 1 && it.rawVehicleNumber == "5866" && it.teamMemberName == "Sunil Singh Panwar" })
        assertTrue(records.any { it.pageNumber == 73 && it.rawVehicleNumber == "6673 BIKE" && it.teamMemberName == "Kunal Sharma" })
        assertTrue(records.any { it.pageNumber == 3 && it.rawVehicleNumber == "0854" && it.teamMemberName == "Shekhar Raghav" })
        assertTrue(records.any { it.pageNumber == 152 && it.rawVehicleNumber == "7153" })
    }

    @Test
    fun testBusRouteTimeNormalizer() {
        val t1 = BusRouteTimeNormalizer.normalize("445", "A")
        assertEquals("04:45 AM", t1.displayTime)

        val t2 = BusRouteTimeNormalizer.normalize("655", "G")
        assertEquals("06:55 AM", t2.displayTime)

        val t3 = BusRouteTimeNormalizer.normalize("0700", "G")
        assertEquals("07:00 AM", t3.displayTime)

        val tDrop = BusRouteTimeNormalizer.normalize("Drop Only", "G")
        assertEquals("Drop Only", tDrop.displayTime)
        assertTrue(tDrop.isDropOnly)

        val tNa = BusRouteTimeNormalizer.normalize("NA", "G")
        assertEquals("N/A", tNa.displayTime)

        val tNaSlash = BusRouteTimeNormalizer.normalize("N/A", "A")
        assertEquals("N/A", tNaSlash.displayTime)
    }

    @Test
    fun testAuthoritativePdfRosterValidationAndIntegrity() {
        val repo = BusRouteRepository()
        repo.resetToAuthoritativePdfRoster()

        val report = repo.generateValidationReport()

        // Verify shifts and routes exist in the roster
        assertTrue(report.totalShifts >= 2)
        assertTrue(report.totalRoutes >= 14)
        assertTrue(report.totalVehicles >= 14)
        assertTrue(report.totalStoppages > 0)
        assertEquals(0, report.recordsRequiringReview)

        // Verify shift summaries contain G shift
        val gSummary = report.shiftSummaries.first { it.shift == BusShift.G }
        assertEquals(13, gSummary.routeCount)
        assertEquals(13, gSummary.vehicleCount)
        assertEquals(175, gSummary.stopCount)

        // Verify leading zeros preserved strictly as text
        val routes = repo.getAllActiveRoutes()
        assertTrue("0311 must be preserved with leading zero", routes.any { it.vehicleNumber == "0311" })
        assertTrue("0221 must be preserved with leading zero", routes.any { it.vehicleNumber == "0221" })
        assertTrue("0508 must be preserved with leading zero", routes.any { it.vehicleNumber == "0508" })
        assertTrue("0225 must be preserved with leading zero", routes.any { it.vehicleNumber == "0225" })

        // Verify A Shift Route with vehicle 9432
        val aRoute = routes.first { it.vehicleNumber == "9432" }
        assertEquals(BusShift.A, aRoute.shift)
        assertEquals("PALAM VIHAR TO DNHA & BACK", aRoute.routeName)
        assertEquals(17, aRoute.stops.size)
        // Check stop with NA
        val civilHospitalStop = aRoute.stops.find { it.stopName.contains("Civil Hospital", ignoreCase = true) }
        assertEquals("N/A", civilHospitalStop?.normalizedTime)

        // Verify Search for Basai in G Shift
        val resultsBasai = repo.searchRoutes(BusShift.G, null, "Basai")
        assertTrue(resultsBasai.isNotEmpty())
        assertTrue(resultsBasai.any { it.stop.stopName.contains("Basai", ignoreCase = true) })

        // Verify Search for Sikanderpur
        val resultsSik = repo.searchRoutes(BusShift.G, null, "Sikanderpur")
        assertTrue(resultsSik.isNotEmpty())

        // Verify Autocomplete
        val suggestions = repo.getStoppageSuggestions("Sik", BusShift.G)
        assertTrue(suggestions.isNotEmpty())
    }

    @Test
    fun testAdminEditingFlow() {
        val repo = BusRouteRepository()
        repo.resetToAuthoritativePdfRoster()

        val route1 = repo.getAllActiveRoutes().first { it.id == "G_R1" }
        // Admin edits vehicle number to a new number with leading zero
        val updated = route1.copy(vehicleNumber = "0999", supervisorContact = "9999999999")
        repo.updateRoute(updated)

        val retrieved = repo.getAllActiveRoutes().first { it.id == "G_R1" }
        assertEquals("0999", retrieved.vehicleNumber)
        assertEquals("9999999999", retrieved.supervisorContact)
        assertTrue(retrieved.isAdminModified)

        // Reset restores original PDF roster
        repo.resetToAuthoritativePdfRoster()
        val restored = repo.getAllActiveRoutes().first { it.id == "G_R1" }
        assertEquals("1354", restored.vehicleNumber)
    }

    @Test
    fun testTransportHelpDeskDefaultContacts() {
        val contacts = InitialDataSeeder.getDefaultHelpDeskContacts()
        assertEquals(3, contacts.size)

        // 1. Sea Hawk
        val seaHawk = contacts.first { it.companyName == "Sea Hawk" }
        assertEquals("Rajeev Kumar", seaHawk.supervisorName)
        assertEquals("+91 9899610285", seaHawk.supervisorMobile)
        assertEquals("+91 9999644915", seaHawk.officeMobile)

        // 2. Rajeev Travels - ensure updated mobile number
        val rajeevTravels = contacts.first { it.companyName == "Rajeev Travels" }
        assertEquals("Vishal", rajeevTravels.supervisorName)
        assertEquals("+91 6387539325", rajeevTravels.supervisorMobile)
        assertEquals("+91 9212299886", rajeevTravels.officeMobile)
        assertFalse("Old number 7056497575 must not be used", rajeevTravels.supervisorMobile.contains("7056497575"))

        // 3. Expatria
        val expatria = contacts.first { it.companyName == "Expatria" }
        assertEquals("Rinku", expatria.supervisorName)
        assertEquals("+91 9560028412", expatria.supervisorMobile)
        assertEquals("Vikaram", expatria.officeInchargeName)
        assertEquals("+91 8750696286", expatria.officeInchargeMobile)
    }

    @Test
    fun testAuthInputValidation() {
        assertTrue(com.example.firebase.FirebaseAuthHelper.isValidEmail("user@example.com"))
        assertTrue(com.example.firebase.FirebaseAuthHelper.isValidEmail("  vksu1995@gmail.com  "))
        assertFalse(com.example.firebase.FirebaseAuthHelper.isValidEmail("not-an-email"))
        assertFalse(com.example.firebase.FirebaseAuthHelper.isValidEmail(""))

        assertEquals("+919876543210", com.example.firebase.FirebaseAuthHelper.normalizePhoneToE164("9876543210"))
        assertEquals("+919876543210", com.example.firebase.FirebaseAuthHelper.normalizePhoneToE164("098765 43210"))
        assertEquals("+919876543210", com.example.firebase.FirebaseAuthHelper.normalizePhoneToE164("+91 98765-43210"))
        assertEquals("+14155552671", com.example.firebase.FirebaseAuthHelper.normalizePhoneToE164("+14155552671"))
        assertEquals(null, com.example.firebase.FirebaseAuthHelper.normalizePhoneToE164("12345"))
    }

    @Test
    fun testUserPermissionProfileDefaultsAndProjection() {
        val defaultUser = com.example.data.model.UserPermissionProfile.defaultForUser(
            uid = "uid_user_a",
            displayName = "Aarav Sharma",
            email = "aarav@example.com",
            isAdmin = false
        )
        assertEquals("USER", defaultUser.role)
        assertTrue(defaultUser.modules.vehicleSearch.view)
        assertTrue(defaultUser.modules.vehicleSearch.search)
        assertFalse(defaultUser.canViewBusRoutes)
        assertFalse(defaultUser.canViewHelpDesk)
        assertFalse(defaultUser.canViewAiAssistant)
        assertFalse(defaultUser.canViewTeamMembers)
        assertFalse(defaultUser.hasAnyDetailColumn)

        val projection = defaultUser.toUserAccountProjection()
        assertEquals("uid_user_a", projection.userId)
        assertEquals("Aarav Sharma", projection.displayName)
        assertFalse("Display name must never be hardcoded Denso", projection.displayName.equals("Denso", ignoreCase = true))
        assertFalse(projection.showBusRoute)
        assertFalse(projection.showTransportHelpDesk)
        assertFalse(projection.showAiAssistant)
        assertFalse(projection.showAllTeamMembers)

        // Blank displayName falls back cleanly to neutral "User"
        val unnamed = com.example.data.model.UserPermissionProfile.defaultForUser(
            uid = "uid_user_b",
            displayName = "",
            isAdmin = false
        )
        assertEquals("User", unnamed.toUserAccountProjection().displayName)

        // Granting Bus Routes to User A leaves User B strictly default-denied
        val grantedA = defaultUser.copy(
            modules = defaultUser.modules.copy(
                busRoutes = com.example.data.model.ModuleAccess(view = true, search = true)
            )
        )
        assertTrue(grantedA.canViewBusRoutes)
        assertFalse(grantedA.canViewHelpDesk)
        assertFalse(unnamed.canViewBusRoutes)
        assertTrue(grantedA.toUserAccountProjection().showBusRoute)
    }

    @Test
    fun testRegistrationValidationHelpers() {
        // Full Name validation
        assertTrue(com.example.firebase.FirebaseAuthHelper.isValidFullName("Vikas Kumar"))
        assertTrue(com.example.firebase.FirebaseAuthHelper.isValidFullName("  Al  "))
        assertFalse(com.example.firebase.FirebaseAuthHelper.isValidFullName(""))
        assertFalse(com.example.firebase.FirebaseAuthHelper.isValidFullName("A"))
        assertFalse(com.example.firebase.FirebaseAuthHelper.isValidFullName("X".repeat(81)))

        // Strict email format validation (reject spaces & malformed emails)
        assertTrue(com.example.firebase.FirebaseAuthHelper.isValidEmail("valid.user+tag@company.co.in"))
        assertFalse(com.example.firebase.FirebaseAuthHelper.isValidEmail("bad email@example.com"))
        assertFalse(com.example.firebase.FirebaseAuthHelper.isValidEmail("missingdomain@"))
        assertFalse(com.example.firebase.FirebaseAuthHelper.isValidEmail("@example.com"))

        // Registration password strength validation
        assertEquals(null, com.example.firebase.FirebaseAuthHelper.validatePasswordStrength("Secure123"))
        assertTrue(com.example.firebase.FirebaseAuthHelper.validatePasswordStrength("short1") != null)
        assertTrue(com.example.firebase.FirebaseAuthHelper.validatePasswordStrength("onlyletters") != null)
        assertTrue(com.example.firebase.FirebaseAuthHelper.validatePasswordStrength("12345678") != null)
    }

    @Test
    fun testBusRouteCloudSnapshotApplicationPreservesRoutesAndLeadingZeros() {
        val repo = BusRouteRepository()
        repo.resetToAuthoritativePdfRoster()
        val sampleRoute = repo.getAllActiveRoutes().first().copy(
            id = "G_CLOUD_1",
            vehicleNumber = "0042",
            routeName = "CLOUD SYNCED SECTOR 14"
        )
        BusRouteRepository.applyCloudRoutes(listOf(sampleRoute))

        val active = repo.getAllActiveRoutes()
        assertEquals(1, active.size)
        assertEquals("0042", active.first().vehicleNumber)
        assertEquals("CLOUD SYNCED SECTOR 14", active.first().routeName)
    }

    @Test
    fun testCloudDocIdAndSyncIndicatorStates() {
        val record = com.example.data.model.VehicleRecord(
            pageNumber = 1,
            rawVehicleNumber = "0508",
            normalizedVehicles = "0508",
            teamMemberNumber = "101",
            teamMemberName = "Vikas Kumar",
            mobileNumber = "9876543210",
            department = "IT",
            cloudDocId = "p1_veh_0508_101"
        )
        assertEquals("p1_veh_0508_101", record.cloudDocId)

        val contact = com.example.data.model.TransportHelpDeskContact(
            companyName = "Sea Hawk",
            cloudDocId = "hd_sea_hawk"
        )
        assertEquals("hd_sea_hawk", contact.cloudDocId)

        val member = com.example.data.model.TeamMember(
            sNo = "1",
            teamMemberNumber = "3469",
            teamMemberName = "Rochak Acharya",
            contactNumber = "9799672431",
            gender = "Male",
            department = "HRD",
            cloudDocId = "tm_3469"
        )
        assertEquals("tm_3469", member.cloudDocId)

        assertEquals(
            setOf("LIVE", "SYNCING", "OFFLINE", "ERROR"),
            com.example.ui.viewmodel.SyncIndicatorState.entries.map { it.name }.toSet()
        )
    }
}


