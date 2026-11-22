package com.jpkm.gaslockin.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object SessionStatus {
    const val PLANNED = "PLANNED"
    const val ACTIVE = "ACTIVE"
    const val COMPLETED = "COMPLETED"
    const val EXITED_EARLY = "EXITED_EARLY"
}

@Entity(tableName = "sessions")
data class SessionContractEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Int = CourseEntity.SINGLE_COURSE_ID,
    val unitId: Long,
    val unitCode: String,
    val unitName: String,
    val planDayId: Long? = null,
    val targetSummary: String,
    val plannedStartMillis: Long,
    val plannedEndMillis: Long,
    val durationMinutes: Int,
    val examPointCost: Int,
    val costBasis: String,
    val isForceMode: Boolean,
    val status: String,
    val exitReason: String? = null,
    val endedAtMillis: Long? = null,
    val createdAtMillis: Long
)
