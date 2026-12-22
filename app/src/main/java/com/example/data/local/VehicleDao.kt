package com.example.data.local

import androidx.room.Dao
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.example.data.model.VehicleRecord
import kotlinx.coroutines.flow.Flow

@Dao
interface VehicleDao {

    @Query("SELECT * FROM vehicle_records ORDER BY pageNumber ASC, id ASC")
    fun getAllRecordsFlow(): Flow<List<VehicleRecord>>

    @Query("SELECT * FROM vehicle_records ORDER BY pageNumber ASC, id ASC")
    suspend fun getAllRecords(): List<VehicleRecord>

    @Query("SELECT * FROM vehicle_records WHERE id = :id LIMIT 1")
    suspend fun getRecordById(id: Long): VehicleRecord?

    @Query("""
        SELECT * FROM vehicle_records 
        WHERE normalizedVehicles LIKE '%' || :query || '%' 
           OR rawVehicleNumber LIKE '%' || :query || '%'
        ORDER BY pageNumber ASC, id ASC
    """)
    fun searchVehiclesFlow(query: String): Flow<List<VehicleRecord>>

    @Query("""
        SELECT * FROM vehicle_records 
        WHERE normalizedVehicles LIKE '%' || :query || '%' 
           OR rawVehicleNumber LIKE '%' || :query || '%'
        ORDER BY pageNumber ASC, id ASC
    """)
    suspend fun searchVehiclesDirect(query: String): List<VehicleRecord>

    @Query("SELECT * FROM vehicle_records WHERE pageNumber = :page ORDER BY id ASC")
    suspend fun getRecordsByPage(page: Int): List<VehicleRecord>

    @Query("""
        SELECT * FROM vehicle_records 
        WHERE teamMemberNumber LIKE '%' || :query || '%'
           OR teamMemberName LIKE '%' || :query || '%'
           OR department LIKE '%' || :query || '%'
        ORDER BY pageNumber ASC, id ASC
    """)
    suspend fun searchTeamMembersDirect(query: String): List<VehicleRecord>

    @Query("""
        SELECT * FROM vehicle_records 
        WHERE teamMemberName LIKE '%' || :name || '%'
        ORDER BY pageNumber ASC, id ASC
    """)
    suspend fun searchByTeamMemberName(name: String): List<VehicleRecord>

    @Query("""
        SELECT * FROM vehicle_records 
        WHERE teamMemberNumber LIKE '%' || :query || '%'
           OR teamMemberName LIKE '%' || :query || '%'
           OR mobileNumber LIKE '%' || :query || '%'
           OR department LIKE '%' || :query || '%'
        ORDER BY pageNumber ASC, id ASC
    """)
    fun searchTeamMembersFlow(query: String): Flow<List<VehicleRecord>>

    @Query("""
        SELECT * FROM vehicle_records 
        WHERE normalizedVehicles LIKE '%' || :query || '%' 
           OR rawVehicleNumber LIKE '%' || :query || '%'
           OR teamMemberNumber LIKE '%' || :query || '%'
           OR teamMemberName LIKE '%' || :query || '%'
           OR mobileNumber LIKE '%' || :query || '%'
           OR department LIKE '%' || :query || '%'
        ORDER BY pageNumber ASC, id ASC
    """)
    fun searchAllFieldsFlow(query: String): Flow<List<VehicleRecord>>

    @Query("""
        SELECT * FROM vehicle_records 
        WHERE pageNumber = :pageNumber 
          AND rawVehicleNumber = :rawVehicle 
          AND teamMemberNumber = :memberNo 
          AND teamMemberName = :memberName 
        LIMIT 1
    """)
    suspend fun findDuplicate(
        pageNumber: Int,
        rawVehicle: String,
        memberNo: String,
        memberName: String
    ): VehicleRecord?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: VehicleRecord): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecords(records: List<VehicleRecord>): List<Long>

    @Update
    suspend fun updateRecord(record: VehicleRecord)

    @Delete
    suspend fun deleteRecord(record: VehicleRecord)

    @Query("SELECT * FROM vehicle_records WHERE cloudDocId = :cloudDocId LIMIT 1")
    suspend fun getByCloudDocId(cloudDocId: String): VehicleRecord?

    @Query("DELETE FROM vehicle_records WHERE id IN (:ids)")
    suspend fun deleteRecordsByIds(ids: List<Long>)

    @Query("DELETE FROM vehicle_records WHERE id = :id")
    suspend fun deleteRecordById(id: Long)

    @Query("DELETE FROM vehicle_records")
    suspend fun deleteAllRecords()

    @Query("SELECT COUNT(*) FROM vehicle_records")
    fun getRecordCountFlow(): Flow<Int>

    @Query("SELECT COUNT(*) FROM vehicle_records")
    suspend fun getRecordCount(): Int
}
