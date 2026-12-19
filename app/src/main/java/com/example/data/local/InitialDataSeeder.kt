package com.example.data.local

import com.example.data.model.TransportHelpDeskContact
import com.example.data.model.UserAccount
import com.example.data.model.VehicleRecord
import com.example.data.util.VehicleNormalizer

object InitialDataSeeder {

    fun getDefaultUsers(): List<UserAccount> {
        return listOf(
            UserAccount(
                userId = "Admin",
                role = "ADMIN",
                passwordHash = "",
                showName = true,
                showMemberNo = true,
                showMobile = true,
                showDepartment = true,
                showBusRoute = true,
                showTransportHelpDesk = true,
                showAiAssistant = true,
                showHamburgerMenu = true,
                showAllTeamMembers = true,
                showHelpMenu = true,
                hasAllDetailsPermission = true,
                displayName = "Administrator"
            ),
            UserAccount(
                userId = "Denso",
                role = "USER",
                passwordHash = "",
                showName = false,
                showMemberNo = false,
                showMobile = false,
                showDepartment = false,
                showBusRoute = false,
                showTransportHelpDesk = false,
                showAiAssistant = false,
                showHamburgerMenu = false,
                showAllTeamMembers = false,
                showHelpMenu = false,
                hasAllDetailsPermission = false,
                displayName = "Denso User"
            )
        )
    }

    fun getDefaultHelpDeskContacts(): List<TransportHelpDeskContact> {
        return listOf(
            TransportHelpDeskContact(
                companyName = "Sea Hawk",
                supervisorName = "Rajeev Kumar",
                supervisorMobile = "+91 9899610285",
                officeMobile = "+91 9999644915",
                officeInchargeName = "",
                officeInchargeMobile = "",
                additionalContactType = "",
                additionalContactName = "",
                additionalContactMobile = "",
                notes = "Sea Hawk Transport Services",
                sortOrder = 1
            ),
            TransportHelpDeskContact(
                companyName = "Rajeev Travels",
                supervisorName = "Vishal",
                supervisorMobile = "+91 6387539325",
                officeMobile = "+91 9212299886",
                officeInchargeName = "",
                officeInchargeMobile = "",
                additionalContactType = "",
                additionalContactName = "",
                additionalContactMobile = "",
                notes = "Rajeev Travels Transport Services",
                sortOrder = 2
            ),
            TransportHelpDeskContact(
                companyName = "Expatria",
                supervisorName = "Rinku",
                supervisorMobile = "+91 9560028412",
                officeMobile = "",
                officeInchargeName = "Vikaram",
                officeInchargeMobile = "+91 8750696286",
                additionalContactType = "",
                additionalContactName = "",
                additionalContactMobile = "",
                notes = "Expatria Transport Services",
                sortOrder = 3
            )
        )
    }

    /**
     * Converts raw parsed cells from the PDF register into structured VehicleRecord models,
     * preserving exact raw text, leading zeros, separators, suffixes, and source metadata.
     */
    fun createRecord(
        page: Int,
        veh: String,
        memberNo: String,
        memberName: String,
        contact: String,
        dept: String,
        vehicleCategory: String = "",
        sourceBlock: Int = 0,
        needsReview: Boolean = false,
        reviewNotes: String = "",
        sourceFileName: String = TmsVehVikas1MasterData.SOURCE_FILE_NAME
    ): VehicleRecord {
        val cleanVeh = veh.trim()
        val normalized = VehicleNormalizer.getNormalizedStorageString(cleanVeh)
        val label = VehicleNormalizer.extractVehicleLabel(cleanVeh)
        return VehicleRecord(
            pageNumber = page,
            rawVehicleNumber = cleanVeh,
            normalizedVehicles = normalized,
            teamMemberNumber = memberNo.trim(),
            teamMemberName = memberName.trim(),
            mobileNumber = contact.trim(),
            department = dept.trim(),
            vehicleLabel = label,
            vehicleCategory = vehicleCategory.trim(),
            sourceBlock = sourceBlock,
            needsReview = needsReview,
            reviewNotes = reviewNotes,
            sourceFileName = sourceFileName
        )
    }

    /**
     * Complete and verified active master dataset from "TMS VEH VIKAS 1.pdf"
     * (All 6 parallel blocks, Pages 1 to 155, 459 populated records).
     */
    fun getInitialVehicleRecords(): List<VehicleRecord> {
        return TmsVehVikas1MasterData.getAllRecords()
    }
}
