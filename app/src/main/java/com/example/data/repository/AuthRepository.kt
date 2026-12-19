package com.example.data.repository

import com.example.data.cloud.CloudSyncManager
import com.example.data.local.InitialDataSeeder
import com.example.data.local.UserDao
import com.example.data.model.UserAccount
import com.example.data.model.UserPermissionProfile
import com.example.firebase.GoogleAuthManager
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.withContext

sealed class AuthResult {
    data class Success(val user: UserAccount, val isCloudAuthenticated: Boolean) : AuthResult()
    data class Error(val message: String) : AuthResult()
}

class AuthRepository(
    private val userDao: UserDao,
    private val cloudSyncManager: CloudSyncManager? = null
) {
    private val fallbackPermissionProfile = MutableStateFlow<UserPermissionProfile?>(null)
    private val fallbackPermissionsLoaded = MutableStateFlow(true)
    private val fallbackAllUserPermissions = MutableStateFlow<List<UserPermissionProfile>>(emptyList())

    val currentPermissionProfileFlow: StateFlow<UserPermissionProfile?>
        get() = cloudSyncManager?.currentPermissionProfile ?: fallbackPermissionProfile

    val permissionsLoadedFlow: StateFlow<Boolean>
        get() = cloudSyncManager?.permissionsLoaded ?: fallbackPermissionsLoaded

    val allUserPermissionsFlow: StateFlow<List<UserPermissionProfile>>
        get() = cloudSyncManager?.allUserPermissions ?: fallbackAllUserPermissions

    fun getAllUsersFlow(): Flow<List<UserAccount>> = userDao.getAllUsersFlow()

    fun getNormalUsersFlow(): Flow<List<UserAccount>> = userDao.getNormalUsersFlow()

    fun getUserFlow(userId: String): Flow<UserAccount?> = userDao.getUserByIdFlow(userId)

    /**
     * Resolves an authenticated Firebase session into a UID-scoped profile with strict
     * default-deny permissions, registers/reads the real Firestore profile name, and starts
     * UID-scoped real-time permission listeners.
     */
    suspend fun resolveFirebaseSession(firebaseUser: FirebaseUser): AuthResult = withContext(Dispatchers.IO) {
        try {
            ensureDefaultUsers()
            val uid = firebaseUser.uid
            val isBootstrappedAdmin = GoogleAuthManager.isVerifiedBootstrappedAdmin(firebaseUser)
            val isCloudAdmin = if (isBootstrappedAdmin) {
                true
            } else {
                cloudSyncManager?.checkIsCloudAdmin(uid) ?: false
            }

            val resolvedName = cloudSyncManager?.onUserAuthenticated(
                firebaseUser = firebaseUser,
                isAdmin = isCloudAdmin
            ) ?: firebaseUser.displayName?.trim()?.takeIf { it.isNotBlank() }
                ?: if (isCloudAdmin) "Administrator" else "Verified User"

            val liveProfile = cloudSyncManager?.currentPermissionProfile?.value
                ?.takeIf { it.uid == uid }
                ?: UserPermissionProfile.defaultForUser(
                    uid = uid,
                    displayName = resolvedName,
                    email = firebaseUser.email.orEmpty(),
                    phoneNumber = firebaseUser.phoneNumber.orEmpty(),
                    isAdmin = isCloudAdmin
                )

            // Ensure real admin flag cannot be downgraded if verified admin email/doc exists
            val effectiveProfile = if (isCloudAdmin && !liveProfile.isAdmin) {
                liveProfile.copy(role = "ADMIN", displayName = resolvedName)
            } else {
                liveProfile.copy(displayName = liveProfile.displayName.ifBlank { resolvedName })
            }

            AuthResult.Success(effectiveProfile.toUserAccountProjection(), isCloudAuthenticated = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AuthResult.Error("Unable to verify authenticated session. Please try again.")
        }
    }

    suspend fun saveUserPermissionProfile(profile: UserPermissionProfile): Result<Unit> =
        withContext(Dispatchers.IO) {
            val manager = cloudSyncManager
                ?: return@withContext Result.failure(IllegalStateException("Cloud Database is unavailable."))
            manager.saveUserPermissionProfile(profile)
        }

    fun stopCloudSync() {
        cloudSyncManager?.stop()
    }

    suspend fun setUserPermission(userId: String, hasPermission: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                userDao.updatePermission(userId, hasPermission)
                val updatedUser = userDao.getUserById(userId)
                if (updatedUser != null) {
                    cloudSyncManager?.syncUserPermissionsToCloud(updatedUser)
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun updateColumnPermission(
        userId: String,
        columnKey: String,
        enabled: Boolean,
        currentUser: UserAccount?
    ): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            when (columnKey) {
                "showName" -> userDao.updateShowNamePermission(userId, enabled)
                "showMemberNo" -> userDao.updateShowMemberNoPermission(userId, enabled)
                "showMobile" -> userDao.updateShowMobilePermission(userId, enabled)
                "showDepartment" -> userDao.updateShowDepartmentPermission(userId, enabled)
                "showBusRoute" -> userDao.updateShowBusRoutePermission(userId, enabled)
                "showTransportHelpDesk" -> userDao.updateShowTransportHelpDeskPermission(userId, enabled)
                "showAiAssistant" -> userDao.updateShowAiAssistantPermission(userId, enabled)
                "showHamburgerMenu" -> userDao.updateShowHamburgerMenuPermission(userId, enabled)
                "showAllTeamMembers" -> userDao.updateShowAllTeamMembersPermission(userId, enabled)
                "showHelpMenu" -> userDao.updateShowHelpMenuPermission(userId, enabled)
            }
            if (currentUser != null) {
                val newShowName = if (columnKey == "showName") enabled else currentUser.showName
                val newShowMemberNo = if (columnKey == "showMemberNo") enabled else currentUser.showMemberNo
                val newShowMobile = if (columnKey == "showMobile") enabled else currentUser.showMobile
                val newShowDepartment = if (columnKey == "showDepartment") enabled else currentUser.showDepartment
                val newShowBusRoute = if (columnKey == "showBusRoute") enabled else currentUser.showBusRoute
                val newShowTransportHelpDesk = if (columnKey == "showTransportHelpDesk") enabled else currentUser.showTransportHelpDesk
                val newShowAiAssistant = if (columnKey == "showAiAssistant") enabled else currentUser.showAiAssistant
                val newShowHamburgerMenu = if (columnKey == "showHamburgerMenu") enabled else currentUser.showHamburgerMenu
                val newShowAllTeamMembers = if (columnKey == "showAllTeamMembers") enabled else currentUser.showAllTeamMembers
                val newShowHelpMenu = if (columnKey == "showHelpMenu") enabled else currentUser.showHelpMenu
                val allSet = newShowName && newShowMemberNo && newShowMobile && newShowDepartment
                userDao.updateGranularPermissions(
                    userId = userId,
                    showName = newShowName,
                    showMemberNo = newShowMemberNo,
                    showMobile = newShowMobile,
                    showDepartment = newShowDepartment,
                    showBusRoute = newShowBusRoute,
                    showTransportHelpDesk = newShowTransportHelpDesk,
                    showAiAssistant = newShowAiAssistant,
                    showHamburgerMenu = newShowHamburgerMenu,
                    showAllTeamMembers = newShowAllTeamMembers,
                    showHelpMenu = newShowHelpMenu,
                    hasAllDetails = allSet
                )
            }
            val updatedUser = userDao.getUserById(userId)
            if (updatedUser != null) {
                cloudSyncManager?.syncUserPermissionsToCloud(updatedUser)
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun setAllPermissionsForUser(userId: String, enabled: Boolean): Result<Unit> =
        withContext(Dispatchers.IO) {
            try {
                val existingUser = userDao.getUserById(userId)
                val currentHelpDesk = existingUser?.showTransportHelpDesk ?: false
                val currentAiAssistant = existingUser?.showAiAssistant ?: false
                val currentHamburger = existingUser?.showHamburgerMenu ?: false
                val currentTeamMembers = existingUser?.showAllTeamMembers ?: false
                val currentHelp = existingUser?.showHelpMenu ?: false
                userDao.updateGranularPermissions(
                    userId = userId,
                    showName = enabled,
                    showMemberNo = enabled,
                    showMobile = enabled,
                    showDepartment = enabled,
                    showBusRoute = enabled,
                    showTransportHelpDesk = currentHelpDesk,
                    showAiAssistant = currentAiAssistant,
                    showHamburgerMenu = currentHamburger,
                    showAllTeamMembers = currentTeamMembers,
                    showHelpMenu = currentHelp,
                    hasAllDetails = enabled
                )
                val updatedUser = userDao.getUserById(userId)
                if (updatedUser != null) {
                    cloudSyncManager?.syncUserPermissionsToCloud(updatedUser)
                }
                Result.success(Unit)
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Result.failure(e)
            }
        }

    suspend fun ensureDefaultUsers() = withContext(Dispatchers.IO) {
        val defaults = InitialDataSeeder.getDefaultUsers()
        defaults.forEach { defaultUser ->
            val existing = userDao.getUserById(defaultUser.userId)
            if (existing == null) {
                userDao.insertUser(defaultUser)
            }
        }
    }
}
