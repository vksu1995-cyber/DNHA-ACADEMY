package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "transport_help_desk")
data class TransportHelpDeskContact(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val companyName: String = "",
    val supervisorName: String = "",
    val supervisorMobile: String = "",
    val officeMobile: String = "",
    val officeInchargeName: String = "",
    val officeInchargeMobile: String = "",
    val additionalContactType: String = "",
    val additionalContactName: String = "",
    val additionalContactMobile: String = "",
    val notes: String = "",
    val sortOrder: Int = 0,
    val cloudDocId: String = ""
)
