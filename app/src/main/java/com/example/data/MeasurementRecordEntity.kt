package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "measurement_records")
data class MeasurementRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val mode: String,              // SINGLE_POINT, TWO_POINT_GROUND, TWO_POINT_FACADE, FREEZE_HEIGHT, FREEZE_GROUND, INCLINOMETER
    val title: String,
    val note: String = "",
    val primaryValueMeters: Double,
    val primaryAngleDeg: Double = 0.0,
    val horizontalDistanceMeters: Double = 0.0,
    val slantDistanceMeters: Double = 0.0,
    val objectHeightMeters: Double = 0.0,
    val lateralWidthMeters: Double = 0.0,
    val verticalDeltaMeters: Double = 0.0,
    val errorMarginMeters: Double = 0.0,
    val errorPercent: Double = 0.0,
    val confidenceLevel: String = "HIGH",
    val lensHeightMeters: Double = 1.36,
    val postureMode: String = "STANDING_CHEST",
    val timestampMillis: Long = System.currentTimeMillis()
)
