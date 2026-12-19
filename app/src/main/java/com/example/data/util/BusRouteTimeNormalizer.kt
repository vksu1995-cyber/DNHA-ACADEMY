package com.example.data.util

import java.util.Locale

object BusRouteTimeNormalizer {

    data class NormalizedTimeResult(
        val displayTime: String,
        val rawTime: String,
        val isDropOnly: Boolean = false,
        val isPickupOnly: Boolean = false,
        val stopRemark: String = "",
        val specialNote: String = ""
    )

    /**
     * Normalizes time representation from raw PDF string values into 12-hour AM/PM format,
     * preserving all special remarks like Route No 8, N/A, Drop Only, Only Pickup, etc.
     */
    fun normalize(raw: String, shiftContext: String? = null): NormalizedTimeResult {
        val trimmed = raw.trim()
        val lower = trimmed.lowercase(Locale.ROOT)

        // Special Remarks Check
        when {
            lower.contains("route no 8") || lower.contains("route no. 8") || lower.contains("route 8") -> {
                return NormalizedTimeResult(
                    displayTime = "Route No 8",
                    rawTime = trimmed,
                    stopRemark = "ROUTE NO 8",
                    specialNote = "Operated via Route No 8"
                )
            }
            lower.contains("only c shift pickup") -> {
                return NormalizedTimeResult(
                    displayTime = "ONLY C SHIFT PICKUP",
                    rawTime = trimmed,
                    isPickupOnly = true,
                    stopRemark = "ONLY C SHIFT PICKUP",
                    specialNote = "C Shift pickup only"
                )
            }
            lower.contains("b shift pick up only") || lower.contains("b shift pickup only") -> {
                return NormalizedTimeResult(
                    displayTime = "B Shift Pickup Only",
                    rawTime = trimmed,
                    isPickupOnly = true,
                    stopRemark = "B SHIFT PICKUP ONLY",
                    specialNote = "B Shift pickup only"
                )
            }
            lower.contains("a shift drop only") -> {
                return NormalizedTimeResult(
                    displayTime = "A Shift Drop Only",
                    rawTime = trimmed,
                    isDropOnly = true,
                    stopRemark = "A SHIFT DROP ONLY",
                    specialNote = "A Shift drop only"
                )
            }
            lower.contains("drop only") || lower == "drop" -> {
                return NormalizedTimeResult(
                    displayTime = "Drop Only",
                    rawTime = trimmed,
                    isDropOnly = true,
                    stopRemark = "DROP ONLY",
                    specialNote = "Passengers can alight only at this stoppage"
                )
            }
            lower.contains("only drop") -> {
                return NormalizedTimeResult(
                    displayTime = "Drop Only",
                    rawTime = trimmed,
                    isDropOnly = true,
                    stopRemark = "DROP ONLY",
                    specialNote = trimmed
                )
            }
            lower.contains("only pickup") || lower.contains("pickup only") -> {
                // Check if it also has digits, e.g. "513 Only Pickup"
                val digits = trimmed.filter { it.isDigit() }
                if (digits.isNotEmpty()) {
                    val formattedTime = formatDigits(digits, shiftContext)
                    return NormalizedTimeResult(
                        displayTime = "$formattedTime (Pickup Only)",
                        rawTime = trimmed,
                        isPickupOnly = true,
                        stopRemark = "ONLY PICKUP",
                        specialNote = "Pickup only at $formattedTime"
                    )
                }
                return NormalizedTimeResult(
                    displayTime = "Pickup Only",
                    rawTime = trimmed,
                    isPickupOnly = true,
                    stopRemark = "ONLY PICKUP",
                    specialNote = trimmed
                )
            }
            lower == "na" || lower == "n/a" || lower == "-" || lower.isBlank() -> {
                return NormalizedTimeResult(
                    displayTime = "N/A",
                    rawTime = trimmed,
                    stopRemark = "N/A",
                    specialNote = "Not scheduled / Not applicable"
                )
            }
        }

        // Clean digits
        val digits = trimmed.filter { it.isDigit() }
        if (digits.isEmpty()) {
            return NormalizedTimeResult(
                displayTime = trimmed,
                rawTime = trimmed,
                stopRemark = trimmed.uppercase(Locale.ROOT),
                specialNote = ""
            )
        }

        val formatted = formatDigits(digits, shiftContext)
        return NormalizedTimeResult(
            displayTime = formatted,
            rawTime = trimmed,
            stopRemark = ""
        )
    }

    private fun formatDigits(digits: String, shiftContext: String?): String {
        val padded = if (digits.length == 3) "0$digits" else digits
        if (padded.length == 4) {
            val hour = padded.substring(0, 2).toIntOrNull() ?: 0
            val minute = padded.substring(2, 4).toIntOrNull() ?: 0
            return formatTo12Hour(hour, minute, shiftContext)
        }
        return digits
    }

    private fun formatTo12Hour(hour24: Int, minute: Int, shiftContext: String?): String {
        var h = hour24
        var period = if (h >= 12) "PM" else "AM"

        if (shiftContext != null) {
            val shift = shiftContext.uppercase()
            if ((shift.contains("B") || shift.contains("AFTERNOON")) && h in 1..5) {
                period = "PM"
            } else if ((shift.contains("C") || shift.contains("NIGHT")) && h in 8..11) {
                period = "PM"
            } else if ((shift.contains("A") || shift.contains("G")) && h in 4..11) {
                period = "AM"
            }
        }

        val displayHour = when {
            h == 0 -> 12
            h > 12 -> h - 12
            else -> h
        }

        return String.format(Locale.US, "%02d:%02d %s", displayHour, minute, period)
    }
}

