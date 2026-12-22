package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "vehicle_records",
    indices = [
        Index(value = ["normalizedVehicles"]),
        Index(value = ["pageNumber"]),
        Index(value = ["teamMemberNumber"]),
        Index(value = ["teamMemberName"])
    ]
)
data class VehicleRecord(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val pageNumber: Int,
    val rawVehicleNumber: String,
    val normalizedVehicles: String, // Comma-separated normalized numeric tokens, e.g. "6551,7964" or "0854"
    val teamMemberNumber: String,
    val teamMemberName: String,
    val mobileNumber: String,
    val department: String,
    val vehicleLabel: String = "", // e.g. "BIKE", "CAR", "V", "A", "M", "S", "W"
    val vehicleCategory: String = "", // "VEH 1", "VEH 2", "VEH 3"
    val sourceBlock: Int = 0, // 1..6 corresponding to the 6 parallel PDF blocks
    val needsReview: Boolean = false,
    val reviewNotes: String = "",
    val sourceFileName: String = "TMS VEH VIKAS 1.pdf",
    val createdAt: Long = System.currentTimeMillis(),
    val cloudDocId: String = ""
)
