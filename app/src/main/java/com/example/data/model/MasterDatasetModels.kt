package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

/**
 * Stores verified, restorable snapshots of the vehicle master dataset before any replacement.
 */
@Entity(tableName = "vehicle_backups")
data class VehicleDatasetBackup(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val createdAt: Long = System.currentTimeMillis(),
    val sourceLabel: String,
    val recordCount: Int,
    val payloadJson: String,
    val verifiedReadable: Boolean = true
)

/**
 * Audit trail of master dataset imports, replacements, and restorations.
 */
@Entity(tableName = "import_history")
data class DatasetImportHistory(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val importedAt: Long = System.currentTimeMillis(),
    val sourceFileName: String,
    val operationType: String, // "REPLACE", "APPEND", "RESTORE", "INITIAL_SEED"
    val totalExtracted: Int,
    val totalImported: Int,
    val verifiedCount: Int,
    val incompleteCount: Int,
    val duplicateCount: Int,
    val reviewRequiredCount: Int,
    val skippedCount: Int,
    val blockCountsSummary: String,
    val categoryCountsSummary: String,
    val pageCoverage: String,
    val backupId: Long? = null,
    val status: String = "COMPLETED", // "COMPLETED", "ROLLED_BACK", "FAILED"
    val notes: String = ""
)
