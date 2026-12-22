package com.example.data.repository

import android.content.Context
import com.example.data.cloud.CloudSyncManager
import com.example.data.local.TeamMemberDao
import com.example.data.model.TeamMember
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import org.json.JSONArray

class TeamMemberRepository(
    private val teamMemberDao: TeamMemberDao,
    private val context: Context,
    private val cloudSyncManager: CloudSyncManager? = null
) {
    fun getAllTeamMembersFlow(): Flow<List<TeamMember>> =
        teamMemberDao.getAllTeamMembersFlow()

    suspend fun getAllTeamMembers(): List<TeamMember> = withContext(Dispatchers.IO) {
        ensureSeeded()
        teamMemberDao.getAllTeamMembers()
    }

    suspend fun ensureSeeded() = withContext(Dispatchers.IO) {
        val count = teamMemberDao.getCount()
        if (count == 0) {
            seedFromAsset()
        }
    }

    private suspend fun seedFromAsset() {
        try {
            val jsonString = context.assets.open("team_members_imported.json")
                .bufferedReader()
                .use { it.readText() }
            val jsonArray = JSONArray(jsonString)
            val list = mutableListOf<TeamMember>()
            for (i in 0 until jsonArray.length()) {
                val obj = jsonArray.getJSONObject(i)
                list.add(
                    TeamMember(
                        sNo = obj.optString("sNo", "${i + 1}"),
                        teamMemberNumber = obj.optString("teamMemberNumber", ""),
                        teamMemberName = obj.optString("teamMemberName", ""),
                        contactNumber = obj.optString("contactNumber", ""),
                        gender = obj.optString("gender", ""),
                        department = obj.optString("department", "")
                    )
                )
            }
            if (list.isNotEmpty()) {
                teamMemberDao.insertTeamMembers(list)
            }
        } catch (_: Exception) {}
    }

    suspend fun addTeamMember(member: TeamMember): Long = withContext(Dispatchers.IO) {
        val docId = if (cloudSyncManager != null) {
            cloudSyncManager.uploadTeamMember(member).getOrThrow()
        } else {
            member.cloudDocId
        }
        teamMemberDao.insertTeamMember(member.copy(cloudDocId = docId))
    }

    suspend fun updateTeamMember(member: TeamMember) = withContext(Dispatchers.IO) {
        val updated = member.copy(updatedAt = System.currentTimeMillis())
        val docId = if (cloudSyncManager != null) {
            cloudSyncManager.uploadTeamMember(updated).getOrThrow()
        } else {
            updated.cloudDocId
        }
        teamMemberDao.updateTeamMember(updated.copy(cloudDocId = docId))
    }

    suspend fun deleteTeamMember(member: TeamMember) = withContext(Dispatchers.IO) {
        if (cloudSyncManager != null) {
            cloudSyncManager.deleteTeamMember(member).getOrThrow()
        }
        teamMemberDao.deleteTeamMember(member)
    }

    suspend fun deleteTeamMemberById(id: Long) = withContext(Dispatchers.IO) {
        val existing = teamMemberDao.getTeamMemberById(id)
        if (existing != null && cloudSyncManager != null) {
            cloudSyncManager.deleteTeamMember(existing).getOrThrow()
        }
        teamMemberDao.deleteById(id)
    }
}
