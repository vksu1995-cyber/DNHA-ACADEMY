package com.example.data.model

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "user_accounts")
data class UserAccount(
    @PrimaryKey
    val userId: String, // e.g. "Denso", "Admin"
    val role: String,   // "USER" or "ADMIN"
    val passwordHash: String,
    val showName: Boolean = false,        // Permission to view Team Member Name
    val showMemberNo: Boolean = false,    // Permission to view Employee / Member Number
    val showMobile: Boolean = false,      // Permission to view Mobile Number & Call action
    val showDepartment: Boolean = false,  // Permission to view Department
    val showBusRoute: Boolean = false,    // Permission for Normal User to access Bus Route feature
    val showTransportHelpDesk: Boolean = false, // Permission for Normal User to access Transport Help Desk
    val showAiAssistant: Boolean = false, // Permission for Normal User to access AI Assistant
    val showHamburgerMenu: Boolean = false, // Permission for Normal User to access Hamburger Drawer Menu
    val showAllTeamMembers: Boolean = false, // Permission for Normal User to access All Team Members feature
    val showHelpMenu: Boolean = false, // Permission for Normal User to access Help Menu
    val hasAllDetailsPermission: Boolean = false, // Master/Quick indicator
    val displayName: String = "",
    val lastLoginAt: Long = 0L
)
