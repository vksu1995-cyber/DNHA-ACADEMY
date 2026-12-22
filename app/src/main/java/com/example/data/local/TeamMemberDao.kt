package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.TeamMember
import kotlinx.coroutines.flow.Flow

@Dao
interface TeamMemberDao {

    @Query("SELECT * FROM team_members ORDER BY CAST(sNo AS INTEGER) ASC, id ASC")
    fun getAllTeamMembersFlow(): Flow<List<TeamMember>>

    @Query("SELECT * FROM team_members ORDER BY CAST(sNo AS INTEGER) ASC, id ASC")
    suspend fun getAllTeamMembers(): List<TeamMember>

    @Query("SELECT * FROM team_members WHERE id = :id LIMIT 1")
    suspend fun getTeamMemberById(id: Long): TeamMember?

    @Query("SELECT COUNT(*) FROM team_members")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeamMember(teamMember: TeamMember): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertTeamMembers(teamMembers: List<TeamMember>)

    @Update
    suspend fun updateTeamMember(teamMember: TeamMember)

    @Delete
    suspend fun deleteTeamMember(teamMember: TeamMember)

    @Query("SELECT * FROM team_members WHERE cloudDocId = :cloudDocId LIMIT 1")
    suspend fun getByCloudDocId(cloudDocId: String): TeamMember?

    @Query("DELETE FROM team_members WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM team_members WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM team_members")
    suspend fun deleteAll()
}
