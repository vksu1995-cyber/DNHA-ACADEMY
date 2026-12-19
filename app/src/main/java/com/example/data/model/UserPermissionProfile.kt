package com.example.data.model

import androidx.annotation.Keep
import com.google.firebase.firestore.IgnoreExtraProperties

@Keep
@IgnoreExtraProperties
data class ModuleAccess(
    val view: Boolean = false,
    val search: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class SimpleModuleAccess(
    val view: Boolean = false
)

@Keep
@IgnoreExtraProperties
data class UserPermissionModules(
    val vehicleSearch: ModuleAccess = ModuleAccess(view = true, search = true),
    val busRoutes: ModuleAccess = ModuleAccess(view = false, search = false),
    val helpDesk: SimpleModuleAccess = SimpleModuleAccess(view = false),
    val aiAssistant: SimpleModuleAccess = SimpleModuleAccess(view = false),
    val teamMembers: ModuleAccess = ModuleAccess(view = false, search = false)
)

/**
 * Per-UID authorization record stored in Firestore `/userPermissions/{uid}`.
 *
 * Security invariants:
 * - Default-deny for every restricted module (Bus Routes, Help Desk, AI Assistant, All Team Members).
 * - Vehicle Search (`view = true, search = true`) remains enabled for authenticated normal users.
 * - Never stores passwords or authentication credentials.
 * - Updates are strictly restricted to verified Administrators via Firestore Security Rules.
 */
@Keep
@IgnoreExtraProperties
data class UserPermissionProfile(
    val uid: String = "",
    val displayName: String = "",
    val email: String = "",
    val phoneNumber: String = "",
    val role: String = "USER",
    val accountStatus: String = "ACTIVE",
    val modules: UserPermissionModules = UserPermissionModules(),
    val showName: Boolean = false,
    val showMemberNo: Boolean = false,
    val showMobile: Boolean = false,
    val showDepartment: Boolean = false,
    val showHelpMenu: Boolean = true,
    val updatedBy: String = "",
    val updatedAtMillis: Long = 0L
) {
    val isAdmin: Boolean
        get() = role == "ADMIN"

    val isActive: Boolean
        get() = accountStatus != "DISABLED"

    val canViewBusRoutes: Boolean
        get() = isAdmin || (isActive && modules.busRoutes.view)

    val canViewHelpDesk: Boolean
        get() = isAdmin || (isActive && modules.helpDesk.view)

    val canViewAiAssistant: Boolean
        get() = isAdmin || (isActive && modules.aiAssistant.view)

    val canViewTeamMembers: Boolean
        get() = isAdmin || (isActive && modules.teamMembers.view)

    val hasAnyDetailColumn: Boolean
        get() = isAdmin || showName || showMemberNo || showMobile || showDepartment

    /**
     * Converts this per-UID cloud permission record into a UI-ready UserAccount projection
     * while preserving the real authenticated display name (never hardcoded "Denso").
     */
    fun toUserAccountProjection(): UserAccount {
        val resolvedName = displayName.trim().ifBlank {
            if (isAdmin) "Administrator" else "Verified User"
        }
        return UserAccount(
            userId = uid,
            role = if (isAdmin) "ADMIN" else "USER",
            passwordHash = "",
            showName = isAdmin || showName,
            showMemberNo = isAdmin || showMemberNo,
            showMobile = isAdmin || showMobile,
            showDepartment = isAdmin || showDepartment,
            showBusRoute = canViewBusRoutes,
            showTransportHelpDesk = canViewHelpDesk,
            showAiAssistant = canViewAiAssistant,
            showHamburgerMenu = true,
            showAllTeamMembers = canViewTeamMembers,
            showHelpMenu = true,
            hasAllDetailsPermission = isAdmin || (showName && showMemberNo && showMobile && showDepartment),
            displayName = resolvedName
        )
    }

    companion object {
        fun defaultForUser(
            uid: String,
            displayName: String,
            email: String = "",
            phoneNumber: String = "",
            isAdmin: Boolean = false
        ): UserPermissionProfile {
            val cleanName = displayName.trim().ifBlank {
                if (isAdmin) "Administrator" else "Verified User"
            }
            return UserPermissionProfile(
                uid = uid,
                displayName = cleanName,
                email = email.trim(),
                phoneNumber = phoneNumber.trim(),
                role = if (isAdmin) "ADMIN" else "USER",
                accountStatus = "ACTIVE",
                modules = UserPermissionModules(
                    vehicleSearch = ModuleAccess(view = true, search = true),
                    busRoutes = ModuleAccess(view = isAdmin, search = isAdmin),
                    helpDesk = SimpleModuleAccess(view = isAdmin),
                    aiAssistant = SimpleModuleAccess(view = isAdmin),
                    teamMembers = ModuleAccess(view = isAdmin, search = isAdmin)
                ),
                showName = isAdmin,
                showMemberNo = isAdmin,
                showMobile = isAdmin,
                showDepartment = isAdmin,
                showHelpMenu = true,
                updatedBy = uid
            )
        }
    }
}
