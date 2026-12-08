package com.example.data

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [MeasurementRecordEntity::class],
    version = 1,
    exportSchema = false
)
abstract class VektorDatabase : RoomDatabase() {
    abstract fun measurementDao(): MeasurementDao

    companion object {
        @Volatile
        private var INSTANCE: VektorDatabase? = null

        fun getInstance(context: Context): VektorDatabase {
            return INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    VektorDatabase::class.java,
                    "vektor_3d_measurements.db"
                ).build().also { INSTANCE = it }
            }
        }
    }
}

class MeasurementRepository(private val dao: MeasurementDao) {
    val allRecords = dao.getAllRecords()
    val recordCount = dao.getRecordCount()

    suspend fun insert(record: MeasurementRecordEntity): Long = dao.insertRecord(record)

    suspend fun update(record: MeasurementRecordEntity) = dao.updateRecord(record)

    suspend fun deleteById(id: Long) = dao.deleteById(id)

    suspend fun deleteAll() = dao.deleteAll()
}
