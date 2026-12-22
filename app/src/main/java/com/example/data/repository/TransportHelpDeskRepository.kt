package com.example.data.repository

import com.example.data.cloud.CloudSyncManager
import com.example.data.local.InitialDataSeeder
import com.example.data.local.TransportHelpDeskDao
import com.example.data.model.TransportHelpDeskContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class TransportHelpDeskRepository(
    private val dao: TransportHelpDeskDao,
    private val cloudSyncManager: CloudSyncManager? = null
) {
    fun getAllContactsFlow(): Flow<List<TransportHelpDeskContact>> = dao.getAllContactsFlow()

    suspend fun getAllContacts(): List<TransportHelpDeskContact> = withContext(Dispatchers.IO) {
        dao.getAllContacts()
    }

    suspend fun saveContact(contact: TransportHelpDeskContact): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val docId = if (cloudSyncManager != null) {
                val cloudRes = cloudSyncManager.uploadHelpDeskContact(contact)
                if (cloudRes.isFailure) {
                    return@withContext Result.failure(
                        cloudRes.exceptionOrNull() ?: IllegalStateException("Failed to sync contact to Cloud Database")
                    )
                }
                cloudRes.getOrNull() ?: contact.cloudDocId
            } else {
                contact.cloudDocId
            }
            val prepared = contact.copy(cloudDocId = docId)
            val id = if (prepared.id == 0L) {
                dao.insertContact(prepared)
            } else {
                dao.updateContact(prepared)
                prepared.id
            }
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteContact(contact: TransportHelpDeskContact): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            if (cloudSyncManager != null) {
                val cloudRes = cloudSyncManager.deleteHelpDeskContact(contact)
                if (cloudRes.isFailure) {
                    return@withContext Result.failure(
                        cloudRes.exceptionOrNull() ?: IllegalStateException("Failed to delete contact from Cloud Database")
                    )
                }
            }
            dao.deleteContact(contact)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun seedDefaultsIfEmpty() = withContext(Dispatchers.IO) {
        try {
            if (dao.getCount() == 0) {
                dao.insertContacts(InitialDataSeeder.getDefaultHelpDeskContacts())
            }
        } catch (e: Exception) {
            // Keep silent
        }
    }

    suspend fun resetToDefaultContacts(): Result<Unit> = withContext(Dispatchers.IO) {
        try {
            val defaults = InitialDataSeeder.getDefaultHelpDeskContacts()
            val prepared = if (cloudSyncManager != null) {
                val cloudRes = cloudSyncManager.replaceAllHelpDeskContacts(defaults)
                if (cloudRes.isFailure) {
                    return@withContext Result.failure(
                        cloudRes.exceptionOrNull() ?: IllegalStateException("Failed to reset Cloud Help Desk contacts")
                    )
                }
                cloudRes.getOrNull() ?: defaults
            } else {
                defaults
            }
            dao.clearAll()
            dao.insertContacts(prepared)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
