package com.example.ai

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import com.example.data.local.AppDatabase
import com.example.data.model.UserAccount
import com.example.data.model.VehicleRecord
import com.example.data.repository.BusRouteRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class AiAssistantEngineTest {

    private lateinit var database: AppDatabase
    private lateinit var busRouteRepository: BusRouteRepository
    private lateinit var engine: AiAssistantEngine

    private val adminUser = UserAccount(
        userId = "admin",
        role = "ADMIN",
        passwordHash = "hash",
        showName = true,
        showDepartment = true,
        showMemberNo = true,
        showMobile = true,
        showBusRoute = true,
        showTransportHelpDesk = true,
        showAiAssistant = true,
        hasAllDetailsPermission = true
    )

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java)
            .allowMainThreadQueries()
            .build()
        busRouteRepository = BusRouteRepository()
        engine = AiAssistantEngine(database, busRouteRepository)

        // Seed test data
        runBlocking {
            database.vehicleDao().insertRecord(
                VehicleRecord(
                    id = 1,
                    pageNumber = 25,
                    teamMemberNumber = "1042",
                    teamMemberName = "Abhishek",
                    rawVehicleNumber = "HR55AB5181",
                    normalizedVehicles = "HR55AB5181,5181",
                    mobileNumber = "9876543210",
                    department = "FP"
                )
            )
            database.vehicleDao().insertRecord(
                VehicleRecord(
                    id = 2,
                    pageNumber = 12,
                    teamMemberNumber = "1088",
                    teamMemberName = "Vimal",
                    rawVehicleNumber = "DL1CAB1234",
                    normalizedVehicles = "DL1CAB1234,1234",
                    mobileNumber = "9811122233",
                    department = "HR"
                )
            )
            database.vehicleDao().insertRecord(
                VehicleRecord(
                    id = 3,
                    pageNumber = 15,
                    teamMemberNumber = "1099",
                    teamMemberName = "Rahul",
                    rawVehicleNumber = "UP16XY9999",
                    normalizedVehicles = "UP16XY9999,9999",
                    mobileNumber = "9899988877",
                    department = "IT"
                )
            )
        }
    }

    @After
    fun tearDown() {
        database.close()
    }

    @Test
    fun testFinalTestCase_SpokenHindiSpeech_Abhishek() = runBlocking {
        // User speech recognition produced Devanagari text: “अभिषेक की गाड़ी किस पेज पर है?”
        val response = engine.processQuery("अभिषेक की गाड़ी किस पेज पर है?", adminUser)

        assertNotNull(response.matchedVehicles)
        assertEquals(1, response.matchedVehicles.size)
        val matched = response.matchedVehicles.first()
        assertEquals("Abhishek", matched.teamMemberName)
        assertEquals("HR55AB5181", matched.rawVehicleNumber)
        assertEquals(25, matched.pageNumber)
        assertEquals("FP", matched.department)

        // Verifies exact required spoken text
        assertEquals(
            "Abhishek की vehicle HR55AB5181 page number 25 पर है और Department FP है।",
            response.spokenText
        )
        assertTrue(response.displayText.contains("Match 1"))
        assertTrue(response.displayText.contains("Page Number: 25"))
        assertTrue(response.displayText.contains("HR55AB5181"))
        assertTrue(response.displayText.contains("Abhishek"))
        assertTrue(response.displayText.contains("FP"))
    }

    @Test
    fun testEnglishHinglishSpeech_Abhishek() = runBlocking {
        val response = engine.processQuery("Abhishek ki gadi kis page per hai?", adminUser)

        assertNotNull(response.matchedVehicles)
        assertEquals(1, response.matchedVehicles.size)
        assertEquals(
            "Abhishek की vehicle HR55AB5181 page number 25 पर है और Department FP है।",
            response.spokenText
        )
    }

    @Test
    fun testDepartmentQuery_Hindi() = runBlocking {
        val response = engine.processQuery("अभिषेक किस department में है?", adminUser)

        assertNotNull(response.matchedVehicles)
        assertEquals(1, response.matchedVehicles.size)
        assertEquals(
            "Abhishek का Department FP है और vehicle HR55AB5181 page number 25 पर है।",
            response.spokenText
        )
    }

    @Test
    fun testTeamMemberNumberQuery() = runBlocking {
        val response = engine.processQuery("Abhishek ka team member number batao.", adminUser)

        assertNotNull(response.matchedVehicles)
        assertEquals(1, response.matchedVehicles.size)
        assertEquals(
            "Abhishek का Employee Number 1042 है, Department FP है और vehicle HR55AB5181 page number 25 पर है।",
            response.spokenText
        )
    }

    @Test
    fun testVimalAndRahulInDevanagari() = runBlocking {
        val vimalResponse = engine.processQuery("विमल की vehicle कौन सी है?", adminUser)
        assertEquals(1, vimalResponse.matchedVehicles.size)
        assertEquals("Vimal", vimalResponse.matchedVehicles.first().teamMemberName)

        val rahulResponse = engine.processQuery("राहुल किस पेज पर है?", adminUser)
        assertEquals(1, rahulResponse.matchedVehicles.size)
        assertEquals("Rahul", rahulResponse.matchedVehicles.first().teamMemberName)
    }

    @Test
    fun testMultipleRecordsForSameName() = runBlocking {
        // Add second Abhishek record
        database.vehicleDao().insertRecord(
            VehicleRecord(
                id = 4,
                pageNumber = 30,
                teamMemberNumber = "1043",
                teamMemberName = "Abhishek",
                rawVehicleNumber = "HR26DK9000",
                normalizedVehicles = "HR26DK9000,9000",
                mobileNumber = "9876543211",
                department = "Admin"
            )
        )

        val response = engine.processQuery("Abhishek की सभी vehicle information बताओ।", adminUser)
        assertEquals(2, response.matchedVehicles.size)
        assertTrue(response.spokenText.contains("Abhishek नाम के 2 records मिले हैं"))
        assertTrue(response.displayText.contains("Match 1"))
        assertTrue(response.displayText.contains("Match 2"))
    }

    @Test
    fun testNoMatchFound() = runBlocking {
        val response = engine.processQuery("क्रिश की गाड़ी", adminUser)
        assertEquals(
            AiAssistantEngine.NO_MATCH_MESSAGE,
            response.spokenText
        )
        assertEquals(
            AiAssistantEngine.NO_MATCH_MESSAGE,
            response.displayText
        )
    }

    @Test
    fun testStoppageQuery_Manesar() = runBlocking {
        val response = engine.processQuery("Manesar की stopping time क्या है?", adminUser)
        assertTrue(response.matchedStoppages.isNotEmpty())
        assertTrue(response.spokenText.contains("Manesar"))
        assertTrue(response.displayText.contains("Manesar"))
    }

    @Test
    fun testStoppageQuery_Devanagari_Manesar() = runBlocking {
        val response = engine.processQuery("मानेसर की stopping time बताओ", adminUser)
        assertTrue(response.matchedStoppages.isNotEmpty())
        assertTrue(response.spokenText.contains("Manesar"))
    }

    @Test
    fun testStoppageQuery_Sector9PetrolPump() = runBlocking {
        val response = engine.processQuery("Sector 9 Petrol Pump का stopping time क्या है?", adminUser)
        assertTrue(response.matchedStoppages.isNotEmpty())
        assertTrue(response.spokenText.contains("Sector 9 Petrol Pump"))
    }

    @Test
    fun testCountQuery_SeaHawk() = runBlocking {
        val response = engine.processQuery("Sea Hawk में कितनी गाड़ियाँ हैं?", adminUser)
        assertTrue(response.matchedRoutes.isNotEmpty())
        assertTrue(response.spokenText.contains("Sea Hawk"))
        assertTrue(response.spokenText.contains("vehicles"))
    }

    @Test
    fun testCountQuery_GeneralShift() = runBlocking {
        val response = engine.processQuery("General Shift में कितनी गाड़ियाँ चलती हैं?", adminUser)
        assertTrue(response.matchedRoutes.isNotEmpty())
        assertTrue(response.spokenText.contains("General Shift") || response.spokenText.contains("G Shift"))
        assertTrue(response.spokenText.contains("unique vehicles"))
    }

    @Test
    fun testFollowUpQuery_VehicleDetails() = runBlocking {
        // First query: vehicle 5181
        val firstResponse = engine.processQuery("5181 गाड़ी किस page पर है?", adminUser)
        assertEquals(1, firstResponse.matchedVehicles.size)

        // Follow-up query: "इसका नाम क्या है?"
        val followUpName = engine.processQuery("इसका नाम क्या है?", adminUser, previousResponse = firstResponse)
        assertTrue(followUpName.spokenText.contains("Abhishek"))

        // Follow-up query: "Department क्या है?"
        val followUpDept = engine.processQuery("Department क्या है?", adminUser, previousResponse = firstResponse)
        assertTrue(followUpDept.spokenText.contains("FP"))
    }

    @Test
    fun testFollowUpQuery_StoppageShift() = runBlocking {
        // First query: Manesar stoppage
        val firstResponse = engine.processQuery("Manesar की stopping time बताओ", adminUser)
        assertTrue(firstResponse.matchedStoppages.isNotEmpty())

        // Follow-up query: "G shift वाली timing क्या है?"
        val followUpShift = engine.processQuery("G shift वाली timing क्या है?", adminUser, previousResponse = firstResponse)
        assertTrue(followUpShift.spokenText.contains("G Shift"))
        assertTrue(followUpShift.spokenText.contains("Manesar"))
    }
}
