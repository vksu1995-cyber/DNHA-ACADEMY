package com.example.data.local

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import com.example.data.model.DatasetImportHistory
import com.example.data.model.VehicleDatasetBackup
import kotlinx.coroutines.flow.Flow

@Dao
interface MasterDatasetDao {

    @Query("SELECT * FROM vehicle_backups ORDER BY createdAt DESC, id DESC")
    fun getAllBackupsFlow(): Flow<List<VehicleDatasetBackup>>

    @Query("SELECT * FROM vehicle_backups ORDER BY createdAt DESC, id DESC")
    suspend fun getAllBackups(): List<VehicleDatasetBackup>

    @Query("SELECT * FROM vehicle_backups WHERE id = :backupId LIMIT 1")
    suspend fun getBackupById(backupId: Long): VehicleDatasetBackup?

    @Query("SELECT * FROM vehicle_backups ORDER BY createdAt DESC, id DESC LIMIT 1")
    suspend fun getLatestBackup(): VehicleDatasetBackup?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertBackup(backup: VehicleDatasetBackup): Long

    @Query("DELETE FROM vehicle_backups WHERE id = :backupId")
    suspend fun deleteBackupById(backupId: Long)

    @Query("SELECT * FROM import_history ORDER BY importedAt DESC, id DESC")
    fun getAllImportHistoryFlow(): Flow<List<DatasetImportHistory>>

    @Query("SELECT * FROM import_history ORDER BY importedAt DESC, id DESC")
    suspend fun getAllImportHistory(): List<DatasetImportHistory>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertImportHistory(entry: DatasetImportHistory): Long
}
