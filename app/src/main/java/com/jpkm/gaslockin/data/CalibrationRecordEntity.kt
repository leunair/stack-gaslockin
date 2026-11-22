package com.jpkm.gaslockin.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "calibration_records")
data class CalibrationRecordEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Int = CourseEntity.SINGLE_COURSE_ID,
    val runId: String,
    val predictedScore: Int,
    val actualScore: Int,
    val calibrationGap: Int,
    val averageConfidence: Double,
    val createdAtMillis: Long
)
