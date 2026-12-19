package com.example.data.util

import com.example.data.model.VehicleRecord
import com.example.data.repository.ParsedRecordPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class FileParsingResult(
    val fileType: String,
    val records: List<VehicleRecord>,
    val previewRows: List<ParsedRecordPreview>,
    val totalFound: Int,
    val emptyRowsSkipped: Int = 0,
    val validationReport: ImportValidationReport? = null,
    val errorMessage: String? = null
)

object FileParserManager {

    suspend fun parseFile(
        fileName: String,
        bytes: ByteArray
    ): FileParsingResult = withContext(Dispatchers.IO) {
        val lowerName = fileName.lowercase()

        // 1. Sniff Magic bytes or extension
        val isZipXlsx = (bytes.size >= 4 && bytes[0] == 0x50.toByte() && bytes[1] == 0x4B.toByte()) ||
            lowerName.endsWith(".xlsx") || lowerName.endsWith(".xls")

        val isPdf = (bytes.size >= 4 && bytes[0] == 0x25.toByte() && bytes[1] == 0x50.toByte() && bytes[2] == 0x44.toByte() && bytes[3] == 0x46.toByte()) ||
            lowerName.endsWith(".pdf")

        when {
            isZipXlsx -> {
                val result = ExcelRegisterParser.parseXlsx(bytes)
                if (result.errorMessage != null && result.records.isEmpty()) {
                    FileParsingResult(
                        fileType = "Excel (.xlsx)",
                        records = emptyList(),
                        previewRows = emptyList(),
                        totalFound = 0,
                        errorMessage = result.errorMessage
                    )
                } else {
                    val annotated = result.records.map {
                        MasterDatasetValidator.annotateReviewFlags(it.copy(sourceFileName = fileName))
                    }
                    val report = MasterDatasetValidator.validateStagingDataset(
                        records = annotated,
                        sourceFileName = fileName
                    )
                    FileParsingResult(
                        fileType = "Excel (.xlsx)",
                        records = annotated,
                        previewRows = result.previewRows,
                        totalFound = annotated.size,
                        validationReport = report
                    )
                }
            }

            isPdf -> {
                val result = PdfRegisterParser.parsePdf(bytes, sourceFileName = fileName)
                if (result.errorMessage != null && result.records.isEmpty()) {
                    FileParsingResult(
                        fileType = "PDF Document (.pdf)",
                        records = emptyList(),
                        previewRows = emptyList(),
                        totalFound = 0,
                        errorMessage = result.errorMessage
                    )
                } else {
                    FileParsingResult(
                        fileType = "PDF Document (.pdf)",
                        records = result.records,
                        previewRows = result.previewRows,
                        totalFound = result.records.size,
                        emptyRowsSkipped = result.emptyRowsSkipped,
                        validationReport = result.validationReport
                    )
                }
            }

            else -> {
                val text = try {
                    String(bytes, Charsets.UTF_8)
                } catch (e: Exception) {
                    String(bytes, Charsets.ISO_8859_1)
                }

                val (records, previews) = parseCsvOrText(text, sourceFileName = fileName)
                val report = MasterDatasetValidator.validateStagingDataset(
                    records = records,
                    sourceFileName = fileName
                )
                FileParsingResult(
                    fileType = if (lowerName.endsWith(".csv")) "CSV" else if (lowerName.endsWith(".tsv")) "TSV" else "Plain Text",
                    records = records,
                    previewRows = previews,
                    totalFound = records.size,
                    validationReport = report
                )
            }
        }
    }

    /**
     * Smart Delimited / CSV / TSV / Text parser using SmartRecordExtractor
     */
    fun parseCsvOrText(
        text: String,
        sourceFileName: String = "Pasted_Data.txt"
    ): Pair<List<VehicleRecord>, List<ParsedRecordPreview>> {
        val lines = text.lines().map { it.trim() }.filter { it.isNotBlank() }
        val records = mutableListOf<VehicleRecord>()
        val previews = mutableListOf<ParsedRecordPreview>()
        var lineIndex = 1
        var currentPage = 1

        for (line in lines) {
            if (line.startsWith("Page", ignoreCase = true) && line.contains("Veh", ignoreCase = true) ||
                line.startsWith("S.No", ignoreCase = true) ||
                line.startsWith("SN", ignoreCase = true)
            ) {
                continue
            }

            val tokens = splitDelimitedLine(line).filter { it.isNotBlank() }
            if (tokens.isEmpty()) continue

            val firstInt = tokens.firstOrNull()?.toIntOrNull()
            if (firstInt != null && firstInt in 1..250) {
                currentPage = firstInt
            }

            val (record, preview) = SmartRecordExtractor.extractSmartRecord(
                rawTokens = tokens,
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

        return Pair(records, previews)
    }

    private fun splitDelimitedLine(line: String): List<String> {
        val delimiter = when {
            line.contains(",") -> ','
            line.contains("\t") -> '\t'
            line.contains("|") -> '|'
            line.contains(";") -> ';'
            else -> ' '
        }

        if (delimiter == ' ') {
            return line.split("\\s{2,}".toRegex()).map { it.trim() }
        }

        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var inQuotes = false

        for (ch in line) {
            when (ch) {
                '"' -> inQuotes = !inQuotes
                delimiter -> {
                    if (inQuotes) {
                        current.append(ch)
                    } else {
                        tokens.add(current.toString().trim().trim('"', '\''))
                        current.clear()
                    }
                }
                else -> current.append(ch)
            }
        }
        tokens.add(current.toString().trim().trim('"', '\''))
        return tokens
    }
}
