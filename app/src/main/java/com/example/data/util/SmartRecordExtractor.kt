package com.example.data.util

import com.example.data.local.InitialDataSeeder
import com.example.data.model.VehicleRecord
import com.example.data.repository.ParsedRecordPreview
import java.math.BigDecimal

/**
 * Intelligent AI-like Semantic Record Extractor and Column Auto-Detector.
 * Automatically analyzes, classifies, and fixes raw row data and tokens into
 * the correct columns:
 *   - Page Number
 *   - Vehicle Number (including multi-vehicles, BIKE/CAR labels, registration numbers)
 *   - Member / Employee No (distinct from vehicle numbers)
 *   - Member Name (person names)
 *   - Mobile / Contact Number (Indian 10-digit, dual mobile, NA handling)
 *   - Department (PRD, BPD, PED, MTD, FAD, HRD, etc.)
 */
object SmartRecordExtractor {

    private val KNOWN_DEPTS = setOf(
        "BPD", "PRD", "PED", "PID", "FAD", "HRD", "EHS", "MTD", "MMD", "PCD", "SCE",
        "SPPD", "SQD", "TIE", "GAD", "QAD", "ACCOUNTS", "FINANCE", "ADMIN", "SECURITY",
        "MAINTENANCE", "LOGISTICS", "QUALITY", "PRODUCTION", "SAFETY", "CANTEEN", "STORE",
        "HR", "IT", "ENGG", "PURCHASE", "DISPATCH"
    )

    private val DEPT_PREFIXES = listOf(
        "PRD", "PED", "MTD", "BPD", "PID", "FAD", "HRD", "MMD", "SPPD", "SQD", "TIE"
    )

    /**
     * Intelligently builds a VehicleRecord and ParsedRecordPreview from a list of cell values in a row.
     * Tokens can appear in ANY order. The algorithm scores and assigns each cell to its optimal column.
     */
    fun extractSmartRecord(
        rawTokens: List<String>,
        defaultPage: Int = 1,
        lineIndex: Int = 1
    ): Pair<VehicleRecord?, ParsedRecordPreview> {
        val cleanTokens = rawTokens
            .map { cleanCellString(it) }
            .filter { it.isNotBlank() && !isHeaderLabel(it) }

        if (cleanTokens.isEmpty()) {
            return Pair(
                null,
                ParsedRecordPreview(
                    lineIndex = lineIndex,
                    pageNumber = defaultPage,
                    rawVehicleNumber = "",
                    teamMemberNumber = "",
                    teamMemberName = "",
                    mobileNumber = "",
                    department = "",
                    isValid = false,
                    validationMessage = "Empty row"
                )
            )
        }

        var detectedPage: Int? = null
        var detectedVeh: String? = null
        var detectedMemberNo: String? = null
        var detectedName: String? = null
        var detectedMobile: String? = null
        var detectedDept: String? = null

        val unassignedTokens = mutableListOf<String>()

        // Pass 1: High-confidence deterministic classification
        for (token in cleanTokens) {
            when {
                // 1. Check for Mobile Number (10-digit or dual mobile)
                detectedMobile == null && isMobileNumber(token) -> {
                    detectedMobile = cleanMobileNumber(token)
                }

                // 2. Check for Department (matches known dept or prefix)
                detectedDept == null && isDepartment(token) -> {
                    detectedDept = token.uppercase().trim()
                }

                // 3. Check for Vehicle Number with slashes or car/bike suffixes or letters+digits
                detectedVeh == null && isExplicitVehicleNumber(token) -> {
                    detectedVeh = cleanVehicleString(token)
                }

                else -> {
                    unassignedTokens.add(token)
                }
            }
        }

        // Pass 2: Analyze remaining numeric & text tokens
        val numericTokens = mutableListOf<String>()
        val textTokens = mutableListOf<String>()

        for (token in unassignedTokens) {
            val digitsOnly = token.filter { it.isDigit() }
            if (digitsOnly.length == token.length && token.isNotEmpty()) {
                numericTokens.add(token)
            } else if (token.any { it.isLetter() }) {
                textTokens.add(token)
            } else {
                // Token has mixed symbols/digits (like "2350/7076" or "10-20")
                if (token.contains("/") || token.contains("\\") || token.contains(",")) {
                    if (detectedVeh == null) {
                        detectedVeh = cleanVehicleString(token)
                    } else {
                        numericTokens.add(token)
                    }
                } else {
                    numericTokens.add(token)
                }
            }
        }

        // Pass 3: Process Numeric Tokens (could be Page, Vehicle, MemberNo)
        // Sort numeric tokens by length or semantic meaning
        for (num in numericTokens) {
            val intVal = num.toIntOrNull()

            // Check for Mobile number that didn't hit strict regex earlier (e.g. 10 digits)
            if (detectedMobile == null && num.length == 10) {
                detectedMobile = num
                continue
            }

            // Check for Page Number (typically small 1..300, and often in first position)
            if (detectedPage == null && intVal != null && intVal in 1..250 && cleanTokens.firstOrNull() == num) {
                detectedPage = intVal
                continue
            }

            // Check for Vehicle number (typically 4 digits e.g. 5866, 0854, 7076, 2350)
            if (detectedVeh == null && (num.length == 4 || num.length == 3)) {
                detectedVeh = num
                continue
            }

            // Check for Employee / Member Number (1 to 5 digits e.g. 345, 0595, 2751, 1010)
            if (detectedMemberNo == null && num.length in 1..5) {
                detectedMemberNo = num
                continue
            }

            // Fallback for Vehicle
            if (detectedVeh == null) {
                detectedVeh = num
                continue
            }

            // Fallback for Member No
            if (detectedMemberNo == null) {
                detectedMemberNo = num
                continue
            }
        }

        // Pass 4: Process Text Tokens (could be Name, Department, Vehicle Label)
        for (txt in textTokens) {
            // Check if department not found yet
            if (detectedDept == null && isDepartment(txt)) {
                detectedDept = txt.uppercase().trim()
                continue
            }

            // Check if text is a vehicle suffix (e.g. "BIKE", "CAR", "A", "V", "OM", "SAN")
            if (detectedVeh != null && isVehicleSuffix(txt)) {
                detectedVeh = "$detectedVeh $txt"
                continue
            }

            // Check if Person Name (contains spaces or common name structures, 2+ letters)
            if (detectedName == null && isPersonName(txt)) {
                detectedName = cleanPersonName(txt)
                continue
            }

            // Fallback: If Department still empty and short text
            if (detectedDept == null && txt.length <= 15 && txt.none { it.isDigit() }) {
                detectedDept = txt.uppercase().trim()
                continue
            }

            // Fallback: Append to name if name already exists
            if (detectedName != null) {
                detectedName = "$detectedName $txt".trim()
            } else {
                detectedName = cleanPersonName(txt)
            }
        }

        // Final consolidation & smart defaults
        val finalPage = detectedPage ?: defaultPage
        val finalVeh = detectedVeh?.trim() ?: ""
        val finalMemberNo = detectedMemberNo?.trim() ?: ""
        val finalName = detectedName?.trim() ?: ""
        val finalMobile = detectedMobile?.trim() ?: ""
        val finalDept = detectedDept?.trim() ?: ""

        val isValid = finalVeh.isNotBlank() || finalName.isNotBlank()
        val validationMsg = when {
            finalVeh.isBlank() && finalName.isNotBlank() -> "Auto-Fixed (Missing Vehicle No)"
            finalVeh.isNotBlank() && finalName.isBlank() -> "Auto-Fixed (Missing Name)"
            isValid -> "Smart Parsed & Validated"
            else -> "Invalid Row Data"
        }

        val record = if (isValid) {
            InitialDataSeeder.createRecord(
                page = finalPage,
                veh = if (finalVeh.isNotBlank()) finalVeh else "N/A",
                memberNo = finalMemberNo,
                memberName = finalName,
                contact = finalMobile,
                dept = finalDept
            )
        } else {
            null
        }

        val preview = ParsedRecordPreview(
            lineIndex = lineIndex,
            pageNumber = finalPage,
            rawVehicleNumber = finalVeh.ifBlank { "N/A" },
            teamMemberNumber = finalMemberNo,
            teamMemberName = finalName,
            mobileNumber = finalMobile,
            department = finalDept,
            isValid = isValid,
            validationMessage = validationMsg
        )

        return Pair(record, preview)
    }

    /**
     * Cleans cell string values (stripping scientific notation, trailing decimals like .0).
     */
    fun cleanCellString(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return ""

        if (trimmed.contains("E+", ignoreCase = true) || trimmed.contains("E-", ignoreCase = true)) {
            try {
                val bd = BigDecimal(trimmed)
                return bd.toPlainString().substringBefore(".")
            } catch (e: Exception) {
                // fall through
            }
        }

        if (trimmed.endsWith(".0")) {
            return trimmed.removeSuffix(".0")
        }

        val doubleVal = trimmed.toDoubleOrNull()
        if (doubleVal != null && doubleVal % 1.0 == 0.0) {
            return doubleVal.toLong().toString()
        }

        return trimmed
    }

    private fun isHeaderLabel(token: String): Boolean {
        val lower = token.lowercase().trim()
        return lower in setOf(
            "page", "page no", "page #", "s.no", "sno", "sr no", "sn",
            "veh", "veh no", "veh.", "vehicle", "vehicle no", "vehicle number",
            "emp no", "emp id", "member no", "memberno", "tm no", "team member no",
            "name", "member name", "tm name", "team member name", "employee name",
            "mobile", "mobile no", "contact", "contact no", "phone", "phone no",
            "dept", "dept.", "department", "section"
        )
    }

    private fun isMobileNumber(token: String): Boolean {
        val clean = token.replace(" ", "").replace("-", "")
        if (clean.equals("#N/A", ignoreCase = true) || clean.equals("N/A", ignoreCase = true)) return false

        // Indian 10-digit mobile number starting with 6, 7, 8, 9
        val singlePattern = Regex("""^(?:\+91|0)?([6-9]\d{9})$""")
        if (singlePattern.matches(clean)) return true

        // Dual mobile number e.g. 9810446529/9810446530 or 9810446529, 9810446530
        val dualPattern = Regex("""^(?:\+91|0)?[6-9]\d{9}[/,\s]+(?:\+91|0)?[6-9]\d{9}$""")
        return dualPattern.matches(clean)
    }

    private fun cleanMobileNumber(token: String): String {
        var s = token.trim()
        if (s.startsWith("+91")) s = s.removePrefix("+91").trim()
        if (s.startsWith("91") && s.length == 12) s = s.removePrefix("91").trim()
        if (s.startsWith("0") && s.length == 11) s = s.removePrefix("0").trim()
        return s
    }

    private fun isDepartment(token: String): Boolean {
        val upper = token.uppercase().trim()
        if (upper in KNOWN_DEPTS) return true

        for (prefix in DEPT_PREFIXES) {
            if (upper.startsWith(prefix) && (upper.length == prefix.length || upper[prefix.length].isWhitespace() || upper[prefix.length] == '-')) {
                return true
            }
        }

        if (upper.contains("DEPT") || upper.contains("MAINT") || upper.contains("ELEC") || upper.contains("LOGISTICS")) {
            return true
        }

        return false
    }

    private fun isExplicitVehicleNumber(token: String): Boolean {
        val upper = token.uppercase().trim()
        // Contains multiple vehicle numbers like 2350/7076 or 5078\6414 or 6467\2691\3948
        if (upper.contains("/") || upper.contains("\\")) {
            val parts = upper.split("/", "\\")
            if (parts.any { it.filter { ch -> ch.isDigit() }.length in 2..4 }) {
                return true
            }
        }

        // Contains vehicle suffixes like "6673 BIKE", "6673 CAR", "8577 V", "7076 A", "5355 OM"
        val suffixPattern = Regex("""^\d{3,4}\s*(?:BIKE|CAR|SCOOTER|A|B|C|D|M|S|V|OM|SAN|VIRENDER|CHA|SHA)$""", RegexOption.IGNORE_CASE)
        if (suffixPattern.matches(upper)) return true

        // Standard Indian registration like HR26AB1234, DL3CAB1234, UP16B1234
        val regPattern = Regex("""^[A-Z]{2}\s*\d{1,2}\s*[A-Z]{0,3}\s*\d{3,4}$""", RegexOption.IGNORE_CASE)
        if (regPattern.matches(upper)) return true

        return false
    }

    private fun cleanVehicleString(token: String): String {
        return token.replace("\\s+".toRegex(), " ").trim()
    }

    private fun isVehicleSuffix(token: String): Boolean {
        val upper = token.uppercase().trim()
        return upper in setOf("BIKE", "CAR", "SCOOTER", "A", "B", "C", "D", "M", "S", "V", "OM", "SAN", "VIRENDER", "CHA", "SHA")
    }

    private fun isPersonName(token: String): Boolean {
        val trimmed = token.trim()
        if (trimmed.length < 2) return false
        if (isDepartment(trimmed)) return false

        // Person names mostly consist of letters, dots, and spaces
        val letterCount = trimmed.count { it.isLetter() }
        val digitCount = trimmed.count { it.isDigit() }

        if (digitCount > 0) return false
        return letterCount >= 2
    }

    private fun cleanPersonName(name: String): String {
        return name.split(" ")
            .filter { it.isNotBlank() }
            .joinToString(" ") { word ->
                word.lowercase().replaceFirstChar { if (it.isLowerCase()) it.titlecase() else it.toString() }
            }
    }
}
