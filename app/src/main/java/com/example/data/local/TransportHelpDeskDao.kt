package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.TransportHelpDeskContact
import kotlinx.coroutines.flow.Flow

@Dao
interface TransportHelpDeskDao {

    @Query("SELECT * FROM transport_help_desk ORDER BY sortOrder ASC, id ASC")
    fun getAllContactsFlow(): Flow<List<TransportHelpDeskContact>>

    @Query("SELECT * FROM transport_help_desk ORDER BY sortOrder ASC, id ASC")
    suspend fun getAllContacts(): List<TransportHelpDeskContact>

    @Query("SELECT COUNT(*) FROM transport_help_desk")
    suspend fun getCount(): Int

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContact(contact: TransportHelpDeskContact): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertContacts(contacts: List<TransportHelpDeskContact>)

    @Update
    suspend fun updateContact(contact: TransportHelpDeskContact)

    @Delete
    suspend fun deleteContact(contact: TransportHelpDeskContact)

    @Query("SELECT * FROM transport_help_desk WHERE cloudDocId = :cloudDocId LIMIT 1")
    suspend fun getByCloudDocId(cloudDocId: String): TransportHelpDeskContact?

    @Query("DELETE FROM transport_help_desk WHERE id IN (:ids)")
    suspend fun deleteByIds(ids: List<Long>)

    @Query("DELETE FROM transport_help_desk WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM transport_help_desk")
    suspend fun clearAll()
}
