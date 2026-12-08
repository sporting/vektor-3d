package com.example.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface MeasurementDao {
    @Query("SELECT * FROM measurement_records ORDER BY timestampMillis DESC")
    fun getAllRecords(): Flow<List<MeasurementRecordEntity>>

    @Query("SELECT COUNT(*) FROM measurement_records")
    fun getRecordCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertRecord(record: MeasurementRecordEntity): Long

    @Update
    suspend fun updateRecord(record: MeasurementRecordEntity)

    @Query("DELETE FROM measurement_records WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM measurement_records")
    suspend fun deleteAll()
}
