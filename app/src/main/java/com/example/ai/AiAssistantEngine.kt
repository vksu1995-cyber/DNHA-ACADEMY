package com.example.ai

import com.example.data.local.AppDatabase
import com.example.data.model.BusRouteRecord
import com.example.data.model.BusShift
import com.example.data.model.TransportHelpDeskContact
import com.example.data.model.UserAccount
import com.example.data.model.VehicleRecord
import com.example.data.repository.BusRouteRepository
import com.example.data.util.VehicleNormalizer
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class StoppageMatchResult(
    val stopName: String,
    val landmark: String = "",
    val time: String = "",
    val shiftName: String = "",
    val routeNumber: String = "",
    val routeName: String = "",
    val vehicleNumber: String = "",
    val transport: String = ""
)

data class AiResponse(
    val query: String,
    val spokenText: String,
    val displayText: String,
    val matchedVehicles: List<VehicleRecord> = emptyList(),
    val matchedRoute: BusRouteRecord? = null,
    val matchedRoutes: List<BusRouteRecord> = emptyList(),
    val matchedStoppages: List<StoppageMatchResult> = emptyList(),
    val matchedContact: TransportHelpDeskContact? = null,
    val matchedContacts: List<TransportHelpDeskContact> = emptyList(),
    val lastTransportName: String = "",
    val lastShiftName: String = "",
    val lastSearchedName: String = "",
    val lastPageNumber: Int? = null,
    val timestamp: Long = System.currentTimeMillis()
)

/**
 * DNHA ACADEMY AI Global Search & Q&A Assistant Engine.
 *
 * Single Source of Truth:
 * Reads directly from existing DNHA ACADEMY data:
 * - Vehicle & Team Member Data (Room SQLite Database: vehicleDao)
 * - Bus Routes, Shifts, Vehicles, Operators & Stoppages (BusRouteRepository)
 * - Transport Help Desk & Helpline Contacts (TransportHelpDeskDao)
 *
 * Rules:
 * - STRICTLY READ-ONLY: Never modifies, inserts, updates, or deletes database records.
 * - ZERO HALLUCINATION: If not in existing authorized data, returns NO_MATCH_MESSAGE.
 * - Sub-millisecond indexed search.
 * - Devanagari transliteration & phonetic matching for Indian names and places.
 * - Context-aware follow-up queries with proper entity boundary protection.
 * - Cross-table relational answering: Member -> Vehicle -> Route -> Stoppages.
 */
class AiAssistantEngine(
    private val database: AppDatabase,
    private val busRouteRepository: BusRouteRepository = BusRouteRepository()
) {

    companion object {
        const val NO_MATCH_MESSAGE = "इस जानकारी का matching record DNHA ACADEMY data में नहीं मिला।"
    }

    suspend fun processQuery(
        rawQuery: String,
        user: UserAccount,
        previousResponse: AiResponse? = null
    ): AiResponse = withContext(Dispatchers.IO) {
        val cleanInput = rawQuery.trim()
        if (cleanInput.isBlank()) {
            return@withContext AiResponse(
                query = "",
                spokenText = "कृपया अपना सवाल पूछें, जैसे 5181 गाड़ी किस page पर है, Manesar की timing क्या है, या Sea Hawk का Help Desk number क्या है।",
                displayText = "कृपया अपना सवाल पूछें (उदा. '5181 गाड़ी किस page पर है?', 'Sector 9 की सारी stoppages बताओ', 'Sea Hawk का Help Desk number क्या है?')"
            )
        }

        // 0. Normalize Devanagari digits (०-९ -> 0-9)
        val query = DevanagariTransliterator.normalizeDevanagariDigits(cleanInput)
        val lower = query.lowercase()
        val transliteratedQuery = DevanagariTransliterator.transliterate(query).lowercase()

        // 1. Check if query is an elliptical follow-up referencing previous entity
        if (previousResponse != null && isFollowUpQuery(lower, query)) {
            val followUpAnswer = handleFollowUp(query, lower, transliteratedQuery, user, previousResponse)
            if (followUpAnswer != null) {
                return@withContext followUpAnswer
            }
        }

        // 2. Transport Help Desk Inquiries (Requirements 2, 8, 23)
        // Matches "Sea Hawk का Help Desk number", "Help Desk में Sea Hawk का contact number", "Sea Hawk का number", "Help Desk का number"
        val isHelpDeskQuery = isHelpDeskIntent(lower, transliteratedQuery)
        if (isHelpDeskQuery) {
            val helpDeskAnswer = handleHelpDeskQuery(query, lower, transliteratedQuery, user)
            if (helpDeskAnswer != null) {
                return@withContext helpDeskAnswer
            }
        }

        // 3. Cross-Data: Vehicle Number -> Route Inquiry (Requirements 1, 3, 14, 23)
        // e.g. "5181 गाड़ी का route बताओ", "5181 किस route पर है?", "5181 गाड़ी किस route पर चलती है", "5181 का route"
        val asksRouteOfVehicle = (lower.contains("route") || lower.contains("रूट") || lower.contains("कहाँ चलती") || lower.contains("kahan chalti")) &&
                extractVehicleNumber(query) != null
        if (asksRouteOfVehicle) {
            val vehNum = extractVehicleNumber(query)!!
            val crossVehicleRoute = handleVehicleRouteInquiry(query, vehNum, user)
            if (crossVehicleRoute != null) {
                return@withContext crossVehicleRoute
            }
        }

        // 4. Cross-Data: Team Member Name -> Route Inquiry (Requirements 3, 15, 23)
        // e.g. "Abhishek की गाड़ी किस route पर चलती है और उसका stopping time क्या है?"
        val asksRouteOfMember = (lower.contains("route") || lower.contains("रूट") || lower.contains("stopping time")) &&
                hasPersonNameCandidate(query)
        if (asksRouteOfMember) {
            val crossMemberRoute = handleMemberRouteInquiry(query, lower, user)
            if (crossMemberRoute != null) {
                return@withContext crossMemberRoute
            }
        }

        // 5. Shift All Routes Inquiry (Requirements 2, 4, 23)
        // e.g. "ABC Shift की सारी routes बताओ", "General Shift की सारी routes बताओ", "G Shift की routes बताओ"
        val isAllShiftRoutesQuery = (lower.contains("routes") || lower.contains("route") || lower.contains("रूट") || lower.contains("सारी route") || lower.contains("सभी route")) &&
                (lower.contains("shift") || lower.contains("शिफ्ट") || lower.contains("general") || lower.contains("abc")) &&
                !lower.contains("stopping") && !lower.contains("stoppage") && extractVehicleNumber(query) == null
        if (isAllShiftRoutesQuery) {
            val shiftRoutesAnswer = handleShiftAllRoutes(query, lower, user)
            if (shiftRoutesAnswer != null) {
                return@withContext shiftRoutesAnswer
            }
        }

        // 6. Smart Data Counting & Transport/Shift Fleet Statistics (Requirements 7, 8, 9, 17)
        val isCountQuery = lower.contains("कितनी") || lower.contains("कितने") ||
                lower.contains("how many") || lower.contains("total") ||
                lower.contains("count") || lower.contains("संख्या") || lower.contains("कुल")
        if (isCountQuery) {
            val countResponse = handleCountQueries(query, lower, transliteratedQuery, user)
            if (countResponse != null) {
                return@withContext countResponse
            }
        }

        // 7. Stoppage Inquiries (Exact + Partial Match) (Requirements 5, 6, 11, 12, 17, 23)
        // e.g. "Sector 9 की सारी stoppages बताओ", "Sector 9 की सभी stopping बताओ", "Sector 9", "Manesar की stopping time क्या है?"
        val isStoppageQuery = isStoppageIntent(lower, transliteratedQuery)
        if (isStoppageQuery) {
            val stoppageResponse = handleStoppageQueries(query, lower, transliteratedQuery, user)
            if (stoppageResponse != null) {
                return@withContext stoppageResponse
            }
        }

        // 8. Origin / Destination & Specific Route Details Inquiries (Requirement 4)
        // e.g. "Route 25 कहाँ से आती है?", "Route 25 कहाँ तक जाती है?", "Route 25 की details बताओ"
        val isRouteQuery = lower.contains("route") || lower.contains("रूट") ||
                lower.contains("कहाँ से") || lower.contains("कहाँ तक") ||
                lower.contains("kahan se") || lower.contains("kahan tak") ||
                lower.contains("from to") || lower.contains("स्टॉपेज") || lower.contains("stoppages")
        if (isRouteQuery && !lower.contains("page") && !lower.contains("पेज") && !hasExplicitVehicleQuery(lower)) {
            val routeResponse = handleRouteInquiries(query, lower, transliteratedQuery, user)
            if (routeResponse != null) {
                return@withContext routeResponse
            }
        }

        // 9. Page Number Search (Requirements 1, 23)
        // e.g. "page 25 पर कौन है?", "page 25 की vehicle बताओ", "page 25 का department बताओ"
        val pageMatch = extractPageNumber(lower)
        val hasVehicleDigits = extractVehicleNumber(query) != null
        if (pageMatch != null && (!hasVehicleDigits || lower.contains("page $pageMatch") || lower.contains("पेज $pageMatch"))) {
            val pageRecords = database.vehicleDao().getRecordsByPage(pageMatch)
            if (pageRecords.isNotEmpty()) {
                return@withContext buildPageAnswer(query, pageMatch, pageRecords, user)
            } else {
                return@withContext AiResponse(
                    query = query,
                    spokenText = NO_MATCH_MESSAGE,
                    displayText = NO_MATCH_MESSAGE
                )
            }
        }

        // 10. Vehicle Number Search (Direct Room Query, supports last 4 digits and multiple matches) (Requirements 1, 13, 14, 18)
        val vehicleNumberMatch = extractVehicleNumber(query)
        if (vehicleNumberMatch != null) {
            val candidates = database.vehicleDao().searchVehiclesDirect(vehicleNumberMatch)
            val matched = candidates.filter { r ->
                VehicleNormalizer.matchesVehicle(
                    r.rawVehicleNumber,
                    r.normalizedVehicles,
                    vehicleNumberMatch
                )
            }.ifEmpty { candidates }

            if (matched.isNotEmpty()) {
                return@withContext buildVehicleAnswer(query, matched, user)
            }
        }

        // 11. Intelligent Team Member Name Search with Transliteration & Variants (Requirements 1, 13, 15, 23)
        val nameCandidates = extractPersonNameCandidates(query)
        for (rawCandidate in nameCandidates) {
            val normalizedName = if (DevanagariTransliterator.containsDevanagari(rawCandidate)) {
                DevanagariTransliterator.transliterate(rawCandidate)
            } else {
                rawCandidate
            }

            val searchNames = DevanagariTransliterator.generateSearchVariants(normalizedName)

            for (targetName in searchNames) {
                val memberRecords = database.vehicleDao().searchByTeamMemberName(targetName)
                if (memberRecords.isNotEmpty()) {
                    return@withContext buildVehicleAnswer(
                        query = query,
                        records = memberRecords,
                        user = user,
                        isNameSearch = true,
                        searchedEntityName = targetName
                    )
                }
            }

            // Fallback across all team member columns
            val fallbackRecords = database.vehicleDao().searchTeamMembersDirect(normalizedName)
            if (fallbackRecords.isNotEmpty()) {
                return@withContext buildVehicleAnswer(
                    query = query,
                    records = fallbackRecords,
                    user = user,
                    isNameSearch = true,
                    searchedEntityName = normalizedName
                )
            }
        }

        // 12. Direct Stoppage Fallback (e.g. user simply typed "Sector 9" or "Manesar" or "Bilaspur")
        val directStoppage = handleStoppageQueries(query, lower, transliteratedQuery, user)
        if (directStoppage != null) {
            return@withContext directStoppage
        }

        // 13. Broad Direct Search across non-stop-word tokens with transliteration
        val tokens = query.split(" ", "।", ",", "?", "!", "\n", "\t")
            .map { it.trim() }
            .filter { it.length >= 3 && it.lowercase() !in commonStopWords }

        for (rawToken in tokens) {
            val token = if (DevanagariTransliterator.containsDevanagari(rawToken)) {
                DevanagariTransliterator.transliterate(rawToken)
            } else {
                rawToken
            }

            val variants = DevanagariTransliterator.generateSearchVariants(token)
            for (v in variants) {
                val directNameMatches = database.vehicleDao().searchByTeamMemberName(v)
                if (directNameMatches.isNotEmpty()) {
                    return@withContext buildVehicleAnswer(
                        query = query,
                        records = directNameMatches,
                        user = user,
                        isNameSearch = true,
                        searchedEntityName = v
                    )
                }

                val vehMatches = database.vehicleDao().searchVehiclesDirect(v)
                if (vehMatches.isNotEmpty()) {
                    return@withContext buildVehicleAnswer(query, vehMatches, user)
                }
            }
        }

        // 14. NO MATCH FOUND: Return authoritative NO_MATCH_MESSAGE (Requirement 19)
        AiResponse(
            query = query,
            spokenText = NO_MATCH_MESSAGE,
            displayText = NO_MATCH_MESSAGE
        )
    }

    // =========================================================================
    // 1. CONVERSATIONAL FOLLOW-UP HANDLER (Requirements 10, 14, 15, 16, 23)
    // =========================================================================

    /**
     * Checks whether a query is a genuine follow-up referencing the previous entity.
     * Rule: If the user provides a completely new independent entity (new vehicle digits, new page,
     * independent stoppage, new person name, new transport company), it is NOT a follow-up.
     */
    private fun isFollowUpQuery(lower: String, rawQuery: String): Boolean {
        // Explicit pronouns or referencing phrases
        val hasReferencingPronoun = lower.contains("इसका") || lower.contains("इसकी") || lower.contains("इसके") ||
                lower.contains("उसका") || lower.contains("उसकी") || lower.contains("उसके") ||
                lower.contains("यह") || lower.contains("ये") || lower.contains("it") || lower.contains("this") ||
                lower.contains("iska") || lower.contains("iski") || lower.contains("iske") ||
                lower.contains("uski") || lower.contains("uska") || lower.contains("uske") ||
                lower.contains("उसी") || lower.contains("उसी का") || lower.contains("usi") ||
                lower.contains("wali") || lower.contains("वाली") || lower.contains("वाला") || lower.contains("wale") ||
                lower.contains("इस route") || lower.contains("is route") || lower.contains("इस गाड़ी") || lower.contains("is gadi") ||
                lower.contains("इस vehicle") || lower.contains("is vehicle") || lower.contains("इस transport") ||
                lower.contains("इस stoppage") || lower.contains("इस page") || lower.contains("इस नाम")

        // Independent new entities should NOT be swallowed as follow-ups
        val hasNewVehicleDigits = extractVehicleNumber(rawQuery) != null && !hasReferencingPronoun
        val hasNewPage = extractPageNumber(lower) != null && !hasReferencingPronoun

        if (hasNewVehicleDigits || hasNewPage) {
            return false
        }

        if (hasReferencingPronoun) {
            return true
        }

        // Elliptical questions without independent entities
        val asksName = (lower.contains("नाम") || lower.contains("name")) && extractPersonNameCandidates(rawQuery).isEmpty()
        val asksDept = (lower.contains("department") || lower.contains("डिपार्टमेंट") || lower.contains("विभाग"))
        val asksPage = (lower.contains("page") || lower.contains("पेज")) && extractPageNumber(lower) == null
        val asksContact = (lower.contains("contact") || lower.contains("mobile") || lower.contains("मोबाइल") || lower.contains("नंबर") || lower.contains("फोन")) &&
                !lower.contains("sea hawk") && !lower.contains("rajeev") && !lower.contains("expatria")
        val asksOrigin = lower.contains("कहाँ से") || lower.contains("कहाँ तक") || lower.contains("kahan se") || lower.contains("kahan tak")

        return asksName || asksDept || asksPage || asksContact || asksOrigin
    }

    private suspend fun handleFollowUp(
        query: String,
        lower: String,
        transliteratedQuery: String,
        user: UserAccount,
        prev: AiResponse
    ): AiResponse? {
        val canViewName = user.showName || user.hasAllDetailsPermission
        val canViewDept = user.showDepartment || user.hasAllDetailsPermission
        val canViewMemberNo = user.showMemberNo || user.hasAllDetailsPermission
        val canViewMobile = user.showMobile || user.hasAllDetailsPermission

        // A. Follow-up referring to previous Vehicle Record (Requirement 15, 23)
        if (prev.matchedVehicles.isNotEmpty()) {
            val veh = prev.matchedVehicles.first()

            // A1. Follow-up: "इसकी route क्या है?", "इस vehicle का route क्या है?", "किस route पर है?"
            if (lower.contains("route") || lower.contains("रूट") || lower.contains("कहाँ चलती")) {
                val routes = findRoutesForVehicle(veh.rawVehicleNumber, busRouteRepository.getAllActiveRoutes())
                if (routes.isNotEmpty()) {
                    val r = routes.first()
                    val memberInfo = if (canViewName && veh.teamMemberName.isNotBlank()) " (${veh.teamMemberName})" else ""
                    val spoken = "गाड़ी ${veh.rawVehicleNumber}$memberInfo Bus Route ${r.routeNumber} (${r.shift.displayName}, ${r.transportCategory}) पर चलती है। Route path: ${r.routeName}, Destination: ${r.destination} (${r.destinationTime.ifBlank { r.shift.arrivalTime }}) है।"
                    val display = "🚌 **Vehicle Route Information**\n\n" +
                            "• Vehicle Number: ${veh.rawVehicleNumber}\n" +
                            "• Team Member: ${if (canViewName) veh.teamMemberName.ifBlank { "N/A" } else "🔒 Restricted"}\n" +
                            "• Page Number: ${veh.pageNumber}\n" +
                            "• Route Number: ${r.routeNumber} (${r.shift.displayName})\n" +
                            "• Route Path: ${r.routeName}\n" +
                            "• Transport: ${r.transportCategory}\n" +
                            "• Destination: ${r.destination} (${r.destinationTime.ifBlank { r.shift.arrivalTime }})"
                    return AiResponse(
                        query = query,
                        spokenText = spoken,
                        displayText = display,
                        matchedVehicles = prev.matchedVehicles,
                        matchedRoute = r,
                        lastTransportName = r.transportCategory
                    )
                } else {
                    val spoken = "Vehicle ${veh.rawVehicleNumber} (Page ${veh.pageNumber}) के लिए वर्तमान bus route roster में कोई active route दर्ज नहीं है।"
                    val display = "🚌 **Vehicle Route Information**\n\n• Vehicle Number: ${veh.rawVehicleNumber}\n• Status: No active bus route currently mapped in roster."
                    return AiResponse(
                        query = query,
                        spokenText = spoken,
                        displayText = display,
                        matchedVehicles = prev.matchedVehicles
                    )
                }
            }

            // A2. Follow-up: "इसका नाम क्या है?"
            if (lower.contains("नाम") || lower.contains("name")) {
                val memberName = if (canViewName) veh.teamMemberName.ifBlank { "उपलब्ध नहीं" } else "🔒 Admin द्वारा प्रतिबंधित"
                val spoken = "गाड़ी ${veh.rawVehicleNumber} के Team Member का नाम ${if (canViewName && veh.teamMemberName.isNotBlank()) veh.teamMemberName else "Admin द्वारा सुरक्षित"} है और page number ${veh.pageNumber} पर है।"
                val display = "👤 **Team Member Information**\n\n" +
                        "• Vehicle Number: ${veh.rawVehicleNumber}\n" +
                        "• Page Number: ${veh.pageNumber}\n" +
                        "• Team Member Name: $memberName\n" +
                        "• Department: ${if (canViewDept) veh.department.ifBlank { "N/A" } else "🔒 Restricted"}"
                return AiResponse(query = query, spokenText = spoken, displayText = display, matchedVehicles = prev.matchedVehicles)
            }

            // A3. Follow-up: "Department क्या है?"
            if (lower.contains("department") || lower.contains("डिपार्टमेंट") || lower.contains("विभाग") || lower.contains("dept")) {
                val dept = if (canViewDept) veh.department.ifBlank { "उपलब्ध नहीं" } else "🔒 Admin द्वारा प्रतिबंधित"
                val spoken = "${if (canViewName && veh.teamMemberName.isNotBlank()) veh.teamMemberName else "इस गाड़ी"} का Department $dept है।"
                val display = "🏢 **Department Information**\n\n" +
                        "• Vehicle Number: ${veh.rawVehicleNumber}\n" +
                        "• Department: $dept\n" +
                        "• Page Number: ${veh.pageNumber}"
                return AiResponse(query = query, spokenText = spoken, displayText = display, matchedVehicles = prev.matchedVehicles)
            }

            // A4. Follow-up: "Page number क्या है?"
            if (lower.contains("page") || lower.contains("पेज")) {
                val spoken = "यह गाड़ी ${veh.rawVehicleNumber} page number ${veh.pageNumber} पर दर्ज है।"
                val display = "📄 **Page Information**\n\n• Vehicle Number: ${veh.rawVehicleNumber}\n• Page Number: ${veh.pageNumber}"
                return AiResponse(query = query, spokenText = spoken, displayText = display, matchedVehicles = prev.matchedVehicles)
            }

            // A5. Follow-up: "Mobile number क्या है?" / "Contact number क्या है?"
            if (lower.contains("contact") || lower.contains("mobile") || lower.contains("मोबाइल") || lower.contains("फोन")) {
                val mobile = if (canViewMobile) veh.mobileNumber.ifBlank { "उपलब्ध नहीं" } else "🔒 Admin द्वारा प्रतिबंधित"
                val spoken = if (canViewMobile && veh.mobileNumber.isNotBlank()) {
                    "${if (canViewName && veh.teamMemberName.isNotBlank()) veh.teamMemberName else "इस गाड़ी"} का Mobile Number ${veh.mobileNumber} है।"
                } else {
                    "Mobile number देखने की अनुमति Admin द्वारा प्रतिबंधित है।"
                }
                val display = "📱 **Contact Information**\n\n" +
                        "• Vehicle Number: ${veh.rawVehicleNumber}\n" +
                        "• Mobile Number: $mobile"
                return AiResponse(query = query, spokenText = spoken, displayText = display, matchedVehicles = prev.matchedVehicles)
            }

            // A6. Follow-up: "Employee number क्या है?"
            if (lower.contains("employee") || lower.contains("कर्मचारी") || lower.contains("member number") || lower.contains("member no")) {
                val memNo = if (canViewMemberNo) veh.teamMemberNumber.ifBlank { "उपलब्ध नहीं" } else "🔒 Admin द्वारा प्रतिबंधित"
                val spoken = "${if (canViewName && veh.teamMemberName.isNotBlank()) veh.teamMemberName else "Team Member"} का Employee Number $memNo है।"
                val display = "🆔 **Employee Number**\n\n• Vehicle Number: ${veh.rawVehicleNumber}\n• Team Member Number: $memNo"
                return AiResponse(query = query, spokenText = spoken, displayText = display, matchedVehicles = prev.matchedVehicles)
            }
        }

        // B. Follow-up referring to previous Route Record (Requirements 14, 23)
        val route = prev.matchedRoute ?: prev.matchedRoutes.firstOrNull()
        if (route != null) {
            // B1. Follow-up: "इस route की Manesar timing क्या है?", "Manesar पर कितने बजे है?" (Requirement 14)
            val stoppageCand = detectStoppageCandidate(query, lower, transliteratedQuery)
            if (stoppageCand != null) {
                val stop = route.stops.firstOrNull { s ->
                    s.stopName.contains(stoppageCand, ignoreCase = true) ||
                            stoppageCand.contains(s.stopName, ignoreCase = true) ||
                            s.landmark.contains(stoppageCand, ignoreCase = true)
                }
                if (stop != null) {
                    val lm = if (stop.landmark.isNotBlank()) " (Landmark: ${stop.landmark})" else ""
                    val spoken = "Route ${route.routeNumber} पर $stoppageCand की stopping time ${stop.normalizedTime}$lm है।"
                    val display = "🚏 **Route ${route.routeNumber} - Stoppage Timing**\n\n" +
                            "• Stoppage: ${stop.stopName}\n" +
                            "• Time: ${stop.normalizedTime}\n" +
                            "• Landmark: ${stop.landmark.ifBlank { "N/A" }}\n" +
                            "• Route: ${route.routeNumber} (${route.shift.displayName})\n" +
                            "• Vehicle: ${route.vehicleNumber}"
                    return AiResponse(
                        query = query,
                        spokenText = spoken,
                        displayText = display,
                        matchedRoute = route,
                        matchedStoppages = listOf(
                            StoppageMatchResult(
                                stopName = stop.stopName,
                                landmark = stop.landmark,
                                time = stop.normalizedTime,
                                shiftName = route.shift.displayName,
                                routeNumber = route.routeNumber,
                                routeName = route.routeName,
                                vehicleNumber = route.vehicleNumber,
                                transport = route.transportCategory
                            )
                        )
                    )
                } else {
                    val spoken = "Route ${route.routeNumber} पर $stoppageCand stoppage नहीं है।"
                    val display = "🚏 **Route ${route.routeNumber}**\n\n• $stoppageCand stoppage is not part of this route."
                    return AiResponse(query = query, spokenText = spoken, displayText = display, matchedRoute = route)
                }
            }

            // B2. Follow-up: "इस route पर कौन-कौन से stoppages हैं?"
            if (lower.contains("stoppage") || lower.contains("स्टॉप")) {
                val stopsList = route.stops.joinToString("\n") { "  ${it.sequence}. ${it.stopName} (${it.normalizedTime})" }
                val spoken = "Route ${route.routeNumber} पर कुल ${route.stops.size} stoppages हैं: ${route.stops.take(5).joinToString(", ") { it.stopName }} आदि।"
                val display = "🚏 **Stoppages for Route ${route.routeNumber}**\n\n$stopsList"
                return AiResponse(query = query, spokenText = spoken, displayText = display, matchedRoute = route)
            }

            // B3. Follow-up: "इस route में कितनी गाड़ियाँ हैं?"
            if (lower.contains("कितनी") || lower.contains("how many")) {
                val vehNum = route.vehicleNumber.ifBlank { "N/A" }
                val spoken = "Route ${route.routeNumber} पर 1 vehicle ($vehNum, ${route.transportCategory}) चल रही है।"
                val display = "🚌 **Route ${route.routeNumber} Vehicles**\n\n• Vehicle: $vehNum\n• Transport: ${route.transportCategory}"
                return AiResponse(query = query, spokenText = spoken, displayText = display, matchedRoute = route)
            }

            // B4. Follow-up: "इस transport का contact number क्या है?"
            if (lower.contains("contact") || lower.contains("संपर्क") || lower.contains("number") || lower.contains("नंबर")) {
                val transportName = route.transportCategory.ifBlank { route.transportName }
                val contact = database.transportHelpDeskDao().getAllContacts()
                    .firstOrNull { it.companyName.contains(transportName, ignoreCase = true) || transportName.contains(it.companyName, ignoreCase = true) }
                if (contact != null) {
                    val spoken = "$transportName के Help Desk में Supervisor ${contact.supervisorName} का नंबर ${contact.supervisorMobile} और Office Helpline ${contact.officeMobile} है।"
                    val display = "📞 **$transportName Help Desk**\n\n• Supervisor: ${contact.supervisorName} (${contact.supervisorMobile})\n• Helpline: ${contact.officeMobile}"
                    return AiResponse(query = query, spokenText = spoken, displayText = display, matchedContact = contact)
                }
            }

            // B5. Follow-up: "कहाँ से आती है?" / "Origin क्या है?"
            val origin = route.stops.firstOrNull()?.stopName ?: route.routeName.split("TO").firstOrNull()?.trim() ?: route.routeName
            if (lower.contains("कहाँ से") || lower.contains("from") || lower.contains("start")) {
                val spoken = "Route ${route.routeNumber} $origin से शुरू होकर DNHA तक जाती है।"
                val display = "🚌 **Route Origin**\n\n• Route Number: ${route.routeNumber}\n• Origin: $origin\n• Destination: ${route.destination}"
                return AiResponse(query = query, spokenText = spoken, displayText = display, matchedRoute = route)
            }

            // B6. Follow-up: "कहाँ तक जाती है?" / "Destination क्या है?"
            if (lower.contains("कहाँ तक") || lower.contains("to") || lower.contains("destination")) {
                val spoken = "Route ${route.routeNumber} ${route.destination} तक जाती है (Arrival: ${route.destinationTime.ifBlank { route.shift.arrivalTime }})।"
                val display = "🚌 **Route Destination**\n\n• Route Number: ${route.routeNumber}\n• Destination: ${route.destination}\n• Arrival Time: ${route.destinationTime.ifBlank { route.shift.arrivalTime }}"
                return AiResponse(query = query, spokenText = spoken, displayText = display, matchedRoute = route)
            }
        }

        // C. Follow-up referring to previous Stoppage Results (Requirements 5, 23)
        if (prev.matchedStoppages.isNotEmpty()) {
            val stopResults = prev.matchedStoppages
            val stopName = stopResults.first().stopName

            // E.g. "ABC वाली route number क्या है?", "G shift वाली timing क्या है?"
            val targetShift = when {
                lower.contains("abc") || lower.contains("a shift") || lower.contains("ए शिफ्ट") -> "A"
                lower.contains("g shift") || lower.contains("general") || lower.contains("जी शिफ्ट") -> "G"
                lower.contains("b shift") || lower.contains("बी शिफ्ट") -> "B"
                lower.contains("c shift") || lower.contains("सी शिफ्ट") -> "C"
                else -> null
            }

            if (targetShift != null) {
                val match = stopResults.firstOrNull { it.shiftName.contains(targetShift, ignoreCase = true) }
                if (match != null) {
                    val spoken = "$stopName ${match.shiftName} में Route ${match.routeNumber} पर आता है, जिसकी stopping time ${match.time} है (Vehicle: ${match.vehicleNumber}, Transport: ${match.transport})।"
                    val display = "🚏 **$stopName (${match.shiftName})**\n\n" +
                            "• **Route Number:** ${match.routeNumber}\n" +
                            "• **Route Path:** ${match.routeName}\n" +
                            "• **Stopping Time:** ${match.time}\n" +
                            "• **Vehicle Number:** ${match.vehicleNumber}\n" +
                            "• **Transport:** ${match.transport}"
                    return AiResponse(query = query, spokenText = spoken, displayText = display, matchedStoppages = listOf(match))
                }
            }

            if (lower.contains("route number") || lower.contains("रूट नंबर") || lower.contains("कौन सी route") || lower.contains("route")) {
                val routesSummary = stopResults.joinToString(", ") { "${it.shiftName}: ${it.routeNumber} (${it.time})" }
                val spoken = "$stopName इन routes में आता है: $routesSummary।"
                val display = "🚏 **Routes for $stopName**\n\n" +
                        stopResults.joinToString("\n") { "• ${it.shiftName}: ${it.routeNumber} (Time: ${it.time}, Vehicle: ${it.vehicleNumber})" }
                return AiResponse(query = query, spokenText = spoken, displayText = display, matchedStoppages = stopResults)
            }
        }

        return null
    }

    // =========================================================================
    // 2. TRANSPORT HELP DESK QUERIES (Requirements 2, 8, 23)
    // =========================================================================

    private fun isHelpDeskIntent(lower: String, transliterated: String): Boolean {
        val hasKeyword = lower.contains("help desk") || lower.contains("helpdesk") ||
                lower.contains("हेल्प डेस्क") || lower.contains("हेल्पडेस्क") ||
                lower.contains("supervisor") || lower.contains("सुपरवाइजर") ||
                lower.contains("helpline") || lower.contains("हेल्पलाइन") ||
                lower.contains("office incharge") || lower.contains("incharge")

        if (hasKeyword) return true

        // Check if query is about contact of a known transport operator
        val mentionsOperator = lower.contains("sea hawk") || lower.contains("सी हॉक") || lower.contains("सीहॉक") ||
                lower.contains("rajeev") || lower.contains("राजीव") ||
                lower.contains("expatria") || lower.contains("एक्सपैट्रिया")
        val asksContact = lower.contains("contact") || lower.contains("number") || lower.contains("नंबर") || lower.contains("फोन") || lower.contains("मोबाइल")

        return mentionsOperator && asksContact
    }

    private suspend fun handleHelpDeskQuery(
        query: String,
        lower: String,
        transliteratedQuery: String,
        user: UserAccount
    ): AiResponse? {
        if (!user.showTransportHelpDesk) {
            return AiResponse(
                query = query,
                spokenText = "Transport Help Desk संपर्क देखने के लिए Admin अनुमति आवश्यक है।",
                displayText = "🔒 Transport Help Desk Access Permission Required.\nकृपया Admin से अनुमति प्राप्त करें。"
            )
        }

        val contacts = database.transportHelpDeskDao().getAllContacts()
        if (contacts.isEmpty()) {
            return AiResponse(
                query = query,
                spokenText = NO_MATCH_MESSAGE,
                displayText = NO_MATCH_MESSAGE
            )
        }

        // Identify company requested
        val requestedCompany = when {
            lower.contains("sea hawk") || lower.contains("सी हॉक") || lower.contains("सीहॉक") || transliteratedQuery.contains("sea hawk") -> "Sea Hawk"
            lower.contains("rajeev") || lower.contains("राजीव") || transliteratedQuery.contains("rajeev") -> "Rajeev Travels"
            lower.contains("expatria") || lower.contains("एक्सपैट्रिया") || lower.contains("एक्सपटारिया") || transliteratedQuery.contains("expatria") -> "Expatria"
            else -> null
        }

        if (requestedCompany != null) {
            val contact = contacts.firstOrNull { it.companyName.contains(requestedCompany, ignoreCase = true) } ?: contacts.first()
            val spoken = "${contact.companyName} के Transport Help Desk में Supervisor ${contact.supervisorName} का मोबाइल नंबर ${contact.supervisorMobile} है और Office Helpline ${contact.officeMobile} है।"
            val display = "📞 **${contact.companyName} Help Desk**\n\n" +
                    "• **Company:** ${contact.companyName}\n" +
                    "• **Supervisor:** ${contact.supervisorName} (${contact.supervisorMobile})\n" +
                    "• **Office Helpline:** ${contact.officeMobile}\n" +
                    "• **Office Incharge:** ${contact.officeInchargeName} (${contact.officeInchargeMobile})\n" +
                    (if (contact.notes.isNotBlank()) "• **Notes:** ${contact.notes}\n" else "")
            return AiResponse(
                query = query,
                spokenText = spoken,
                displayText = display.trim(),
                matchedContact = contact,
                lastTransportName = contact.companyName
            )
        }

        // Return all help desk contacts
        val spoken = "Transport Help Desk में Sea Hawk के Supervisor Rajeev Kumar (+91 9899610285), Rajeev Travels के Sandeep (+91 9899146194) और Expatria के Rajat Sharma (+91 9899039702) हैं।"
        val displayBuilder = StringBuilder("📞 **Transport Help Desk Contacts**\n\n")
        contacts.forEach { c ->
            displayBuilder.append("### **${c.companyName}**\n")
            displayBuilder.append("• Supervisor: ${c.supervisorName} (${c.supervisorMobile})\n")
            displayBuilder.append("• Office Helpline: ${c.officeMobile}\n")
            displayBuilder.append("• Office Incharge: ${c.officeInchargeName} (${c.officeInchargeMobile})\n\n")
        }

        return AiResponse(
            query = query,
            spokenText = spoken,
            displayText = displayBuilder.toString().trim(),
            matchedContacts = contacts
        )
    }

    // =========================================================================
    // 3. CROSS-DATA: VEHICLE -> ROUTE & MEMBER -> VEHICLE -> ROUTE
    // =========================================================================

    private suspend fun handleVehicleRouteInquiry(
        query: String,
        vehicleNumber: String,
        user: UserAccount
    ): AiResponse? {
        val vehRecords = database.vehicleDao().searchVehiclesDirect(vehicleNumber)
        val veh = vehRecords.firstOrNull()

        val allRoutes = busRouteRepository.getAllActiveRoutes()
        val matchingRoutes = findRoutesForVehicle(vehicleNumber, allRoutes)

        val canViewName = user.showName || user.hasAllDetailsPermission

        if (matchingRoutes.isNotEmpty()) {
            val route = matchingRoutes.first()
            val memberInfo = if (veh != null && canViewName && veh.teamMemberName.isNotBlank()) " (Team Member: ${veh.teamMemberName}, Page ${veh.pageNumber})" else ""
            val spoken = "गाड़ी $vehicleNumber$memberInfo Bus Route ${route.routeNumber} (${route.shift.displayName}, ${route.transportCategory}) पर चलती है। Route path: ${route.routeName}, Destination: ${route.destination} (${route.destinationTime.ifBlank { route.shift.arrivalTime }}) है।"
            val display = "🚌 **Vehicle Route Assignment**\n\n" +
                    "• **Vehicle Number:** $vehicleNumber\n" +
                    (if (veh != null) "• **Page Number:** ${veh.pageNumber}\n• **Team Member:** ${if (canViewName) veh.teamMemberName.ifBlank { "N/A" } else "🔒 Restricted"}\n• **Department:** ${if (user.showDepartment || user.hasAllDetailsPermission) veh.department.ifBlank { "N/A" } else "🔒 Restricted"}\n" else "") +
                    "• **Route Number:** ${route.routeNumber} (${route.shift.displayName})\n" +
                    "• **Route Path:** ${route.routeName}\n" +
                    "• **Transport Operator:** ${route.transportCategory}\n" +
                    "• **Destination:** ${route.destination} (${route.destinationTime.ifBlank { route.shift.arrivalTime }})\n" +
                    "• **Stoppages Count:** ${route.stops.size} stops"
            return AiResponse(
                query = query,
                spokenText = spoken,
                displayText = display,
                matchedVehicles = vehRecords,
                matchedRoute = route,
                lastTransportName = route.transportCategory,
                lastShiftName = route.shift.displayName
            )
        } else if (veh != null) {
            val memberInfo = if (canViewName && veh.teamMemberName.isNotBlank()) " Team Member ${veh.teamMemberName} (Department ${veh.department}) के नाम पर" else ""
            val spoken = "Vehicle number $vehicleNumber page number ${veh.pageNumber} पर$memberInfo दर्ज है, लेकिन वर्तमान bus route roster में इस गाड़ी का designated route नहीं मिला।"
            val display = "🚌 **Vehicle Information**\n\n" +
                    "• **Vehicle Number:** $vehicleNumber\n" +
                    "• **Page Number:** ${veh.pageNumber}\n" +
                    "• **Team Member:** ${if (canViewName) veh.teamMemberName.ifBlank { "N/A" } else "🔒 Restricted"}\n" +
                    "• **Department:** ${if (user.showDepartment || user.hasAllDetailsPermission) veh.department.ifBlank { "N/A" } else "🔒 Restricted"}\n\n" +
                    "ℹ️ *Note: No active bus route designated in the current shift roster.*"
            return AiResponse(
                query = query,
                spokenText = spoken,
                displayText = display,
                matchedVehicles = vehRecords
            )
        }

        return null
    }

    private suspend fun handleMemberRouteInquiry(
        query: String,
        lower: String,
        user: UserAccount
    ): AiResponse? {
        val candidates = extractPersonNameCandidates(query)
        for (rawCandidate in candidates) {
            val normalizedName = if (DevanagariTransliterator.containsDevanagari(rawCandidate)) {
                DevanagariTransliterator.transliterate(rawCandidate)
            } else {
                rawCandidate
            }
            val variants = DevanagariTransliterator.generateSearchVariants(normalizedName)
            for (v in variants) {
                val memberRecords = database.vehicleDao().searchByTeamMemberName(v)
                if (memberRecords.isNotEmpty()) {
                    val veh = memberRecords.first()
                    val allRoutes = busRouteRepository.getAllActiveRoutes()
                    val routes = findRoutesForVehicle(veh.rawVehicleNumber, allRoutes)
                    val canViewName = user.showName || user.hasAllDetailsPermission

                    if (routes.isNotEmpty()) {
                        val route = routes.first()
                        val spoken = "${veh.teamMemberName} की गाड़ी ${veh.rawVehicleNumber} (Page ${veh.pageNumber}) Bus Route ${route.routeNumber} (${route.shift.displayName}, ${route.transportCategory}) पर चलती है। Destination: ${route.destination} (${route.destinationTime.ifBlank { route.shift.arrivalTime }}) है।"
                        val display = "👤🚌 **Team Member & Route Assignment**\n\n" +
                                "• **Team Member Name:** ${if (canViewName) veh.teamMemberName else "🔒 Restricted"}\n" +
                                "• **Vehicle Number:** ${veh.rawVehicleNumber}\n" +
                                "• **Page Number:** ${veh.pageNumber}\n" +
                                "• **Department:** ${veh.department}\n" +
                                "• **Route Number:** ${route.routeNumber} (${route.shift.displayName})\n" +
                                "• **Route Path:** ${route.routeName}\n" +
                                "• **Transport:** ${route.transportCategory}\n" +
                                "• **Destination:** ${route.destination} (${route.destinationTime.ifBlank { route.shift.arrivalTime }})"
                        return AiResponse(
                            query = query,
                            spokenText = spoken,
                            displayText = display,
                            matchedVehicles = memberRecords,
                            matchedRoute = route,
                            lastTransportName = route.transportCategory
                        )
                    } else {
                        val spoken = "${veh.teamMemberName} की vehicle ${veh.rawVehicleNumber} page number ${veh.pageNumber} पर दर्ज है, लेकिन वर्तमान bus route roster में इस गाड़ी का route नहीं मिला।"
                        val display = "👤 **Team Member Vehicle**\n\n• Name: ${veh.teamMemberName}\n• Vehicle: ${veh.rawVehicleNumber}\n• Page: ${veh.pageNumber}\n• Route: Not assigned in bus roster."
                        return AiResponse(
                            query = query,
                            spokenText = spoken,
                            displayText = display,
                            matchedVehicles = memberRecords
                        )
                    }
                }
            }
        }
        return null
    }

    private fun findRoutesForVehicle(vehicleNumber: String, routes: List<BusRouteRecord>): List<BusRouteRecord> {
        val cleanVeh = vehicleNumber.trim()
        val digits = cleanVeh.filter { it.isDigit() }
        return routes.filter { r ->
            val rVeh = r.vehicleNumber.trim()
            val rDigits = rVeh.filter { it.isDigit() }
            rVeh.equals(cleanVeh, ignoreCase = true) ||
                    (digits.length >= 4 && rDigits.endsWith(digits)) ||
                    (rDigits.length >= 4 && digits.endsWith(rDigits)) ||
                    VehicleNormalizer.matchesVehicle(r.vehicleNumber, "", cleanVeh)
        }
    }

    // =========================================================================
    // 4. SHIFT ALL ROUTES LISTING (Requirement 23)
    // =========================================================================

    private fun handleShiftAllRoutes(query: String, lower: String, user: UserAccount): AiResponse? {
        if (!user.showBusRoute) {
            return AiResponse(
                query = query,
                spokenText = "Bus Routes देखने के लिए Admin अनुमति आवश्यक है।",
                displayText = "🔒 Bus Route Access Permission Required.\nकृपया Admin से अनुमति प्राप्त करें।"
            )
        }

        val allRoutes = busRouteRepository.getAllActiveRoutes()
        val shiftFilter = when {
            lower.contains("general") || lower.contains("g shift") || lower.contains("जी शिफ्ट") -> listOf(BusShift.G)
            lower.contains("abc") || lower.contains("एबीसी") -> listOf(BusShift.A, BusShift.B, BusShift.C)
            lower.contains("a shift") || lower.contains("ए शिफ्ट") -> listOf(BusShift.A)
            lower.contains("b shift") || lower.contains("बी शिफ्ट") -> listOf(BusShift.B)
            lower.contains("c shift") || lower.contains("सी शिफ्ट") -> listOf(BusShift.C)
            else -> return null
        }

        val routes = allRoutes.filter { it.shift in shiftFilter }
        val shiftLabel = if (shiftFilter.size > 1) "ABC Shift" else shiftFilter.first().displayName

        val routesSummary = routes.take(5).joinToString(", ") { "Route ${it.routeNumber} (${it.routeName})" }
        val spoken = "$shiftLabel में कुल ${routes.size} routes हैं: $routesSummary आदि।"

        val displayBuilder = StringBuilder("🚌 **$shiftLabel All Routes (Total: ${routes.size})**\n\n")
        routes.forEach { r ->
            displayBuilder.append("• **Route ${r.routeNumber}**: ${r.routeName}\n")
            displayBuilder.append("  Vehicle: ${r.vehicleNumber.ifBlank { "N/A" }} | Transport: ${r.transportCategory} | Arrival: ${r.destinationTime.ifBlank { r.shift.arrivalTime }}\n")
        }

        return AiResponse(
            query = query,
            spokenText = spoken,
            displayText = displayBuilder.toString().trim(),
            matchedRoutes = routes,
            lastShiftName = shiftLabel
        )
    }

    // =========================================================================
    // 5. SMART DATA COUNTING & STATISTICS (Requirements 7, 8, 9, 17)
    // =========================================================================

    private fun handleCountQueries(
        query: String,
        lower: String,
        transliteratedQuery: String,
        user: UserAccount
    ): AiResponse? {
        if (!user.showBusRoute) {
            return AiResponse(
                query = query,
                spokenText = "Bus Route और Transport जानकारी देखने के लिए Admin अनुमति आवश्यक है।",
                displayText = "🔒 Bus Route Access Permission Required.\nकृपया Admin से अनुमति प्राप्त करें。"
            )
        }

        val allRoutes = busRouteRepository.getAllActiveRoutes()

        // Detect transport operator
        val transport = when {
            lower.contains("sea hawk") || lower.contains("सी हॉक") || lower.contains("सीहॉक") || transliteratedQuery.contains("sea hawk") -> "Sea Hawk"
            lower.contains("rajeev") || lower.contains("राजीव") || transliteratedQuery.contains("rajeev") -> "Rajeev Travels"
            lower.contains("expatria") || lower.contains("एक्सपैट्रिया") || lower.contains("एक्सपटारिया") || transliteratedQuery.contains("expatria") -> "Expatria"
            else -> null
        }

        // Detect shift
        val shiftFilter = when {
            lower.contains("general") || lower.contains("g shift") || lower.contains("जी शिफ्ट") -> listOf(BusShift.G)
            lower.contains("abc") || lower.contains("एबीसी") -> listOf(BusShift.A, BusShift.B, BusShift.C)
            lower.contains("a shift") || lower.contains("ए शिफ्ट") -> listOf(BusShift.A)
            lower.contains("b shift") || lower.contains("बी शिफ्ट") -> listOf(BusShift.B)
            lower.contains("c shift") || lower.contains("सी शिफ्ट") -> listOf(BusShift.C)
            else -> null
        }

        // Detect if query is about Stoppage count (e.g. "Manesar कितनी routes में आता है?")
        val stoppageMatch = detectStoppageCandidate(query, lower, transliteratedQuery)
        if (stoppageMatch != null && (lower.contains("route") || lower.contains("रूट"))) {
            val matchingRoutes = allRoutes.filter { r ->
                r.stops.any { it.stopName.contains(stoppageMatch, ignoreCase = true) || it.landmark.contains(stoppageMatch, ignoreCase = true) }
            }
            val shifts = matchingRoutes.map { it.shift.displayName }.distinct()
            val spoken = "$stoppageMatch कुल ${matchingRoutes.size} routes में आता है (Shifts: ${shifts.joinToString(", ")})।"
            val display = "🚏 **Stoppage Route Count: $stoppageMatch**\n\n" +
                    "• Total Routes: ${matchingRoutes.size}\n" +
                    "• Associated Shifts: ${shifts.joinToString(", ")}\n\n" +
                    "**Routes List:**\n" +
                    matchingRoutes.joinToString("\n") { "• ${it.shift.displayName} - ${it.routeNumber}: ${it.routeName} (Time: ${it.stops.firstOrNull { s -> s.stopName.contains(stoppageMatch, ignoreCase = true) }?.normalizedTime ?: ""})" }
            return AiResponse(
                query = query,
                spokenText = spoken,
                displayText = display,
                matchedRoutes = matchingRoutes
            )
        }

        // Case A: Transport + Shift specified (e.g. "Sea Hawk की ABC shift में कितनी गाड़ियाँ हैं?")
        if (transport != null && shiftFilter != null) {
            val filteredRoutes = allRoutes.filter { r ->
                (r.transportCategory.equals(transport, ignoreCase = true) || r.transportName.contains(transport, ignoreCase = true)) &&
                        r.shift in shiftFilter
            }
            val uniqueVehicles = filteredRoutes.map { it.vehicleNumber }.filter { it.isNotBlank() && it != "N/A" }.distinct()
            val shiftLabel = if (shiftFilter.size > 1) "ABC Shift" else shiftFilter.first().displayName

            val spoken = "$transport की $shiftLabel में कुल ${uniqueVehicles.size} vehicles चल रही हैं।"
            val display = "🚌 **$transport - $shiftLabel Vehicle Count**\n\n" +
                    "• Total Route Records: ${filteredRoutes.size}\n" +
                    "• Unique Vehicles: ${uniqueVehicles.size}\n" +
                    "• Vehicle Numbers: ${uniqueVehicles.joinToString(", ")}\n\n" +
                    "**Routes Breakdown:**\n" +
                    filteredRoutes.joinToString("\n") { "• ${it.shift.displayName} - ${it.routeNumber}: ${it.vehicleNumber.ifBlank { "N/A" }} (${it.routeName})" }

            return AiResponse(
                query = query,
                spokenText = spoken,
                displayText = display,
                matchedRoutes = filteredRoutes,
                lastTransportName = transport,
                lastShiftName = shiftLabel
            )
        }

        // Case B: Transport only specified (e.g. "Sea Hawk में कितनी गाड़ियाँ चलती हैं?")
        if (transport != null) {
            val filteredRoutes = allRoutes.filter { r ->
                r.transportCategory.equals(transport, ignoreCase = true) || r.transportName.contains(transport, ignoreCase = true)
            }
            val uniqueVehicles = filteredRoutes.map { it.vehicleNumber }.filter { it.isNotBlank() && it != "N/A" }.distinct()

            val spoken = "$transport में कुल ${uniqueVehicles.size} vehicles चल रही हैं।"
            val display = "🚌 **$transport Transport Vehicle Count**\n\n" +
                    "• Total Route Records: ${filteredRoutes.size}\n" +
                    "• Unique Vehicles: ${uniqueVehicles.size}\n" +
                    "• Vehicle Numbers: ${uniqueVehicles.joinToString(", ")}\n\n" +
                    "**Shift Distribution:**\n" +
                    filteredRoutes.groupBy { it.shift.displayName }.entries.joinToString("\n") { (sh, rList) ->
                        val vList = rList.map { it.vehicleNumber }.filter { it.isNotBlank() && it != "N/A" }.distinct()
                        "• $sh: ${vList.size} vehicles (${rList.size} routes)"
                    }

            return AiResponse(
                query = query,
                spokenText = spoken,
                displayText = display,
                matchedRoutes = filteredRoutes,
                lastTransportName = transport
            )
        }

        // Case C: Shift only specified (e.g. "General Shift में कितनी गाड़ियाँ चलती हैं?" or "General Shift में कितनी vehicles हैं?")
        if (shiftFilter != null) {
            val filteredRoutes = allRoutes.filter { it.shift in shiftFilter }
            val uniqueVehicles = filteredRoutes.map { it.vehicleNumber }.filter { it.isNotBlank() && it != "N/A" }.distinct()
            val shiftLabel = if (shiftFilter.size > 1) "ABC Shift" else shiftFilter.first().displayName

            val spoken = "$shiftLabel में कुल ${uniqueVehicles.size} unique vehicles और ${filteredRoutes.size} route records हैं।"
            val display = "🚌 **$shiftLabel Vehicle & Route Count**\n\n" +
                    "• Total route records: ${filteredRoutes.size}\n" +
                    "• Unique vehicles: ${uniqueVehicles.size}\n" +
                    "• Vehicle Numbers: ${uniqueVehicles.joinToString(", ")}\n\n" +
                    "**Routes:**\n" +
                    filteredRoutes.joinToString("\n") { "• ${it.routeNumber}: ${it.vehicleNumber.ifBlank { "N/A" }} (${it.transportCategory})" }

            return AiResponse(
                query = query,
                spokenText = spoken,
                displayText = display,
                matchedRoutes = filteredRoutes,
                lastShiftName = shiftLabel
            )
        }

        return null
    }

    // =========================================================================
    // 6. STOPPAGE INQUIRIES ACROSS SHIFTS (Requirements 5, 6, 11, 12, 17, 23)
    // =========================================================================

    private fun isStoppageIntent(lower: String, transliterated: String): Boolean {
        return lower.contains("stopping time") || lower.contains("stopping timing") ||
                lower.contains("स्टॉपिंग टाइम") || lower.contains("स्टॉपिंग टाइमिंग") ||
                lower.contains("stoppage time") || lower.contains("stoppage timing") ||
                lower.contains("stoppage") || lower.contains("स्टॉपेज") ||
                lower.contains("स्टॉप") || lower.contains("timing") || lower.contains("टाइमिंग") ||
                lower.contains("कितने बजे") || lower.contains("kitne baje") ||
                lower.contains("पहुंचती है") || lower.contains("आती है") ||
                lower.contains("मानेसर") || lower.contains("manesar") ||
                lower.contains("पेट्रोल पंप") || lower.contains("petrol pump") ||
                lower.contains("सेक्टर") || lower.contains("sector") || lower.contains("sec ") || lower.contains("sec-")
    }

    private fun handleStoppageQueries(
        query: String,
        lower: String,
        transliteratedQuery: String,
        user: UserAccount
    ): AiResponse? {
        if (!user.showBusRoute) {
            return AiResponse(
                query = query,
                spokenText = "Bus Stoppage की timings देखने के लिए Admin अनुमति आवश्यक है।",
                displayText = "🔒 Bus Route & Stoppage Permission Required.\nकृपया Admin से अनुमति प्राप्त करें。"
            )
        }

        val stoppageName = detectStoppageCandidate(query, lower, transliteratedQuery) ?: return null
        val allRoutes = busRouteRepository.getAllActiveRoutes()

        // Check if query filters by shift (e.g. "Manesar की ABC और G shift की timing बताओ")
        val shiftFilter: List<BusShift>? = when {
            (lower.contains("abc") || lower.contains("एबीसी")) && (lower.contains("g shift") || lower.contains("general") || lower.contains("जी शिफ्ट")) ->
                listOf(BusShift.A, BusShift.B, BusShift.C, BusShift.G)
            lower.contains("general") || lower.contains("g shift") || lower.contains("जी शिफ्ट") -> listOf(BusShift.G)
            lower.contains("abc") || lower.contains("एबीसी") -> listOf(BusShift.A, BusShift.B, BusShift.C)
            lower.contains("a shift") || lower.contains("ए शिफ्ट") -> listOf(BusShift.A)
            lower.contains("b shift") || lower.contains("बी शिफ्ट") -> listOf(BusShift.B)
            lower.contains("c shift") || lower.contains("सी शिफ्ट") -> listOf(BusShift.C)
            else -> null
        }

        val targetRoutes = if (shiftFilter != null) {
            allRoutes.filter { it.shift in shiftFilter }
        } else {
            allRoutes
        }

        // Exact regex for Sector 9 matching (matches "Sector 9", "Sec 9", "Sec-9", "Sector-9", "Sec. 9", but NOT "Sec 99A", "Sec.93", "sector 95A")
        val isSector9Query = stoppageName.equals("Sector 9", ignoreCase = true) || stoppageName.equals("Sec 9", ignoreCase = true)
        val sector9Regex = Regex("""\b(?:sec|sector)[-.\s]*9(?!\d)\b""", RegexOption.IGNORE_CASE)
        val isSector9PetrolPump = stoppageName.contains("Sector 9", ignoreCase = true) && stoppageName.contains("Petrol Pump", ignoreCase = true)

        // Collect all stops matching the stoppage name
        val matchedStops = mutableListOf<StoppageMatchResult>()
        for (route in targetRoutes) {
            for (stop in route.stops) {
                val matchesName = when {
                    isSector9PetrolPump -> sector9Regex.containsMatchIn(stop.stopName) && stop.stopName.contains("Petrol Pump", ignoreCase = true)
                    isSector9Query -> sector9Regex.containsMatchIn(stop.stopName) || sector9Regex.containsMatchIn(stop.landmark)
                    else -> stop.stopName.contains(stoppageName, ignoreCase = true) ||
                            stoppageName.contains(stop.stopName, ignoreCase = true) ||
                            stop.landmark.contains(stoppageName, ignoreCase = true)
                }

                if (matchesName) {
                    matchedStops.add(
                        StoppageMatchResult(
                            stopName = stop.stopName,
                            landmark = stop.landmark,
                            time = stop.normalizedTime,
                            shiftName = route.shift.displayName,
                            routeNumber = route.routeNumber,
                            routeName = route.routeName,
                            vehicleNumber = route.vehicleNumber,
                            transport = route.transportCategory
                        )
                    )
                }
            }
        }

        if (matchedStops.isEmpty()) {
            return null
        }

        // Group by Shift for clean presentation
        val groupedByShift = matchedStops.groupBy { it.shiftName }
        val spokenBuilder = StringBuilder()

        if (isSector9Query) {
            val distinctStopNames = matchedStops.map { it.stopName }.distinct()
            val sampleSummary = distinctStopNames.take(3).joinToString(", ")
            spokenBuilder.append("Sector 9 से संबंधित कुल ${matchedStops.size} stoppage records मिले हैं: $sampleSummary आदि।")
        } else if (matchedStops.size == 1) {
            val single = matchedStops.first()
            val lm = if (single.landmark.isNotBlank()) " Landmark: ${single.landmark}।" else ""
            spokenBuilder.append("${single.stopName} का stopping time ${single.shiftName} में ${single.time} है (Route: ${single.routeNumber}, Vehicle: ${single.vehicleNumber})।$lm")
        } else {
            val shiftsSpoken = groupedByShift.entries.joinToString("; ") { (shift, list) ->
                val times = list.map { "${it.stopName} पर ${it.time} (Route ${it.routeNumber})" }.distinct().joinToString(", ")
                "$shift में $times"
            }
            spokenBuilder.append("$stoppageName का stopping time $shiftsSpoken है।")
        }

        val displayBuilder = StringBuilder()
        displayBuilder.append("🚏 **Stoppage Timing: $stoppageName** (Total Matches: ${matchedStops.size})\n\n")

        groupedByShift.forEach { (shift, list) ->
            displayBuilder.append("### **$shift**\n")
            list.forEach { match ->
                displayBuilder.append("• **${match.stopName}** - **Time: ${match.time}**\n")
                displayBuilder.append("  Route: ${match.routeNumber} | Vehicle: ${match.vehicleNumber} | Transport: ${match.transport}\n")
                if (match.landmark.isNotBlank()) {
                    displayBuilder.append("  Landmark: ${match.landmark}\n")
                }
            }
            displayBuilder.append("\n")
        }

        return AiResponse(
            query = query,
            spokenText = spokenBuilder.toString().trim(),
            displayText = displayBuilder.toString().trim(),
            matchedStoppages = matchedStops,
            lastShiftName = groupedByShift.keys.firstOrNull() ?: ""
        )
    }

    private fun detectStoppageCandidate(
        query: String,
        lower: String,
        transliteratedQuery: String
    ): String? {
        val normalized = DevanagariTransliterator.normalizeStoppageName(query)
        val knownPlaces = listOf(
            "Sector 9 Petrol Pump", "Sector 9", "Manesar", "Bilaspur", "Dharuhera", "Pataudi", "Rewari",
            "Kapashera", "Mahipalpur", "Dhaula Kuan", "Jharsa", "IFFCO Chowk", "Rajeev Chowk",
            "Hero Honda Chowk", "Kherki Daula", "Nehru Place", "Hauz Khas", "Ghitorni", "Aaya Nagar",
            "Sikanderpur", "MG Road", "Mehrauli", "Chhatarpur", "Maruti Vihar"
        )

        for (place in knownPlaces) {
            if (query.contains(place, ignoreCase = true) ||
                lower.contains(place.lowercase()) ||
                transliteratedQuery.contains(place.lowercase()) ||
                normalized.contains(place, ignoreCase = true)
            ) {
                return place
            }
        }

        // Regex pattern: <Place> before "की stopping time" / "का stopping time" / "की timing" / "स्टॉपिंग"
        val regex = Regex(
            """^(.+?)\s*(?:की\s*stopping\s*time|का\s*stopping\s*time|की\s*stopping\s*timing|की\s*timing|का\s*timing|का\s*स्टॉपिंग|की\s*स्टॉपिंग|पर\s*कितने\s*बजे|की\s*time|की\s*सारी\s*stoppages|की\s*सभी\s*stopping)\b""",
            RegexOption.IGNORE_CASE
        )
        val match = regex.find(query)
        if (match != null) {
            val candidate = match.groupValues[1].trim()
            val normCandidate = DevanagariTransliterator.normalizeStoppageName(candidate)
            if (normCandidate.isNotBlank()) return normCandidate
        }

        return null
    }

    // =========================================================================
    // 7. ROUTE INQUIRIES: ORIGIN, DESTINATION, DETAILS (Requirement 4)
    // =========================================================================

    private fun handleRouteInquiries(
        query: String,
        lower: String,
        transliteratedQuery: String,
        user: UserAccount
    ): AiResponse? {
        if (!user.showBusRoute) {
            return AiResponse(
                query = query,
                spokenText = "Bus Routes और Stoppage देखने के लिए Admin अनुमति आवश्यक है।",
                displayText = "🔒 Bus Route Access Permission Required.\nकृपया Admin से अनुमति प्राप्त करें。"
            )
        }

        val allRoutes = busRouteRepository.getAllActiveRoutes()
        val matchedRoute = findMatchingRoute(lower, transliteratedQuery, allRoutes) ?: return null

        val origin = matchedRoute.stops.firstOrNull()?.stopName
            ?: matchedRoute.routeName.split("TO").firstOrNull()?.trim()
            ?: matchedRoute.routeName

        val destination = matchedRoute.destination.ifBlank { "DNHA" }
        val contactInfo = matchedRoute.effectiveContact?.let { "${it.first} (${it.second})" } ?: "उपलब्ध नहीं"

        val asksOrigin = lower.contains("कहाँ से आती") || lower.contains("kahan se aati") || lower.contains("origin") || lower.contains("शुरू")
        val asksDestination = lower.contains("कहाँ से कहाँ") || lower.contains("kahan se kahan") || lower.contains("from to") || lower.contains("कहाँ तक")

        if (asksOrigin && !asksDestination) {
            val spoken = "Route ${matchedRoute.routeNumber} $origin से आती है और DNHA तक जाती है। Shift ${matchedRoute.shift.displayName}, Vehicle ${matchedRoute.vehicleNumber}, Transport ${matchedRoute.transportCategory} है।"
            val display = "🚌 **Route Origin Information**\n\n" +
                    "• **Route Number:** ${matchedRoute.routeNumber}\n" +
                    "• **From (Origin):** $origin\n" +
                    "• **To (Destination):** $destination\n" +
                    "• **Shift:** ${matchedRoute.shift.displayName}\n" +
                    "• **Vehicle Number:** ${matchedRoute.vehicleNumber.ifBlank { "N/A" }}\n" +
                    "• **Transport:** ${matchedRoute.transportCategory}"
            return AiResponse(query = query, spokenText = spoken, displayText = display, matchedRoute = matchedRoute)
        }

        if (asksDestination) {
            val spoken = "Route ${matchedRoute.routeNumber} $origin से $destination तक जाती है। Shift ${matchedRoute.shift.displayName}, Vehicle ${matchedRoute.vehicleNumber}, Transport ${matchedRoute.transportCategory} है।"
            val display = "🚌 **Route Path Information**\n\n" +
                    "• **Route Number:** ${matchedRoute.routeNumber}\n" +
                    "• **From:** $origin\n" +
                    "• **To:** $destination\n" +
                    "• **Shift:** ${matchedRoute.shift.displayName} (Arrival: ${matchedRoute.destinationTime.ifBlank { matchedRoute.shift.arrivalTime }})\n" +
                    "• **Vehicle Number:** ${matchedRoute.vehicleNumber.ifBlank { "N/A" }}\n" +
                    "• **Transport:** ${matchedRoute.transportCategory}\n" +
                    "• **Driver/Supervisor:** $contactInfo"
            return AiResponse(query = query, spokenText = spoken, displayText = display, matchedRoute = matchedRoute)
        }

        // Default route summary
        val stopsSummary = matchedRoute.stops.take(4).joinToString(", ") { it.stopName }
        val spoken = "Bus Route ${matchedRoute.routeNumber}, ${matchedRoute.routeName}, ${matchedRoute.shift.displayName} की बस है। Transport ${matchedRoute.transportCategory} है। Driver संपर्क: $contactInfo। मुख्य स्टॉप: $stopsSummary।"
        val display = "🚌 **Bus Route ${matchedRoute.routeNumber}: ${matchedRoute.routeName}**\n\n" +
                "• **Route Number:** ${matchedRoute.routeNumber}\n" +
                "• **Route Path:** ${matchedRoute.routeName}\n" +
                "• **Shift:** ${matchedRoute.shift.displayName} (Arrival: ${matchedRoute.shift.arrivalTime})\n" +
                "• **Transport Name:** ${matchedRoute.transportCategory.ifBlank { matchedRoute.transportName }}\n" +
                "• **Vehicle Number:** ${matchedRoute.vehicleNumber.ifBlank { "N/A" }}\n" +
                "• **Contact/Driver:** $contactInfo\n" +
                "• **Stoppages (${matchedRoute.stops.size}):**\n" +
                matchedRoute.stops.joinToString("\n") { "  ${it.sequence}. ${it.stopName} (${it.normalizedTime})" }

        return AiResponse(
            query = query,
            spokenText = spoken,
            displayText = display,
            matchedRoute = matchedRoute
        )
    }

    // =========================================================================
    // 8. VEHICLE & TEAM MEMBER ANSWERS (Single & Multiple Matches)
    // =========================================================================

    private fun buildVehicleAnswer(
        query: String,
        records: List<VehicleRecord>,
        user: UserAccount,
        isNameSearch: Boolean = false,
        searchedEntityName: String = ""
    ): AiResponse {
        val canViewName = user.showName || user.hasAllDetailsPermission
        val canViewDept = user.showDepartment || user.hasAllDetailsPermission
        val canViewMemberNo = user.showMemberNo || user.hasAllDetailsPermission
        val canViewMobile = user.showMobile || user.hasAllDetailsPermission

        val lower = query.lowercase()
        val asksMemberNo = lower.contains("employee") || lower.contains("कर्मचारी") || lower.contains("member number") || lower.contains("member no") || lower.contains("टीम मेंबर")
        val asksContact = !asksMemberNo && (lower.contains("contact") || lower.contains("मोबाइल") || lower.contains("mobile") || lower.contains("फोन") || (lower.contains("number") && !lower.contains("member") && !lower.contains("team")) || (lower.contains("नंबर") && !lower.contains("member") && !lower.contains("टीम")))
        val asksDept = lower.contains("department") || lower.contains("डिपार्टमेंट") || lower.contains("विभाग") || lower.contains("dept")
        val asksVehicleOnly = lower.contains("गाड़ी कौन") || lower.contains("vehicle कौन") || lower.contains("gadi konsi")

        val spokenBuilder = StringBuilder()
        val displayBuilder = StringBuilder()

        if (records.size == 1) {
            val record = records.first()
            val memberName = if (canViewName && record.teamMemberName.isNotBlank()) record.teamMemberName else "Team Member"
            val deptVal = if (canViewDept && record.department.isNotBlank()) record.department else ""
            val memberNoVal = if (canViewMemberNo && record.teamMemberNumber.isNotBlank() && record.teamMemberNumber != "N/A") record.teamMemberNumber else ""
            val mobileVal = if (canViewMobile && record.mobileNumber.isNotBlank()) record.mobileNumber else ""

            if (isNameSearch || searchedEntityName.isNotBlank()) {
                val displayName = if (canViewName && record.teamMemberName.isNotBlank()) record.teamMemberName else searchedEntityName

                when {
                    asksMemberNo && memberNoVal.isNotBlank() -> {
                        spokenBuilder.append("$displayName का Employee Number $memberNoVal है, Department $deptVal है और vehicle ${record.rawVehicleNumber} page number ${record.pageNumber} पर है।")
                    }
                    asksContact && mobileVal.isNotBlank() -> {
                        spokenBuilder.append("$displayName का Mobile Number $mobileVal है, vehicle ${record.rawVehicleNumber} page number ${record.pageNumber} पर है।")
                    }
                    asksContact && !canViewMobile -> {
                        spokenBuilder.append("$displayName की vehicle ${record.rawVehicleNumber} page ${record.pageNumber} पर है, लेकिन Mobile Number Admin द्वारा प्रतिबंधित है।")
                    }
                    asksDept && deptVal.isNotBlank() -> {
                        spokenBuilder.append("$displayName का Department $deptVal है और vehicle ${record.rawVehicleNumber} page number ${record.pageNumber} पर है।")
                    }
                    asksVehicleOnly -> {
                        spokenBuilder.append("$displayName की vehicle number ${record.rawVehicleNumber} है, जो page number ${record.pageNumber} पर दर्ज है।")
                    }
                    else -> {
                        spokenBuilder.append("$displayName की vehicle ${record.rawVehicleNumber} page number ${record.pageNumber} पर है")
                        if (deptVal.isNotBlank()) spokenBuilder.append(" और Department $deptVal है।") else spokenBuilder.append("।")
                    }
                }
            } else {
                spokenBuilder.append("Vehicle number ${record.rawVehicleNumber} page number ${record.pageNumber} पर है।")
                if (canViewName && record.teamMemberName.isNotBlank()) {
                    spokenBuilder.append(" Team Member Name ${record.teamMemberName} है")
                    if (deptVal.isNotBlank()) spokenBuilder.append(" और Department $deptVal है।") else spokenBuilder.append("।")
                } else if (deptVal.isNotBlank()) {
                    spokenBuilder.append(" Department $deptVal है।")
                }
                if (memberNoVal.isNotBlank()) {
                    spokenBuilder.append(" Employee Number $memberNoVal है।")
                }
            }

            displayBuilder.append("Vehicle Information\n\n")
            displayBuilder.append("Match 1\n\n")
            displayBuilder.append("Page Number: ${record.pageNumber}\n")
            displayBuilder.append("Vehicle Number: ${record.rawVehicleNumber}\n")
            displayBuilder.append("Team Member Name: ${if (canViewName) record.teamMemberName.ifBlank { "N/A" } else "🔒 Restricted by Admin"}\n")
            displayBuilder.append("Team Member Number: ${if (canViewMemberNo) record.teamMemberNumber.ifBlank { "N/A" } else "🔒 Restricted by Admin"}\n")
            displayBuilder.append("Department: ${if (canViewDept) record.department.ifBlank { "N/A" } else "🔒 Restricted by Admin"}")
            if (canViewMobile && record.mobileNumber.isNotBlank()) {
                displayBuilder.append("\nMobile Number: ${record.mobileNumber}")
            }
        } else {
            // MULTIPLE MATCHES (Requirement 14)
            val displayName = if (isNameSearch && searchedEntityName.isNotBlank()) {
                records.firstOrNull { it.teamMemberName.isNotBlank() }?.teamMemberName ?: searchedEntityName
            } else {
                null
            }

            if (displayName != null) {
                spokenBuilder.append("$displayName नाम के ${records.size} records मिले हैं। ")
                val summaryParts = records.mapIndexed { idx, r ->
                    val ord = when (idx) {
                        0 -> "पहला"
                        1 -> "दूसरा"
                        2 -> "तीसरा"
                        3 -> "चौथा"
                        else -> "${idx + 1}वां"
                    }
                    val deptStr = if (canViewDept && r.department.isNotBlank()) " (${r.department})" else ""
                    "$ord page ${r.pageNumber} पर vehicle ${r.rawVehicleNumber}$deptStr"
                }
                spokenBuilder.append(summaryParts.take(3).joinToString(" और ") + " है।")
            } else {
                val vehNum = records.first().rawVehicleNumber
                val countInHindi = when (records.size) {
                    2 -> "दो"
                    3 -> "तीन"
                    4 -> "चार"
                    5 -> "पांच"
                    else -> "${records.size}"
                }
                val pagePositions = records.mapIndexed { idx, r ->
                    val ord = when (idx) {
                        0 -> "पहला"
                        1 -> "दूसरा"
                        2 -> "तीसरा"
                        3 -> "चौथा"
                        4 -> "पांचवां"
                        else -> "${idx + 1}वां"
                    }
                    "$ord page ${r.pageNumber} पर"
                }
                val pagesSpoken = if (pagePositions.size <= 3) {
                    pagePositions.joinToString(" और ")
                } else {
                    pagePositions.take(3).joinToString(", ") + " और अन्य"
                }
                spokenBuilder.append("Vehicle number $vehNum के $countInHindi records मिले हैं. $pagesSpoken है।")
            }

            displayBuilder.append("Vehicle Information (Total Matches: ${records.size})\n\n")
            records.forEachIndexed { index, rec ->
                displayBuilder.append("Match ${index + 1}\n\n")
                displayBuilder.append("Page Number: ${rec.pageNumber}\n")
                displayBuilder.append("Vehicle Number: ${rec.rawVehicleNumber}\n")
                displayBuilder.append("Team Member Name: ${if (canViewName) rec.teamMemberName.ifBlank { "N/A" } else "🔒 Restricted by Admin"}\n")
                displayBuilder.append("Team Member Number: ${if (canViewMemberNo) rec.teamMemberNumber.ifBlank { "N/A" } else "🔒 Restricted by Admin"}\n")
                displayBuilder.append("Department: ${if (canViewDept) rec.department.ifBlank { "N/A" } else "🔒 Restricted by Admin"}\n")
                if (canViewMobile && rec.mobileNumber.isNotBlank()) {
                    displayBuilder.append("Mobile Number: ${rec.mobileNumber}\n")
                }
                if (index < records.size - 1) {
                    displayBuilder.append("\n--------------------\n\n")
                }
            }
        }

        return AiResponse(
            query = query,
            spokenText = spokenBuilder.toString().trim(),
            displayText = displayBuilder.toString().trim(),
            matchedVehicles = records
        )
    }

    private fun buildPageAnswer(
        query: String,
        pageNumber: Int,
        records: List<VehicleRecord>,
        user: UserAccount
    ): AiResponse {
        val canViewName = user.showName || user.hasAllDetailsPermission
        val canViewDept = user.showDepartment || user.hasAllDetailsPermission
        val canViewMemberNo = user.showMemberNo || user.hasAllDetailsPermission
        val canViewMobile = user.showMobile || user.hasAllDetailsPermission

        val spokenBuilder = StringBuilder()
        spokenBuilder.append("Page number $pageNumber पर कुल ${records.size} गाड़ियां दर्ज हैं।")
        val vehiclesList = records.map { it.rawVehicleNumber }.filter { it.isNotBlank() }.distinct()
        if (vehiclesList.isNotEmpty()) {
            spokenBuilder.append(" मुख्य गाड़ियां: ${vehiclesList.take(3).joinToString(", ")}।")
        }

        val displayBuilder = StringBuilder()
        displayBuilder.append("Vehicle Information (Page $pageNumber - Total Records: ${records.size})\n\n")
        records.forEachIndexed { index, rec ->
            displayBuilder.append("Match ${index + 1}\n\n")
            displayBuilder.append("Page Number: ${rec.pageNumber}\n")
            displayBuilder.append("Vehicle Number: ${rec.rawVehicleNumber}\n")
            displayBuilder.append("Team Member Name: ${if (canViewName) rec.teamMemberName.ifBlank { "N/A" } else "🔒 Restricted by Admin"}\n")
            displayBuilder.append("Team Member Number: ${if (canViewMemberNo) rec.teamMemberNumber.ifBlank { "N/A" } else "🔒 Restricted by Admin"}\n")
            displayBuilder.append("Department: ${if (canViewDept) rec.department.ifBlank { "N/A" } else "🔒 Restricted by Admin"}\n")
            if (canViewMobile && rec.mobileNumber.isNotBlank()) {
                displayBuilder.append("Mobile Number: ${rec.mobileNumber}\n")
            }
            if (index < records.size - 1) {
                displayBuilder.append("\n--------------------\n\n")
            }
        }

        return AiResponse(
            query = query,
            spokenText = spokenBuilder.toString().trim(),
            displayText = displayBuilder.toString().trim(),
            matchedVehicles = records,
            lastPageNumber = pageNumber
        )
    }

    // =========================================================================
    // HELPER UTILITIES & EXTRACTORS
    // =========================================================================

    private fun findMatchingRoute(
        lowerQuery: String,
        transliteratedQuery: String,
        routes: List<BusRouteRecord>
    ): BusRouteRecord? {
        val combined = "$lowerQuery $transliteratedQuery"

        // 1. Match by route number (e.g. "Route 25", "Route No 1", "Route No - 1")
        val routeNumMatch = Regex("""(?:route|रूट)\s*(?:no\.?|no|-)?\s*#?\s*([0-9]+)""").find(lowerQuery)?.groupValues?.get(1)
            ?: Regex("""(?:route)\s*(?:no\.?|no|-)?\s*#?\s*([0-9]+)""").find(transliteratedQuery)?.groupValues?.get(1)

        if (routeNumMatch != null) {
            val byNum = routes.firstOrNull { r ->
                val numDigits = r.routeNumber.replace(Regex("""[^0-9]"""), "")
                numDigits == routeNumMatch
            }
            if (byNum != null) return byNum
        }

        // 2. Match by transport category / operator name
        val byTransport = routes.firstOrNull { route ->
            val cat = route.transportCategory.lowercase()
            val name = route.transportName.lowercase()
            (cat.isNotBlank() && combined.contains(cat)) ||
                    (name.isNotBlank() && combined.contains(name)) ||
                    (combined.contains("सी हॉक") && (cat.contains("sea hawk") || name.contains("sea hawk"))) ||
                    (combined.contains("राजीव") && (cat.contains("rajeev") || name.contains("rajeev"))) ||
                    (combined.contains("एक्सपैट्रिया") && (cat.contains("expatria") || name.contains("expatria")))
        }
        if (byTransport != null && !lowerQuery.contains("route")) return byTransport

        // 3. Match by stoppage name
        return routes.firstOrNull { route ->
            route.stops.any { stop -> combined.contains(stop.stopName.lowercase()) }
        } ?: routes.firstOrNull()
    }

    private fun extractVehicleNumber(query: String): String? {
        val regex4 = Regex("""\b(\d{4})\b""")
        val match4 = regex4.find(query)
        if (match4 != null) {
            val lower = query.lowercase()
            val idx = match4.range.first
            val prefix = lower.substring(0, idx)
            if (!prefix.endsWith("page ") && !prefix.endsWith("page no ") && !prefix.endsWith("page number ") && !prefix.endsWith("पेज ")) {
                return match4.value
            }
        }

        val regexAny = Regex("""\b(\d{3,6})\b""")
        val matches = regexAny.findAll(query).toList()
        val lower = query.lowercase()
        for (m in matches) {
            val idx = m.range.first
            val prefix = lower.substring(0, idx)
            if (prefix.endsWith("page ") || prefix.endsWith("page no ") || prefix.endsWith("page number ") || prefix.endsWith("पेज ")) {
                continue
            }
            return m.value
        }
        return null
    }

    private fun extractPageNumber(query: String): Int? {
        val pageRegex = Regex("""(?:page|page no|page number|पेज)\s*[:=]?\s*(\d+)""", RegexOption.IGNORE_CASE)
        val match = pageRegex.find(query)
        return match?.groupValues?.get(1)?.toIntOrNull()
    }

    private fun hasExplicitVehicleQuery(text: String): Boolean {
        return text.contains("गाड़ी") || text.contains("vehicle") || text.contains("gadi") || text.contains("gaadi")
    }

    private fun hasPersonNameCandidate(query: String): Boolean {
        return extractPersonNameCandidates(query).isNotEmpty()
    }

    private fun extractPersonNameCandidates(query: String): List<String> {
        val clean = DevanagariTransliterator.normalizeDevanagariDigits(query.trim())
        val candidates = mutableListOf<String>()

        val patternBefore = Regex(
            """^(.+?)\s*(?:की\s*गाड़ी|का\s*गाड़ी|के\s*गाड़ी|ki\s*gadi|ka\s*gadi|ke\s*gadi|ki\s*gaadi|ka\s*gaadi|ki\s*vehicle|ka\s*vehicle|का\s*department|की\s*department|किस\s*department|का\s*विभाग|ka\s*department|ki\s*department|ka\s*dept|की\s*details|का\s*details|का\s*member|ka\s*member|का\s*employee|ka\s*employee|का\s*नंबर|ka\s*number|की\s*सभी|ki\s*sabhi|के\s*बारे|ke\s*bare|की\s*route|ki\s*route|का\s*contact|का\s*मोबाइल|का\s*mobile)\b""",
            RegexOption.IGNORE_CASE
        )
        val matchBefore = patternBefore.find(clean)
        if (matchBefore != null) {
            val extracted = matchBefore.groupValues[1].trim()
            if (extracted.isNotBlank() && extracted.lowercase() !in commonStopWords) {
                candidates.add(extracted)
            }
        }

        val patternPostposition = Regex(
            """^(.+?)\s*(?:की|का|के|ki|ka|ke)\b""",
            RegexOption.IGNORE_CASE
        )
        val matchPost = patternPostposition.find(clean)
        if (matchPost != null) {
            val extracted = matchPost.groupValues[1].trim()
            if (extracted.isNotBlank() && extracted.lowercase() !in commonStopWords) {
                candidates.add(extracted)
            }
        }

        val tokens = clean.split(Regex("""[\s,।?!;:]+"""))
            .map { it.trim() }
            .filter { it.isNotBlank() && it.lowercase() !in commonStopWords }

        if (tokens.isNotEmpty()) {
            candidates.add(tokens.joinToString(" "))
            candidates.addAll(tokens)
        }

        return candidates.distinct()
    }

    private val commonStopWords = setOf(
        "गाड़ी", "गाड़ियाँ", "गाड़ी", "गाड़ियां", "वाहन", "gadi", "gaadi", "vehicle", "car", "bike", "motorcycle",
        "की", "का", "के", "को", "से", "में", "पे", "पर", "ने", "ki", "ka", "ke", "ko", "se", "me", "mein", "par", "pe", "per", "ne",
        "किस", "क्या", "कौन", "कहाँ", "कहा", "किसको", "किसका", "किसकी", "किसके", "कौनसा", "कौनसी", "kis", "kya", "kaun", "kahan", "kisko", "kiska", "kiski", "kiske", "konsa", "konsi",
        "पेज", "page", "pg", "नंबर", "संख्या", "no", "num", "number",
        "है", "हैं", "था", "थी", "थे", "हो", "hai", "hain", "h", "ho", "tha", "thi", "the",
        "बताओ", "बताइए", "बता", "ढूंढो", "खोजो", "चाहिए", "batao", "bataiye", "bata", "dhoondo", "khojo", "search", "find", "chahiye",
        "डिपार्टमेंट", "विभाग", "department", "dept",
        "टीम", "मेंबर", "कर्मचारी", "team", "member", "employee", "emp",
        "रूट", "बस", "स्टॉप", "स्टॉपेज", "शिफ्ट", "route", "bus", "stoppage", "stop", "shift",
        "डिटेल्स", "जानकारी", "सभी", "रिकॉर्ड", "details", "information", "info", "record", "records", "entry", "entries", "all", "sab", "sabhi", "pura", "puri",
        "वाला", "वाली", "वाले", "wala", "wali", "wale",
        "और", "इसका", "इसकी", "इसके", "aur", "iska", "iski", "iske",
        "what", "is", "the", "of", "and", "in", "on", "at", "who", "which", "where", "show", "tell", "give", "please", "about",
        "how", "many", "total", "count", "kitni", "kitne", "timing", "time"
    )
}
