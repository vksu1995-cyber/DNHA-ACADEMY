package com.example.data.local

import com.example.data.model.BusRouteRecord
import com.example.data.model.BusShift
import com.example.data.model.BusStop
import com.example.data.util.BusRouteTimeNormalizer

/**
 * Authoritative C Shift Bus Routes extracted page-by-page from the official PDF Roster.
 */
object BusRouteCShiftSeeder {

    private fun stop(seq: Int, name: String, landmark: String = "", rawTime: String): BusStop {
        val norm = BusRouteTimeNormalizer.normalize(rawTime, "C")
        return BusStop(
            sequence = seq,
            stopName = name,
            landmark = landmark,
            rawTime = norm.rawTime,
            normalizedTime = norm.displayTime,
            isDropOnly = norm.isDropOnly,
            isPickupOnly = norm.isPickupOnly,
            stopRemark = norm.stopRemark,
            specialNote = norm.specialNote
        )
    }

    fun getRoutes(): List<BusRouteRecord> = listOf(
        // Page 3: ROUTE NO. 3
        BusRouteRecord(
            id = "C_R3",
            shift = BusShift.C,
            routeNumber = "ROUTE NO. 3",
            routeName = "GHITORNI TO DNHA & BACK",
            vehicleNumber = "HR55AV5641",
            transportName = "EXPATARIA TRANSPORT",
            transportCategory = "Expatria",
            driverSupervisorName = "Supervisor",
            driverSupervisorNumber = "9560028412",
            destination = "DNHA Via Highway",
            destinationTime = "10:10 PM",
            destinationRawTime = "2210",
            sourceDocument = "Shift Roster",
            sourcePage = 3,
            stops = listOf(
                stop(1, "Ghitorni School", "", "2109"),
                stop(2, "Manoj Property", "", "2111"),
                stop(3, "Ghitorni Red Light", "", "2114"),
                stop(4, "Aaya Nagar", "", "2120"),
                stop(5, "Maruti Vihar", "", "2128"),
                stop(6, "MG Road Metro Station", "", "2129"),
                stop(7, "IFFCO Chownk", "", "2130"),
                stop(8, "Jal Vayu Vihar", "", "2136"),
                stop(9, "Jharsa Chowk.", "", "2138"),
                stop(10, "Reliance Fresh", "", "N/A"),
                stop(11, "Hans Enclave", "", "2145"),
                stop(12, "Rajeev Chownk", "", "2146"),
                stop(13, "Raj Nagar (Foot Over Bridge) (Jaipur side)", "", "2147"),
                stop(14, "Anaj Mandi", "", "2148"),
                stop(15, "Hero Honda chowk", "", "2149"),
                stop(16, "Khansha Chowk", "", "2151"),
                stop(17, "Narsinghpur (NH- 8)", "", "2154"),
                stop(18, "Rampura", "", "2155"),
                stop(19, "Khirkidaula", "", "2156"),
                stop(20, "Ravi Hotel", "", "2201"),
                stop(21, "Denso Apartment ( only Pickup)", "", "22:05"),
                stop(23, "IMT Chowk", "", "2206")
            )
        ),
        // Page 6: ROUTE No. 4
        BusRouteRecord(
            id = "C_R4",
            shift = BusShift.C,
            routeNumber = "ROUTE No. 4",
            routeName = "Sec 12/A to DNHA & Back",
            vehicleCapacity = "47 seater",
            vehicleNumber = "2355",
            transportName = "Seahawk",
            transportCategory = "Sea Hawk",
            driverSupervisorName = "Supervisor",
            driverSupervisorNumber = "9899610285",
            destination = "DNHA",
            destinationTime = "10:10 PM",
            destinationRawTime = "2210",
            sourceDocument = "Shift Roster",
            sourcePage = 6,
            stops = listOf(
                stop(1, "Rajeev Nagar Sec-12", "", "2056"),
                stop(2, "SBI Bank-Sheetla Colony", "", "2058"),
                stop(3, "Sec - 4 & 5 Crossing", "", "2101"),
                stop(4, "Jai Cinema", "", "2106"),
                stop(5, "Aryan Hospital", "", "2110"),
                stop(6, "New Colony More", "", "2113"),
                stop(7, "Gurudwara Chowk (Tikona Chowk)", "", "2117"),
                stop(8, "Madanpuri (Gali No 3)", "", "2120"),
                stop(9, "Madanpuri (Gali No 8)", "", "2120"),
                stop(10, "Madanpuri (Gali No 10)", "", "2123"),
                stop(11, "Life care Hospital", "", "2124"),
                stop(12, "Police Post pataudi Road", "", "2126"),
                stop(13, "Shiv Nagar", "", "2128"),
                stop(14, "Kadipur Enclave", "", "2130"),
                stop(15, "Naharpur", "", "2150")
            )
        ),
        // Page 11: ROUTE No. 6
        BusRouteRecord(
            id = "C_R6",
            shift = BusShift.C,
            routeNumber = "ROUTE No. 6",
            routeName = "RAILWAY STATION TO DNHA & BACK",
            vehicleNumber = "HR55AV3589",
            transportName = "EXPATARIA TRANSPORT",
            transportCategory = "Expatria",
            driverSupervisorName = "Supervisor",
            driverSupervisorNumber = "9560028412",
            destination = "DNHA Via Highway",
            destinationTime = "10:10 PM",
            destinationRawTime = "2210",
            sourceDocument = "Shift Roster",
            sourcePage = 11,
            stops = listOf(
                stop(1, "Railways Station Mandi", "", "2115"),
                stop(2, "Blue Bell Public School", "", "2120"),
                stop(3, "Shani Mandir", "", "2122"),
                stop(4, "CCA School", "", "2124"),
                stop(5, "Dhanvapur Phatak", "", "2125"),
                stop(6, "Greenland Public School", "", "2126"),
                stop(7, "Police Chowki", "", "2127"),
                stop(8, "Sec 7 Extension", "", "2135"),
                stop(9, "Vivekanand Academy", "", "2137"),
                stop(10, "Sec 9 Petrol Pump", "", "2138"),
                stop(11, "Sec 9 ESI Hospital", "", "2139"),
                stop(12, "Basai Chownk ( Under Flyover)", "", "2144"),
                stop(13, "Basai (Canera Bank)", "", "2145")
            )
        ),
        // Page 16: ROUTE No. 8
        BusRouteRecord(
            id = "C_R8",
            shift = BusShift.C,
            routeNumber = "ROUTE No. 8",
            routeName = "RAJ NAGAR TO DNHA & BACK",
            vehicleNumber = "4566",
            transportName = "Sea Hawk",
            transportCategory = "Sea Hawk",
            driverSupervisorName = "Supervisor",
            driverSupervisorNumber = "9899610285",
            destination = "DNHA",
            destinationTime = "10:10 PM",
            destinationRawTime = "2210",
            sourceDocument = "Shift Roster",
            sourcePage = 16,
            stops = listOf(
                stop(1, "PALAM VIHAR", "", "2110"),
                stop(2, "ANSAL PALAM VIHAR (C - II) PALM TREE HOTEL", "", "2112"),
                stop(3, "C2 Palam Vihar", "", "2113"),
                stop(4, "Ashok Vihar Sec 5", "", "2115"),
                stop(5, "Sector 7 GATE", "", "2119"),
                stop(6, "Police Chowki 4/7", "", "2121"),
                stop(7, "Bikaner Sec.7", "", "2123"),
                stop(8, "SEC- 9 MORE", "", "2124"),
                stop(9, "Ashirwad properties", "", "2126"),
                stop(10, "Basai Chowk (Under Flyover)", "", "2139"),
                stop(11, "Imt Chowk Manesar", "", "2145")
            )
        ),
        // Page 21: ROUTE NO, RAJENDRA PARK
        BusRouteRecord(
            id = "C_R_RAJENDRA_PARK",
            shift = BusShift.C,
            routeNumber = "ROUTE NO, RAJENDRA PARK",
            routeName = "PALAM VIHAR TO DNHA & BACK",
            vehicleNumber = "0221",
            transportName = "Rajeev Travels",
            transportCategory = "Rajeev Travels",
            driverSupervisorName = "Supervisor",
            driverSupervisorNumber = "+91 6387539325",
            destination = "DNHA Via Dwarka Expressway",
            destinationTime = "10:10 PM",
            destinationRawTime = "2210",
            notes = "Basai & Expressway Crossing(Red Light) & DLF Sec 90: A Shift Drop only, B Shift Pick up only",
            sourceDocument = "Shift Roster",
            sourcePage = 21,
            stops = listOf(
                stop(1, "Mahadev Property (new palam vihar)", "", "NA"),
                stop(2, "Chirag Hospital", "", "2100"),
                stop(3, "Prakash Banquet hall", "", "2101"),
                stop(4, "Durga Sweets", "", "2102"),
                stop(5, "Mahaluxmi Garden", "", "2103"),
                stop(6, "Shani Mandir, Rajendra Park", "", "2104"),
                stop(7, "Daultabad Flyover", "", "2108"),
                stop(8, "Zara Aavaas", "", "2109"),
                stop(9, "Dhanvapur Road, Surat Nagar (Near Petrol Pump)", "", "2110"),
                stop(10, "Civil Hospital Sector 10", "", "2116"),
                stop(11, "Canara bank Basai", "", "2122"),
                stop(12, "Shree Shyam Chowk", "", "2132"),
                stop(13, "Habitat Sec 99A", "", "2135"),
                stop(14, "Dhankot Police Chowki", "", "2130"),
                stop(15, "Dwarka Expressway (Sector 88) Rly OB", "", "2140"),
                stop(16, "Sec.93", "", "2150")
            )
        ),
        // Page 24: ROUTE NO, ALIYAR
        BusRouteRecord(
            id = "C_R_ALIYAR",
            shift = BusShift.C,
            routeNumber = "ROUTE NO, ALIYAR",
            routeName = "PALAM VIHAR TO DNHA & BACK",
            vehicleNumber = "0221",
            transportName = "Rajeev Travels",
            transportCategory = "Rajeev Travels",
            driverSupervisorName = "Supervisor",
            driverSupervisorNumber = "+91 6387539325",
            destination = "DNHA",
            destinationTime = "10:10 PM",
            destinationRawTime = "2210",
            sourceDocument = "Shift Roster",
            sourcePage = 24,
            stops = listOf(
                stop(1, "Aliyar More", "", "2140"),
                stop(2, "Baas Gaon", "", "2143"),
                stop(3, "Naharpur", "", "2145"),
                stop(4, "MANESAR BUS STAND", "", "2200")
            )
        ),
        // Page 27: ROUTE No. BHIWADI
        BusRouteRecord(
            id = "C_R_BHIWADI",
            shift = BusShift.C,
            routeNumber = "ROUTE No. BHIWADI",
            routeName = "RAJ NAGAR TO DNHA & BACK",
            vehicleNumber = "4566",
            transportName = "Sea Hawk",
            transportCategory = "Sea Hawk",
            driverSupervisorName = "Supervisor",
            driverSupervisorNumber = "9899610285",
            destination = "DNHA",
            destinationTime = "10:10 PM",
            destinationRawTime = "2210",
            sourceDocument = "Shift Roster",
            sourcePage = 27,
            stops = listOf(
                stop(1, "Krish City", "", "2037"),
                stop(2, "Trehan", "", "2047"),
                stop(3, "Omaxe City", "", "2052"),
                stop(4, "Avalon", "", "2054"),
                stop(5, "The Essentia", "", "2056"),
                stop(6, "Vatika", "", "2058"),
                stop(7, "Cosmos", "", "2059"),
                stop(8, "MVL Corel", "", "2100"),
                stop(9, "BDI", "", "2104"),
                stop(10, "Vardha ashram", "", "2105"),
                stop(11, "Arawali Apartment", "", "2106"),
                stop(12, "Sector-4", "", "2110"),
                stop(13, "Sri Ram Traders", "", "2112"),
                stop(14, "MRF Tyre", "", "2113"),
                stop(15, "Dwarkadhis", "", "2118"),
                stop(16, "Kapdiwas", "", "2128"),
                stop(17, "Bilaspur", "", "2135"),
                stop(18, "Panchgaon", "", "2145"),
                stop(19, "Manesar Bus Stand", "", "2150")
            )
        ),
        // Page 30: ROUTE NO, REWARI
        BusRouteRecord(
            id = "C_R_REWARI",
            shift = BusShift.C,
            routeNumber = "ROUTE NO, REWARI",
            routeName = "PALAM VIHAR TO DNHA & BACK",
            vehicleNumber = "0221",
            transportName = "Rajeev Travels",
            transportCategory = "Rajeev Travels",
            driverSupervisorName = "Supervisor",
            driverSupervisorNumber = "+91 6387539325",
            destination = "DNHA",
            destinationTime = "10:10 PM",
            destinationRawTime = "2210",
            sourceDocument = "Shift Roster",
            sourcePage = 30,
            stops = listOf(
                stop(1, "Pilot Chownk", "", "2025"),
                stop(2, "Shakti Nagar", "", "2027"),
                stop(3, "Maars Hospital (Public Health Office)", "", "2028"),
                stop(4, "Mahasingh Chownk", "", "2029"),
                stop(5, "Ambedkar Chownk", "", "2030"),
                stop(6, "Naiwali Chownk", "", "2034"),
                stop(7, "Maharaja Palace", "", "2036"),
                stop(8, "Railway Station", "", "2037"),
                stop(9, "Govt Hospital", "", "2038"),
                stop(10, "Jain Bountra School", "", "2040"),
                stop(11, "Ram Vatika", "", "2041"),
                stop(12, "Dharuhera Chungi", "", "2043"),
                stop(13, "Ghisa ki Dhani", "", "2045"),
                stop(14, "Uttam Nagar", "", "2050"),
                stop(15, "Police Line", "", "2052"),
                stop(16, "Dharuhera Bus Stand", "", "2105"),
                stop(17, "Housing Board", "", "2107"),
                stop(18, "MANESAR BUS STAND", "", "2148")
            )
        ),
        // Page 33: ROUTE NO, JHAJJAR
        BusRouteRecord(
            id = "C_R_JHAJJAR",
            shift = BusShift.C,
            routeNumber = "ROUTE NO, JHAJJAR",
            routeName = "PALAM VIHAR TO DNHA & BACK",
            vehicleNumber = "0221",
            transportName = "Rajeev Travels",
            transportCategory = "Rajeev Travels",
            driverSupervisorName = "Supervisor",
            driverSupervisorNumber = "+91 6387539325",
            destination = "DNHA",
            destinationTime = "10:10 PM",
            destinationRawTime = "2210",
            sourceDocument = "Shift Roster",
            sourcePage = 33,
            stops = listOf(
                stop(1, "Sector-9", "", "2045"),
                stop(2, "Sitaram Gate", "", "2046"),
                stop(3, "Indane Gas Gowdown", "", "2047"),
                stop(4, "Kaka Hotel", "", "2054"),
                stop(5, "Bhagat Singh Chowk", "", "2056"),
                stop(6, "Shaheed Chhikara Chowk", "", "2057"),
                stop(7, "SUBHASH NAGAR", "", "2058"),
                stop(8, "Mahila Thana", "", "2059"),
                stop(9, "IFB Point", "", "2100"),
                stop(10, "Petrol Pump", "", "2101"),
                stop(11, "Silani Gate", "", "2102"),
                stop(12, "Mini Sectt", "", "2103"),
                stop(13, "Gaushala (Gurgaon Flyover)", "", "2105"),
                stop(14, "Yakubpur", "", "2120"),
                stop(15, "Maruti Kunj", "", "2127"),
                stop(16, "Amaya Greens", "", "2128"),
                stop(17, "Omkar Hospital", "", "2129"),
                stop(18, "Farukhnagar Bus Stand", "", "2130"),
                stop(19, "Farrukhnagar T Point", "", "2131"),
                stop(20, "Anaj Mandi", "", "2132"),
                stop(21, "Ramson Shitiz", "", "2146"),
                stop(22, "TCI Mode", "", "2147")
            )
        )
    )
}
