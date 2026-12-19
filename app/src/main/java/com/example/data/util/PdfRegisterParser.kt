package com.example.data.util

import com.example.data.local.InitialDataSeeder
import com.example.data.model.VehicleRecord
import com.example.data.repository.ParsedRecordPreview
import java.io.ByteArrayOutputStream
import java.util.zip.Inflater
import kotlin.math.abs

/**
 * Robust, zero-external-dependency PDF text extractor and register parser for Android.
 *
 * Supports:
 * 1. Exact coordinate-based 6-block parallel table extraction (DNHA ACADEMY TMS VEH VIKAS PDF format)
 *    preserving all 6 blocks (Group 1 VEH 1/2/3 & Group 2 VEH 1/2/3), exact cell boundaries,
 *    leading zeros, slash/backslash separators, special suffixes, NA/#N/A, and blank cells.
 * 2. Fallback line-by-line register extraction for standard single-column PDFs.
 */
object PdfRegisterParser {

    data class PdfParseResult(
        val records: List<VehicleRecord>,
        val previewRows: List<ParsedRecordPreview>,
        val extractedRawLines: List<String>,
        val emptyRowsSkipped: Int = 0,
        val validationReport: ImportValidationReport? = null,
        val errorMessage: String? = null
    )

    private data class PositionedText(
        val x: Double,
        val y: Double,
        val text: String
    )

    private data class BlockSpec(
        val blockNumber: Int,
        val category: String,
        val colBounds: List<Double> // 7 X-boundaries for the 6 columns
    )

    fun parsePdf(bytes: ByteArray, sourceFileName: String = "Uploaded.pdf"): PdfParseResult {
        try {
            val streams = extractDecompressedStreams(bytes)
            if (streams.isEmpty()) {
                return PdfParseResult(
                    records = emptyList(),
                    previewRows = emptyList(),
                    extractedRawLines = emptyList(),
                    errorMessage = "No readable PDF content streams found."
                )
            }

            // 1. Attempt exact coordinate-based multi-block table extraction first
            val multiBlockAttempt = tryParseMultiBlockRegister(streams, sourceFileName)
            if (multiBlockAttempt != null) {
                return multiBlockAttempt
            }

            // 2. Fallback to standard sequential BT...ET text extraction
            val fullText = StringBuilder()
            for (streamContent in streams) {
                val extracted = extractTextOperators(streamContent)
                if (extracted.isNotBlank()) {
                    fullText.append(extracted).append("\n")
                }
            }

            val textBlocks = fullText.toString()
            if (textBlocks.isBlank()) {
                return PdfParseResult(
                    records = emptyList(),
                    previewRows = emptyList(),
                    extractedRawLines = emptyList(),
                    errorMessage = "No readable text content found in PDF"
                )
            }

            val lines = textBlocks.lines().map { it.trim() }.filter { it.isNotBlank() }
            val (records, previews) = parseRegisterLines(lines, sourceFileName)
            val report = MasterDatasetValidator.validateStagingDataset(
                records = records,
                sourceFileName = sourceFileName,
                emptyRowsSkipped = 0
            )

            return PdfParseResult(
                records = records,
                previewRows = previews,
                extractedRawLines = lines,
                validationReport = report
            )
        } catch (e: Exception) {
            return PdfParseResult(
                records = emptyList(),
                previewRows = emptyList(),
                extractedRawLines = emptyList(),
                errorMessage = "Failed to parse PDF: ${e.message}"
            )
        }
    }

    /**
     * Detects and parses DNHA ACADEMY 6-block parallel tabular PDFs using exact PDF vertical
     * gridlines and `Tm` text positioning coordinates.
     */
    private fun tryParseMultiBlockRegister(
        streams: List<String>,
        sourceFileName: String
    ): PdfParseResult? {
        for (stream in streams) {
            if (!stream.contains("BT") || !stream.contains("Tm")) continue

            val items = extractPositionedText(stream)
            if (items.size < 50) continue

            // Detect VEH 1 / VEH 2 / VEH 3 headers on the top header band
            val maxY = items.maxOf { it.y }
            val headerItems = items.filter { it.y >= maxY - 4.5 }
            val vehHeaders = headerItems
                .filter { Regex("""^VEH\s*[123]$""", RegexOption.IGNORE_CASE).matches(it.text.trim()) }
                .sortedBy { it.x }

            if (vehHeaders.size < 3) continue

            // Extract vertical gridlines from rectangle drawing operators: `x y w h re`
            val rectRegex = Regex("""([\d.\-]+)\s+([\d.\-]+)\s+([\d.\-]+)\s+([\d.\-]+)\s+re""")
            val vlines = rectRegex.findAll(stream)
                .mapNotNull { m ->
                    val x = m.groupValues[1].toDoubleOrNull() ?: return@mapNotNull null
                    val w = m.groupValues[3].toDoubleOrNull() ?: return@mapNotNull null
                    val h = m.groupValues[4].toDoubleOrNull() ?: return@mapNotNull null
                    if (abs(w) < 2.0 && abs(h) > 50.0) Math.round(x * 100.0) / 100.0 else null
                }
                .distinct()
                .sorted()
                .toList()

            val blockSpecs = buildBlockSpecs(vehHeaders, vlines) ?: continue

            val headerBottomY = headerItems.minOf { it.y } - 0.8
            val footerItems = items.filter {
                it.text.contains("Create By", ignoreCase = true) ||
                    (it.text.contains("VIKAS", ignoreCase = true) && it.y < headerBottomY - 100.0 && it.y < items.minOf { item -> item.y } + 8.0)
            }
            val footerTopY = footerItems.maxOfOrNull { it.y + 2.0 } ?: 0.0

            val dataItems = items.filter { it.y < headerBottomY && it.y > footerTopY }
            if (dataItems.isEmpty()) continue

            // Cluster row Y-coordinates within 1.5pt tolerance
            val sortedYs = dataItems.map { Math.round(it.y * 100.0) / 100.0 }.distinct().sortedDescending()
            val rowClusters = mutableListOf<MutableList<Double>>()
            for (y in sortedYs) {
                if (rowClusters.isEmpty() || abs(rowClusters.last().last() - y) > 1.5) {
                    rowClusters.add(mutableListOf(y))
                } else {
                    rowClusters.last().add(y)
                }
            }
            val rowCenters = rowClusters.map { it.average() }

            // Assign every text item to its exact (blockNumber, rowIndex, colIndex)
            val grid = mutableMapOf<Pair<Int, Int>, MutableMap<Int, MutableList<PositionedText>>>()
            for (item in dataItems) {
                val rowIndex = rowCenters.indices.minByOrNull { abs(rowCenters[it] - item.y) } ?: continue
                if (abs(rowCenters[rowIndex] - item.y) > 1.8) continue

                val assignment = findBlockAndColumn(item.x, blockSpecs) ?: continue
                val (blockNum, colIndex) = assignment
                val rowCols = grid.getOrPut(blockNum to rowIndex) { mutableMapOf() }
                rowCols.getOrPut(colIndex) { mutableListOf() }.add(item)
            }

            val rawRecords = mutableListOf<VehicleRecord>()
            var emptyPageOnlySkipped = 0

            for (spec in blockSpecs) {
                for (rowIndex in rowCenters.indices) {
                    val cols = grid[spec.blockNumber to rowIndex] ?: continue
                    fun cellText(colIdx: Int): String {
                        val list = cols[colIdx] ?: return ""
                        return list
                            .sortedWith(compareByDescending<PositionedText> { Math.round(it.y * 10.0) }.thenBy { it.x })
                            .joinToString(" ") { it.text }
                            .trim()
                    }

                    val pageStr = cellText(0)
                    val veh = cellText(1)
                    val emp = cellText(2)
                    val name = cellText(3)
                    val contact = cellText(4)
                    val dept = cellText(5)

                    if (veh.isBlank() && emp.isBlank() && name.isBlank() && contact.isBlank() && dept.isBlank()) {
                        if (pageStr.isNotBlank()) emptyPageOnlySkipped++
                        continue
                    }

                    val pageNum = pageStr.toIntOrNull() ?: (rowIndex + 1)
                    val baseRecord = InitialDataSeeder.createRecord(
                        page = pageNum,
                        veh = veh,
                        memberNo = emp,
                        memberName = name,
                        contact = contact,
                        dept = dept,
                        vehicleCategory = spec.category,
                        sourceBlock = spec.blockNumber,
                        sourceFileName = sourceFileName
                    )
                    rawRecords.add(MasterDatasetValidator.annotateReviewFlags(baseRecord))
                }
            }

            if (rawRecords.isEmpty()) continue

            val sortedRecords = rawRecords.sortedWith(
                compareBy<VehicleRecord>({ it.pageNumber }, { it.vehicleCategory }, { it.sourceBlock })
            )

            val previews = sortedRecords.mapIndexed { idx, rec ->
                ParsedRecordPreview(
                    lineIndex = idx + 1,
                    pageNumber = rec.pageNumber,
                    rawVehicleNumber = rec.rawVehicleNumber,
                    teamMemberNumber = rec.teamMemberNumber,
                    teamMemberName = rec.teamMemberName,
                    mobileNumber = rec.mobileNumber,
                    department = rec.department,
                    isValid = rec.rawVehicleNumber.isNotBlank(),
                    validationMessage = if (rec.needsReview) "Review: ${rec.reviewNotes}" else "Validated",
                    vehicleCategory = rec.vehicleCategory,
                    sourceBlock = rec.sourceBlock,
                    needsReview = rec.needsReview
                )
            }

            val report = MasterDatasetValidator.validateStagingDataset(
                records = sortedRecords,
                sourceFileName = sourceFileName,
                emptyRowsSkipped = emptyPageOnlySkipped
            )

            return PdfParseResult(
                records = sortedRecords,
                previewRows = previews,
                extractedRawLines = sortedRecords.map {
                    "P${it.pageNumber} [${it.vehicleCategory}/B${it.sourceBlock}] ${it.rawVehicleNumber} | ${it.teamMemberNumber} | ${it.teamMemberName} | ${it.mobileNumber} | ${it.department}"
                },
                emptyRowsSkipped = emptyPageOnlySkipped,
                validationReport = report
            )
        }
        return null
    }

    /**
     * Maps each detected VEH header to its exact vertical column boundaries (up to 7 boundaries / 6 columns,
     * and safely handles a trailing right-edge-cropped block with 2..5 columns).
     */
    private fun buildBlockSpecs(
        vehHeaders: List<PositionedText>,
        vlines: List<Double>
    ): List<BlockSpec>? {
        if (vlines.size < 7) return null

        // Cluster very close vertical gridlines (within 1.5pt)
        val clustered = mutableListOf<Double>()
        for (x in vlines) {
            if (clustered.isEmpty() || x - clustered.last() > 1.5) {
                clustered.add(x)
            }
        }

        val specs = mutableListOf<BlockSpec>()
        for ((index, header) in vehHeaders.withIndex()) {
            // Find the vertical line immediately to the left of this VEH header (boundary between Page col and VEH col)
            val vehLeftIdx = clustered.indexOfLast { it <= header.x }
            if (vehLeftIdx < 1 || vehLeftIdx + 1 >= clustered.size) continue

            val pageColIdx = vehLeftIdx - 1
            var endIdx = minOf(pageColIdx + 6, clustered.size - 1)
            if (index + 1 < vehHeaders.size) {
                val nextVehLeftIdx = clustered.indexOfLast { it <= vehHeaders[index + 1].x }
                if (nextVehLeftIdx > pageColIdx) {
                    endIdx = minOf(endIdx, nextVehLeftIdx - 1)
                }
            }
            if (endIdx - pageColIdx < 2) continue

            val bounds = clustered.subList(pageColIdx, endIdx + 1)
            val normalizedCat = header.text.trim().uppercase().replace(Regex("\\s+"), " ")
            specs.add(
                BlockSpec(
                    blockNumber = index + 1,
                    category = normalizedCat,
                    colBounds = bounds
                )
            )
        }
        return if (specs.size == vehHeaders.size) specs else null
    }

    private fun findBlockAndColumn(x: Double, specs: List<BlockSpec>): Pair<Int, Int>? {
        for (spec in specs) {
            val xs = spec.colBounds
            val numCols = xs.size - 1
            if (numCols <= 0) continue
            if (x >= xs.first() - 0.8 && x <= xs.last() + 0.8) {
                for (c in 0 until numCols) {
                    if (x >= xs[c] - 0.8 && x < xs[c + 1] + 0.05) {
                        return spec.blockNumber to c
                    }
                }
                return spec.blockNumber to (numCols - 1)
            }
        }
        return null
    }

    private fun extractPositionedText(stream: String): List<PositionedText> {
        val result = mutableListOf<PositionedText>()
        val btRegex = Regex("""BT(.*?)ET""", RegexOption.DOT_MATCHES_ALL)
        val tmRegex = Regex("""([\d.\-]+)\s+([\d.\-]+)\s+([\d.\-]+)\s+([\d.\-]+)\s+([\d.\-]+)\s+([\d.\-]+)\s+Tm""")

        for (match in btRegex.findAll(stream)) {
            val bt = match.groupValues[1]
            val tmMatch = tmRegex.find(bt) ?: continue
            val x = tmMatch.groupValues[5].toDoubleOrNull() ?: continue
            val y = tmMatch.groupValues[6].toDoubleOrNull() ?: continue
            val text = extractPdfTextFromBlock(bt).trim()
            if (text.isNotEmpty()) {
                result.add(PositionedText(x, y, text))
            }
        }
        return result
    }

    private fun extractPdfTextFromBlock(bt: String): String {
        val sb = StringBuilder()
        val opRegex = Regex("""\[(.*?)]\s*TJ|\((.*?)\)\s*Tj""", RegexOption.DOT_MATCHES_ALL)
        for (match in opRegex.findAll(bt)) {
            val arrayPart = match.groups[1]?.value
            val singlePart = match.groups[2]?.value
            if (arrayPart != null) {
                var i = 0
                while (i < arrayPart.length) {
                    if (arrayPart[i] == '(') {
                        i++
                        val token = StringBuilder()
                        while (i < arrayPart.length) {
                            val ch = arrayPart[i]
                            if (ch == '\\' && i + 1 < arrayPart.length) {
                                token.append(ch).append(arrayPart[i + 1])
                                i += 2
                            } else if (ch == ')') {
                                i++
                                break
                            } else {
                                token.append(ch)
                                i++
                            }
                        }
                        sb.append(unescapePdfString(token.toString()))
                    } else {
                        i++
                    }
                }
            } else if (singlePart != null) {
                sb.append(unescapePdfString(singlePart))
            }
        }
        return sb.toString()
    }

    /**
     * Extracts and decompresses all PDF stream payloads.
     */
    private fun extractDecompressedStreams(bytes: ByteArray): List<String> {
        val streams = mutableListOf<String>()
        var pos = 0
        val len = bytes.size
        val streamMarker = "stream".toByteArray(Charsets.US_ASCII)
        val endStreamMarker = "endstream".toByteArray(Charsets.US_ASCII)

        while (pos < len) {
            val streamStart = findSequence(bytes, streamMarker, pos)
            if (streamStart == -1) break

            var contentStart = streamStart + 6
            if (contentStart < len && bytes[contentStart] == '\r'.code.toByte()) contentStart++
            if (contentStart < len && bytes[contentStart] == '\n'.code.toByte()) contentStart++

            val streamEnd = findSequence(bytes, endStreamMarker, contentStart)
            if (streamEnd == -1) break

            val streamBytes = bytes.copyOfRange(contentStart, streamEnd)
            val decompressed = tryDecompressFlate(streamBytes)
            val streamContent = if (decompressed != null) {
                String(decompressed, Charsets.ISO_8859_1)
            } else {
                String(streamBytes, Charsets.ISO_8859_1)
            }
            streams.add(streamContent)
            pos = streamEnd + 9
        }
        return streams
    }

    private fun findSequence(source: ByteArray, target: ByteArray, start: Int): Int {
        for (i in start..(source.size - target.size)) {
            var match = true
            for (j in target.indices) {
                if (source[i + j] != target[j]) {
                    match = false
                    break
                }
            }
            if (match) return i
        }
        return -1
    }

    private fun tryDecompressFlate(bytes: ByteArray): ByteArray? {
        val maxDecompressedBytes = 20 * 1024 * 1024
        fun inflateWithNowrap(nowrap: Boolean): ByteArray? {
            val inflater = Inflater(nowrap)
            return try {
                inflater.setInput(bytes)
                val out = ByteArrayOutputStream()
                val buffer = ByteArray(4096)
                var total = 0
                while (!inflater.finished()) {
                    val count = inflater.inflate(buffer)
                    if (count == 0) {
                        if (inflater.needsInput() || inflater.needsDictionary()) break
                    }
                    total += count
                    if (total > maxDecompressedBytes) {
                        return null
                    }
                    out.write(buffer, 0, count)
                }
                val result = out.toByteArray()
                if (result.isNotEmpty()) result else null
            } catch (_: Exception) {
                null
            } finally {
                inflater.end()
            }
        }
        return inflateWithNowrap(false) ?: inflateWithNowrap(true)
    }

    private fun extractTextOperators(stream: String): String {
        val result = StringBuilder()
        var inBt = false
        val lines = stream.lines()

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed == "BT") {
                inBt = true
                continue
            }
            if (trimmed == "ET") {
                inBt = false
                result.append("\n")
                continue
            }

            if (inBt || trimmed.contains("Tj") || trimmed.contains("TJ") || trimmed.contains("'")) {
                val tjRegex = Regex("""\((.*?)\)\s*Tj""")
                for (match in tjRegex.findAll(trimmed)) {
                    result.append(unescapePdfString(match.groupValues[1])).append(" ")
                }

                val arrayRegex = Regex("""\[(.*?)]\s*TJ""")
                for (match in arrayRegex.findAll(trimmed)) {
                    val arrayContent = match.groupValues[1]
                    val subRegex = Regex("""\((.*?)\)""")
                    for (sub in subRegex.findAll(arrayContent)) {
                        result.append(unescapePdfString(sub.groupValues[1]))
                    }
                    result.append(" ")
                }

                val hexRegex = Regex("""<([0-9a-fA-F]+)>\s*Tj""")
                for (match in hexRegex.findAll(trimmed)) {
                    result.append(decodeHex(match.groupValues[1])).append(" ")
                }

                if (trimmed.endsWith("T*") || trimmed.endsWith("Td") || trimmed.endsWith("TD") || trimmed.endsWith("'")) {
                    result.append("\n")
                }
            }
        }

        return result.toString()
    }

    private fun unescapePdfString(s: String): String {
        val out = StringBuilder(s.length)
        var i = 0
        while (i < s.length) {
            if (s[i] == '\\' && i + 1 < s.length) {
                when (val next = s[i + 1]) {
                    'n' -> out.append('\n')
                    'r' -> out.append('\r')
                    't' -> out.append('\t')
                    'b' -> out.append('\b')
                    'f' -> out.append('\u000C')
                    '(', ')', '\\' -> out.append(next)
                    else -> out.append(next)
                }
                i += 2
            } else {
                out.append(s[i])
                i++
            }
        }
        return out.toString()
    }

    private fun decodeHex(hex: String): String {
        return try {
            val sb = StringBuilder()
            var i = 0
            while (i < hex.length - 1) {
                val byteVal = hex.substring(i, i + 2).toInt(16)
                sb.append(byteVal.toChar())
                i += 2
            }
            sb.toString()
        } catch (e: Exception) {
            ""
        }
    }

    private fun parseRegisterLines(
        lines: List<String>,
        sourceFileName: String
    ): Pair<List<VehicleRecord>, List<ParsedRecordPreview>> {
        val records = mutableListOf<VehicleRecord>()
        val previews = mutableListOf<ParsedRecordPreview>()
        var lineIndex = 1
        var currentPage = 1

        for (rawLine in lines) {
            val trimmed = rawLine.trim()
            if (trimmed.isBlank()) continue

            val pageMatch = Regex("""(?:Page|PAGE)\s*[:\-\s]?\s*(\d+)""").find(trimmed)
            if (pageMatch != null && trimmed.length < 20) {
                currentPage = pageMatch.groupValues[1].toIntOrNull() ?: currentPage
                continue
            }

            if (trimmed.startsWith("Page", ignoreCase = true) && trimmed.contains("Veh", ignoreCase = true)) {
                continue
            }

            val tokens = when {
                trimmed.contains(",") -> trimmed.split(",").map { it.trim() }
                trimmed.contains("\t") -> trimmed.split("\t").map { it.trim() }
                trimmed.contains("|") -> trimmed.split("|").map { it.trim() }
                trimmed.contains(";") -> trimmed.split(";").map { it.trim() }
                else -> trimmed.split("\\s{2,}".toRegex()).map { it.trim() }
            }.filter { it.isNotBlank() }

            if (tokens.isNotEmpty()) {
                val effectiveTokens = if (tokens.size == 1 && trimmed.contains(" ")) {
                    trimmed.split("\\s+".toRegex())
                } else {
                    tokens
                }

                val (record, preview) = SmartRecordExtractor.extractSmartRecord(
                    rawTokens = effectiveTokens,
                    defaultPage = currentPage,
                    lineIndex = lineIndex++
                )

                if (record != null) {
                    records.add(
                        MasterDatasetValidator.annotateReviewFlags(
                            record.copy(sourceFileName = sourceFileName)
                        )
                    )
                }
                previews.add(preview)
            }
        }

        return Pair(records, previews)
    }
}
