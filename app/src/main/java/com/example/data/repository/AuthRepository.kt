package com.example.data.repository

import com.example.data.cloud.CloudSyncManager
import com.example.data.local.InitialDataSeeder
import com.example.data.local.UserDao
import com.example.data.model.UserAccount
import com.example.firebase.GoogleAuthManager
import com.google.firebase.auth.FirebaseUser
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

sealed class AuthResult {
    data class Success(val user: UserAccount, val isCloudAuthenticated: Boolean) : AuthResult()
    data class Error(val message: String) : AuthResult()
}

class AuthRepository(
    private val userDao: UserDao,
    private val cloudSyncManager: CloudSyncManager? = null
) {

    fun getAllUsersFlow(): Flow<List<UserAccount>> = userDao.getAllUsersFlow()

    fun getNormalUsersFlow(): Flow<List<UserAccount>> = userDao.getNormalUsersFlow()

    fun getUserFlow(userId: String): Flow<UserAccount?> = userDao.getUserByIdFlow(userId)

    /**
     * Resolves an authenticated Google/Firebase session into the local RBAC profile,
     * registers user profile in Firestore, and starts UID-scoped real-time listeners.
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

            val role = if (isCloudAdmin) "ADMIN" else "USER"
            val targetUserId = if (isCloudAdmin) "Admin" else "Denso"
            val account = userDao.getUserById(targetUserId)
                ?: InitialDataSeeder.getDefaultUsers().first { it.userId == targetUserId }.also {
                    userDao.insertUser(it)
                }

            cloudSyncManager?.onUserAuthenticated(
                firebaseUser = firebaseUser,
                isAdmin = isCloudAdmin
            )

            userDao.updateLastLogin(account.userId, System.currentTimeMillis())
            val resolvedAccount = account.copy(
                displayName = firebaseUser.displayName?.takeIf { it.isNotBlank() } ?: account.displayName,
                role = role
            )
            AuthResult.Success(resolvedAccount, isCloudAuthenticated = true)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AuthResult.Error("Unable to verify Google account session. Please try again.")
        }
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
