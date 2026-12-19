package com.example.data.repository

import com.example.data.local.InitialDataSeeder
import com.example.data.local.TransportHelpDeskDao
import com.example.data.model.TransportHelpDeskContact
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext

class TransportHelpDeskRepository(
    private val dao: TransportHelpDeskDao
) {
    fun getAllContactsFlow(): Flow<List<TransportHelpDeskContact>> = dao.getAllContactsFlow()

    suspend fun getAllContacts(): List<TransportHelpDeskContact> = withContext(Dispatchers.IO) {
        dao.getAllContacts()
    }

    suspend fun saveContact(contact: TransportHelpDeskContact): Result<Long> = withContext(Dispatchers.IO) {
        try {
            val id = if (contact.id == 0L) {
                dao.insertContact(contact)
            } else {
                dao.updateContact(contact)
                contact.id
            }
            Result.success(id)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    suspend fun deleteContact(contact: TransportHelpDeskContact): Result<Unit> = withContext(Dispatchers.IO) {
        try {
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
            dao.clearAll()
            dao.insertContacts(InitialDataSeeder.getDefaultHelpDeskContacts())
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(e)
        }
    }
}
