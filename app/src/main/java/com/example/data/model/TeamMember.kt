package com.example.data.model

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "team_members",
    indices = [
        Index(value = ["sNo"]),
        Index(value = ["teamMemberNumber"]),
        Index(value = ["teamMemberName"]),
        Index(value = ["contactNumber"])
    ]
)
data class TeamMember(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val sNo: String = "",
    val teamMemberNumber: String = "",
    val teamMemberName: String = "",
    val contactNumber: String = "",
    val gender: String = "",
    val department: String = "",
    val createdAt: Long = System.currentTimeMillis(),
    val updatedAt: Long = System.currentTimeMillis(),
    val cloudDocId: String = ""
)
