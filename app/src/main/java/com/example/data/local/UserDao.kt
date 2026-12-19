package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.UserAccount
import kotlinx.coroutines.flow.Flow

@Dao
interface UserDao {

    @Query("SELECT * FROM user_accounts WHERE userId = :userId COLLATE NOCASE LIMIT 1")
    suspend fun getUserById(userId: String): UserAccount?

    @Query("SELECT * FROM user_accounts WHERE userId = :userId COLLATE NOCASE LIMIT 1")
    fun getUserByIdFlow(userId: String): Flow<UserAccount?>

    @Query("SELECT * FROM user_accounts ORDER BY role ASC, userId ASC")
    fun getAllUsersFlow(): Flow<List<UserAccount>>

    @Query("SELECT * FROM user_accounts WHERE role = 'USER' ORDER BY userId ASC")
    fun getNormalUsersFlow(): Flow<List<UserAccount>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUser(user: UserAccount)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUsers(users: List<UserAccount>)

    @Update
    suspend fun updateUser(user: UserAccount)

    @Query("UPDATE user_accounts SET showName = :showName, showMemberNo = :showMemberNo, showMobile = :showMobile, showDepartment = :showDepartment, showBusRoute = :showBusRoute, showTransportHelpDesk = :showTransportHelpDesk, showAiAssistant = :showAiAssistant, showHamburgerMenu = :showHamburgerMenu, showAllTeamMembers = :showAllTeamMembers, showHelpMenu = :showHelpMenu, hasAllDetailsPermission = :hasAllDetails WHERE userId = :userId")
    suspend fun updateGranularPermissions(
        userId: String,
        showName: Boolean,
        showMemberNo: Boolean,
        showMobile: Boolean,
        showDepartment: Boolean,
        showBusRoute: Boolean,
        showTransportHelpDesk: Boolean,
        showAiAssistant: Boolean,
        showHamburgerMenu: Boolean,
        showAllTeamMembers: Boolean,
        showHelpMenu: Boolean,
        hasAllDetails: Boolean
    )

    @Query("UPDATE user_accounts SET showHamburgerMenu = :showHamburgerMenu WHERE userId = :userId")
    suspend fun updateShowHamburgerMenuPermission(userId: String, showHamburgerMenu: Boolean)

    @Query("UPDATE user_accounts SET showAllTeamMembers = :showAllTeamMembers WHERE userId = :userId")
    suspend fun updateShowAllTeamMembersPermission(userId: String, showAllTeamMembers: Boolean)

    @Query("UPDATE user_accounts SET showHelpMenu = :showHelpMenu WHERE userId = :userId")
    suspend fun updateShowHelpMenuPermission(userId: String, showHelpMenu: Boolean)

    @Query("UPDATE user_accounts SET showName = :showName WHERE userId = :userId")
    suspend fun updateShowNamePermission(userId: String, showName: Boolean)

    @Query("UPDATE user_accounts SET showMemberNo = :showMemberNo WHERE userId = :userId")
    suspend fun updateShowMemberNoPermission(userId: String, showMemberNo: Boolean)

    @Query("UPDATE user_accounts SET showMobile = :showMobile WHERE userId = :userId")
    suspend fun updateShowMobilePermission(userId: String, showMobile: Boolean)

    @Query("UPDATE user_accounts SET showDepartment = :showDepartment WHERE userId = :userId")
    suspend fun updateShowDepartmentPermission(userId: String, showDepartment: Boolean)

    @Query("UPDATE user_accounts SET showBusRoute = :showBusRoute WHERE userId = :userId")
    suspend fun updateShowBusRoutePermission(userId: String, showBusRoute: Boolean)

    @Query("UPDATE user_accounts SET showTransportHelpDesk = :showTransportHelpDesk WHERE userId = :userId")
    suspend fun updateShowTransportHelpDeskPermission(userId: String, showTransportHelpDesk: Boolean)

    @Query("UPDATE user_accounts SET showAiAssistant = :showAiAssistant WHERE userId = :userId")
    suspend fun updateShowAiAssistantPermission(userId: String, showAiAssistant: Boolean)

    @Query("UPDATE user_accounts SET hasAllDetailsPermission = :hasPermission, showName = :hasPermission, showMemberNo = :hasPermission, showMobile = :hasPermission, showDepartment = :hasPermission, showBusRoute = :hasPermission WHERE userId = :userId")
    suspend fun updatePermission(userId: String, hasPermission: Boolean)

    @Query("UPDATE user_accounts SET lastLoginAt = :timestamp WHERE userId = :userId")
    suspend fun updateLastLogin(userId: String, timestamp: Long)

    @Query("SELECT COUNT(*) FROM user_accounts")
    suspend fun getUserCount(): Int
}
