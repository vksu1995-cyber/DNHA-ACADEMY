package com.example.data.util

import com.example.data.local.InitialDataSeeder
import com.example.data.model.VehicleRecord
import com.example.data.repository.ParsedRecordPreview
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.util.zip.ZipInputStream
import org.xmlpull.v1.XmlPullParser
import org.xmlpull.v1.XmlPullParserFactory

/**
 * High-performance, zero-external-dependency Excel (.xlsx) parser for Android.
 * Reads OpenXML ZIP structure:
 *  - xl/sharedStrings.xml (for string lookups)
 *  - xl/worksheets/sheet*.xml (for row and cell data)
 *
 * Supports single-table sheets and multi-column groupings (e.g. Master Data with repeated VEH/Member columns).
 */
object ExcelRegisterParser {

    private const val MAX_ZIP_ENTRIES = 200
    private const val MAX_ENTRY_BYTES = 15 * 1024 * 1024
    private const val MAX_TOTAL_UNCOMPRESSED_BYTES = 40 * 1024 * 1024

    data class ExcelParseResult(
        val records: List<VehicleRecord>,
        val previewRows: List<ParsedRecordPreview>,
        val sheetNames: List<String>,
        val totalRowsRead: Int,
        val errorMessage: String? = null
    )

    private fun readBoundedEntryBytes(zipIn: ZipInputStream, remainingBudget: Int): ByteArray? {
        val cap = minOf(MAX_ENTRY_BYTES, remainingBudget)
        if (cap <= 0) return null
        val out = java.io.ByteArrayOutputStream()
        val buffer = ByteArray(8192)
        var total = 0
        while (true) {
            val read = zipIn.read(buffer)
            if (read <= 0) break
            total += read
            if (total > cap) {
                throw SecurityException("Excel entry exceeds uncompressed safety limit")
            }
            out.write(buffer, 0, read)
        }
        return out.toByteArray()
    }

    fun parseXlsx(bytes: ByteArray): ExcelParseResult {
        try {
            val sharedStrings = extractSharedStrings(bytes)
            val sheetDataMap = extractWorksheets(bytes)

            if (sheetDataMap.isEmpty()) {
                return ExcelParseResult(
                    records = emptyList(),
                    previewRows = emptyList(),
                    sheetNames = emptyList(),
                    totalRowsRead = 0,
                    errorMessage = "No worksheet found in Excel file"
                )
            }

            val allRecords = mutableListOf<VehicleRecord>()
            val allPreviews = mutableListOf<ParsedRecordPreview>()
            var globalLineIndex = 1

            // Prefer 'Mastar Data' or 'Master Data' or 'Sheet1' or the first available sheet
            val sortedSheetNames = sheetDataMap.keys.sortedWith { a, b ->
                when {
                    a.contains("mast", ignoreCase = true) -> -1
                    b.contains("mast", ignoreCase = true) -> 1
                    a.contains("data", ignoreCase = true) -> -1
                    b.contains("data", ignoreCase = true) -> 1
                    else -> a.compareTo(b)
                }
            }

            for (sheetName in sortedSheetNames) {
                val rawRows = parseSheetXml(sheetDataMap[sheetName] ?: continue, sharedStrings)
                if (rawRows.isEmpty()) continue

                val (sheetRecords, sheetPreviews) = extractRecordsFromSheetRows(rawRows, globalLineIndex)
                allRecords.addAll(sheetRecords)
                allPreviews.addAll(sheetPreviews)
                globalLineIndex += sheetPreviews.size
            }

            return ExcelParseResult(
                records = allRecords,
                previewRows = allPreviews,
                sheetNames = sortedSheetNames,
                totalRowsRead = allPreviews.size
            )
        } catch (e: Exception) {
            return ExcelParseResult(
                records = emptyList(),
                previewRows = emptyList(),
                sheetNames = emptyList(),
                totalRowsRead = 0,
                errorMessage = "Failed to parse Excel file: ${e.message}"
            )
        }
    }

    /**
     * Extracts shared strings from xl/sharedStrings.xml
     */
    private fun extractSharedStrings(bytes: ByteArray): List<String> {
        val strings = mutableListOf<String>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zipIn ->
                var entriesSeen = 0
                var entry = zipIn.nextEntry
                while (entry != null && entriesSeen < MAX_ZIP_ENTRIES) {
                    entriesSeen++
                    if (entry.name.equals("xl/sharedStrings.xml", ignoreCase = true) ||
                        entry.name.endsWith("/sharedStrings.xml", ignoreCase = true)
                    ) {
                        val entryBytes = readBoundedEntryBytes(zipIn, MAX_ENTRY_BYTES) ?: break
                        val factory = XmlPullParserFactory.newInstance().apply {
                            setFeature("http://xmlpull.org/v1/doc/features.html#process-docdecl", false)
                        }
                        val parser = factory.newPullParser()
                        parser.setInput(ByteArrayInputStream(entryBytes), "UTF-8")

                        var eventType = parser.eventType
                        var inSi = false
                        var currentSiText = StringBuilder()

                        while (eventType != XmlPullParser.END_DOCUMENT) {
                            when (eventType) {
                                XmlPullParser.START_TAG -> {
                                    when (parser.name) {
                                        "si" -> {
                                            inSi = true
                                            currentSiText = StringBuilder()
                                        }
                                        "t" -> {
                                            if (inSi) {
                                                val text = parser.nextText()
                                                currentSiText.append(text)
                                            }
                                        }
                                    }
                                }
                                XmlPullParser.END_TAG -> {
                                    if (parser.name == "si") {
                                        inSi = false
                                        strings.add(currentSiText.toString().trim())
                                    }
                                }
                            }
                            eventType = parser.next()
                        }
                        break
                    }
                    zipIn.closeEntry()
                    entry = zipIn.nextEntry
                }
            }
        } catch (_: Exception) {
            // Return collected strings safely
        }
        return strings
    }

    /**
     * Extracts worksheet XML contents from xl/worksheets/sheet*.xml with Zip-bomb bounds.
     */
    private fun extractWorksheets(bytes: ByteArray): Map<String, ByteArray> {
        val sheets = mutableMapOf<String, ByteArray>()
        try {
            ZipInputStream(ByteArrayInputStream(bytes)).use { zipIn ->
                var entriesSeen = 0
                var remainingBudget = MAX_TOTAL_UNCOMPRESSED_BYTES
                var entry = zipIn.nextEntry
                while (entry != null && entriesSeen < MAX_ZIP_ENTRIES && remainingBudget > 0) {
                    entriesSeen++
                    val name = entry.name
                    if ((name.startsWith("xl/worksheets/", ignoreCase = true) || name.contains("worksheets/")) &&
                        name.endsWith(".xml", ignoreCase = true)
                    ) {
                        val simpleName = name.substringAfterLast("/").removeSuffix(".xml")
                        val sheetBytes = readBoundedEntryBytes(zipIn, remainingBudget) ?: break
                        remainingBudget -= sheetBytes.size
                        sheets[simpleName] = sheetBytes
                    }
                    zipIn.closeEntry()
                    entry = zipIn.nextEntry
                }
            }
        } catch (_: Exception) {
            // Ignore malformed entries safely
        }
        return sheets
    }

    /**
     * Parses sheet XML rows and cells into a 2D grid of column index -> clean formatted value.
     */
    private fun parseSheetXml(
        sheetXmlBytes: ByteArray,
        sharedStrings: List<String>
    ): List<Map<Int, String>> {
        val rows = mutableListOf<Map<Int, String>>()
        try {
            val parser = XmlPullParserFactory.newInstance().newPullParser()
            parser.setInput(ByteArrayInputStream(sheetXmlBytes), "UTF-8")

            var eventType = parser.eventType
            var currentRowMap = mutableMapOf<Int, String>()
            var currentCellCol = 0
            var currentCellType = ""
            var currentCellValue = StringBuilder()
            var inValue = false
            var inInlineStr = false

            while (eventType != XmlPullParser.END_DOCUMENT) {
                when (eventType) {
                    XmlPullParser.START_TAG -> {
                        when (parser.name) {
                            "row" -> {
                                currentRowMap = mutableMapOf()
                            }
                            "c" -> {
                                val cellRef = parser.getAttributeValue(null, "r") ?: ""
                                currentCellCol = columnRefToIndex(cellRef)
                                currentCellType = parser.getAttributeValue(null, "t") ?: ""
                                currentCellValue = StringBuilder()
                            }
                            "v" -> {
                                inValue = true
                                val text = parser.nextText()
                                currentCellValue.append(text)
                            }
                            "is" -> {
                                inInlineStr = true
                            }
                            "t" -> {
                                if (inInlineStr) {
                                    val text = parser.nextText()
                                    currentCellValue.append(text)
                                }
                            }
                        }
                    }
                    XmlPullParser.END_TAG -> {
                        when (parser.name) {
                            "c" -> {
                                val rawVal = currentCellValue.toString().trim()
                                val formatted = formatCellValue(rawVal, currentCellType, sharedStrings)
                                if (formatted.isNotBlank()) {
                                    currentRowMap[currentCellCol] = formatted
                                }
                            }
                            "row" -> {
                                if (currentRowMap.isNotEmpty()) {
                                    rows.add(currentRowMap)
                                }
                            }
                        }
                    }
                }
                eventType = parser.next()
            }
        } catch (e: Exception) {
            // ignore
        }
        return rows
    }

    /**
     * Translates Excel column reference (e.g., "A1" -> 0, "B2" -> 1, "AA5" -> 26).
     */
    private fun columnRefToIndex(ref: String): Int {
        var col = 0
        for (ch in ref) {
            if (ch in 'A'..'Z') {
                col = col * 26 + (ch - 'A' + 1)
            } else if (ch in 'a'..'z') {
                col = col * 26 + (ch - 'a' + 1)
            } else {
                break
            }
        }
        return if (col > 0) col - 1 else 0
    }

    /**
     * Formats raw cell values (handles shared string lookup, removes trailing .0 for ints/phones).
     */
    private fun formatCellValue(
        raw: String,
        type: String,
        sharedStrings: List<String>
    ): String {
        if (raw.isBlank()) return ""

        if (type == "s") {
            val idx = raw.toIntOrNull()
            if (idx != null && idx in sharedStrings.indices) {
                return sharedStrings[idx].trim()
            }
            return raw
        }

        if (type == "b") {
            return if (raw == "1") "TRUE" else "FALSE"
        }

        // Numeric or General formatting
        return cleanNumericString(raw)
    }

    /**
     * Cleans raw numeric values (e.g. 9810446529.0 -> 9810446529, 345.0 -> 345).
     */
    fun cleanNumericString(str: String): String {
        val trimmed = str.trim()
        if (trimmed.isEmpty()) return ""

        // Check if scientific notation (e.g. 9.81045E+09)
        if (trimmed.contains("E", ignoreCase = true) || trimmed.contains("e")) {
            try {
                val bd = BigDecimal(trimmed)
                return bd.toPlainString().substringBefore(".")
            } catch (e: Exception) {
                // fall through
            }
        }

        // Check if integer represented as float (e.g., "345.0" -> "345")
        if (trimmed.endsWith(".0")) {
            return trimmed.removeSuffix(".0")
        }

        // If it's a double that equals its long value
        val doubleVal = trimmed.toDoubleOrNull()
        if (doubleVal != null && doubleVal % 1.0 == 0.0) {
            return doubleVal.toLong().toString()
        }

        return trimmed
    }

    /**
     * Maps extracted sheet rows into structured records and previews.
     * Supports:
     * 1) Repeated column blocks (e.g., Block 1: cols 0..5, Block 2: cols 6..11, Block 3: cols 12..17)
     * 2) Flat tabular structures in any arbitrary column sequence
     */
    private fun extractRecordsFromSheetRows(
        rawRows: List<Map<Int, String>>,
        startLineIndex: Int
    ): Pair<List<VehicleRecord>, List<ParsedRecordPreview>> {
        val records = mutableListOf<VehicleRecord>()
        val previews = mutableListOf<ParsedRecordPreview>()

        if (rawRows.isEmpty()) return Pair(records, previews)

        // Inspect header row if present
        val firstRow = rawRows.first()
        val maxCol = rawRows.maxOfOrNull { it.keys.maxOrNull() ?: 0 } ?: 0

        // Check if wide multi-column layout (DNHA ACADEMY style with multiple column groups)
        val isWideMultiGroup = maxCol >= 8

        var currentLineIndex = startLineIndex

        // Determine if first row is a header
        val firstRowValues = firstRow.values.joinToString(" ").lowercase()
        val hasHeader = firstRowValues.contains("page") ||
                firstRowValues.contains("veh") ||
                firstRowValues.contains("member") ||
                firstRowValues.contains("name") ||
                firstRowValues.contains("s.no") ||
                firstRowValues.contains("contact") ||
                firstRowValues.contains("dept")

        val dataRows = if (hasHeader) rawRows.drop(1) else rawRows

        if (isWideMultiGroup) {
            val groupWidth = 6

            for (row in dataRows) {
                var groupStart = 0
                while (groupStart <= maxCol) {
                    val groupTokens = (groupStart until (groupStart + groupWidth)).mapNotNull { colIdx ->
                        row[colIdx]?.takeIf { it.isNotBlank() }
                    }

                    if (groupTokens.isNotEmpty()) {
                        val (record, preview) = SmartRecordExtractor.extractSmartRecord(
                            rawTokens = groupTokens,
                            defaultPage = row[0]?.toIntOrNull() ?: 1,
                            lineIndex = currentLineIndex++
                        )

                        if (record != null) {
                            records.add(record)
                        }
                        previews.add(preview)
                    }
                    groupStart += groupWidth
                }
            }
        } else {
            // Standard single-table structure with any arbitrary column order
            var currentPage = 1
            for (row in dataRows) {
                val sortedCols = row.keys.sorted()
                val rowTokens = sortedCols.mapNotNull { colIdx -> row[colIdx]?.takeIf { it.isNotBlank() } }

                if (rowTokens.isNotEmpty()) {
                    val firstInt = rowTokens.firstOrNull()?.toIntOrNull()
                    if (firstInt != null && firstInt in 1..250 && sortedCols.firstOrNull() == 0) {
                        currentPage = firstInt
                    }

                    val (record, preview) = SmartRecordExtractor.extractSmartRecord(
                        rawTokens = rowTokens,
                        defaultPage = currentPage,
                        lineIndex = currentLineIndex++
                    )

                    if (record != null) {
                        records.add(record)
                    }
                    previews.add(preview)
                }
            }
        }

        return Pair(records, previews)
    }
}
