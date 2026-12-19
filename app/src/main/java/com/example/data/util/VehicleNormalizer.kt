package com.example.data.util

import java.security.MessageDigest
import java.security.SecureRandom
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object VehicleNormalizer {

    private const val PBKDF2_ALGORITHM = "PBKDF2WithHmacSHA256"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val PBKDF2_KEY_BITS = 256
    private const val SALT_BYTES = 16

    /**
     * Extracts individual numeric vehicle tokens from raw strings while preserving leading zeros.
     */
    fun extractNumericTokens(raw: String): List<String> {
        if (raw.isBlank()) return emptyList()
        val sanitized = raw.replace("/", " ")
            .replace("\\", " ")
            .replace(",", " ")
            .replace(";", " ")
            .replace("-", " ")
            .trim()

        val tokens = sanitized.split("\\s+".toRegex())
        val numericList = mutableListOf<String>()

        for (token in tokens) {
            val digitMatch = "\\d+".toRegex().findAll(token).map { it.value }.toList()
            for (digits in digitMatch) {
                if (digits.isNotBlank()) {
                    numericList.add(digits)
                }
            }
        }
        return numericList.distinct()
    }

    /**
     * Extracts label/type if present (e.g. BIKE, CAR, V, A, M, S, W, D, OM, SAN).
     */
    fun extractVehicleLabel(raw: String): String {
        val nonDigits = raw.replace("/", " ")
            .replace("\\", " ")
            .replace("\\d".toRegex(), " ")
            .trim()
        val parts = nonDigits.split("\\s+".toRegex()).filter { it.isNotBlank() }
        return parts.joinToString(" ").uppercase()
    }

    /**
     * Normalized tokens as a comma-separated string for indexed storage.
     */
    fun getNormalizedStorageString(raw: String): String {
        return extractNumericTokens(raw).joinToString(",")
    }

    /**
     * Checks if a vehicle record matches a search query:
     * - Exact match (preserving leading zeros, e.g., "0854", "1")
     * - Partial token match (e.g., "854" matches "0854", "5866" matches "5866")
     * - Last-4-digits match when user enters a full registration plate (e.g., "HR26AB5866" -> last 4 "5866")
     * - Raw text / label match (e.g., "5296 W", "6673 BIKE", "8577 M")
     */
    fun matchesVehicle(rawVehicle: String, normalizedVehicles: String, query: String): Boolean {
        val cleanQuery = query.trim()
        if (cleanQuery.isBlank()) return false

        if (rawVehicle.lowercase().contains(cleanQuery.lowercase())) {
            return true
        }

        val queryDigits = cleanQuery.filter { it.isDigit() }
        if (queryDigits.isBlank()) return false

        val tokens = if (normalizedVehicles.isNotBlank()) {
            normalizedVehicles.split(",").filter { it.isNotBlank() }
        } else {
            extractNumericTokens(rawVehicle)
        }

        val last4Digits = if (queryDigits.length >= 4) queryDigits.takeLast(4) else null

        for (token in tokens) {
            if (token == queryDigits) return true
            if (token.contains(queryDigits)) return true
            if (last4Digits != null && token.length >= 4 && (token == last4Digits || token.endsWith(last4Digits))) {
                return true
            }
            if (token.length >= 4 && queryDigits.length > token.length && queryDigits.endsWith(token)) {
                return true
            }
        }
        return false
    }

    private val explicitPageRegex = Regex("""^(?:page\s*(?:no\.?|number)?\s*[:#\-]?\s*|p\s*)(\d{1,3})$""")
    private val explicitCategoryRegex = Regex("""^veh\s*([123])$""")

    fun isExplicitPageQuery(query: String): Boolean {
        val q = query.trim().lowercase()
        return q.isNotBlank() && explicitPageRegex.matches(q)
    }

    fun extractExplicitCategoryQuery(query: String): String? {
        val match = explicitCategoryRegex.matchEntire(query.trim().lowercase()) ?: return null
        return "VEH ${match.groupValues[1]}"
    }

    fun matchesPageNumber(pageNumber: Int, query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isBlank()) return false
        val pageStr = pageNumber.toString()
        if (q == pageStr) return true

        val explicitPageMatch = explicitPageRegex.matchEntire(q)
        if (explicitPageMatch != null) {
            return explicitPageMatch.groupValues[1].toIntOrNull() == pageNumber
        }
        return false
    }

    fun matchesTeamMember(
        memberNo: String,
        memberName: String,
        mobile: String,
        department: String,
        query: String
    ): Boolean {
        val q = query.trim().lowercase()
        if (q.isBlank()) return false

        val lowerName = memberName.lowercase()
        val nameMatches = lowerName.contains(q) || run {
            val words = q.split("\\s+".toRegex()).filter { it.isNotBlank() }
            words.isNotEmpty() && words.all { lowerName.contains(it) }
        }

        return nameMatches ||
            memberNo.lowercase().contains(q) ||
            mobile.replace(" ", "").lowercase().contains(q.replace(" ", "")) ||
            department.lowercase().contains(q)
    }

    fun matchesName(memberName: String, query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isBlank()) return false
        val lowerName = memberName.lowercase()
        if (lowerName.contains(q)) return true
        val words = q.split("\\s+".toRegex()).filter { it.isNotBlank() }
        return words.isNotEmpty() && words.all { lowerName.contains(it) }
    }

    /**
     * Salted PBKDF2WithHmacSHA256 password hashing (`pbkdf2$<iterations>$<saltHex>$<hashHex>`).
     */
    fun hashPassword(password: String): String {
        val salt = ByteArray(SALT_BYTES)
        SecureRandom().nextBytes(salt)
        val hash = pbkdf2(password, salt, PBKDF2_ITERATIONS)
        return "pbkdf2$$PBKDF2_ITERATIONS$${toHex(salt)}$${toHex(hash)}"
    }

    /**
     * Verifies a candidate secret against a stored PBKDF2 digest using constant-time comparison.
     */
    fun verifyPassword(password: String, storedDigest: String): Boolean {
        if (storedDigest.isBlank() || password.isBlank()) return false
        val parts = storedDigest.split("$")
        if (parts.size != 4 || parts[0] != "pbkdf2") return false
        val iterations = parts[1].toIntOrNull() ?: return false
        val salt = fromHex(parts[2]) ?: return false
        val expectedHash = fromHex(parts[3]) ?: return false
        val actualHash = pbkdf2(password, salt, iterations)
        return MessageDigest.isEqual(actualHash, expectedHash)
    }

    private fun pbkdf2(password: String, salt: ByteArray, iterations: Int): ByteArray {
        val spec = PBEKeySpec(password.toCharArray(), salt, iterations, PBKDF2_KEY_BITS)
        return try {
            SecretKeyFactory.getInstance(PBKDF2_ALGORITHM).generateSecret(spec).encoded
        } finally {
            spec.clearPassword()
        }
    }

    private fun toHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    private fun fromHex(hex: String): ByteArray? {
        if (hex.length % 2 != 0 || hex.isEmpty()) return null
        return try {
            ByteArray(hex.length / 2) { i ->
                hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
        } catch (_: Exception) {
            null
        }
    }
}
