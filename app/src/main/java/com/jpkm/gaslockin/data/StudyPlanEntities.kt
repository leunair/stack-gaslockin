package com.jpkm.gaslockin.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object FitVerdict {
    const val ALLOWED = "ALLOWED"
    const val OVER_80_PERCENT = "OVER_80_PERCENT"
    const val CANNOT_FIT = "CANNOT_FIT"
}

object DeliveryMode {
    const val NORMAL = "NORMAL"
    const val COMPRESSED = "COMPRESSED"
    const val SHALLOW_PASS = "SHALLOW_PASS"
    const val LEARNER_OVERRIDE = "LEARNER_OVERRIDE"
}

object PlanTreatment {
    const val TEACH = "TEACH"
    const val VERIFY = "VERIFY"
    const val COLD_QUIZ = "COLD_QUIZ"
    const val RETRIEVAL_REVIEW = "RETRIEVAL_REVIEW"
    const val EXAM_SIM = "EXAM_SIM"
    const val PENDING_TIME_LIMIT = "PENDING_TIME_LIMIT"
}

@Entity(tableName = "study_plans")
data class PlanEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Int = CourseEntity.SINGLE_COURSE_ID,
    val generatedAtMillis: Long,
    val examDateUtcMillis: Long,
    val daysUntilExam: Int,
    val dailyStudyHours: Double,
    val hoursAvailable: Double,
    val hoursRequiredFullDepth: Double,
    val compressedBestCaseHours: Double,
    val compressedUpperHours: Double,
    val fitVerdict: String,
    val deliveryMode: String,
    val recommendationNote: String,
    val totalUnits: Int,
    val plannedUnitsCount: Int,
    val pendingUnitsCount: Int
)

@Entity(tableName = "plan_days")
data class PlanDayEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val planId: Long,
    val courseId: Int = CourseEntity.SINGLE_COURSE_ID,
    val dayOffsetFromExam: Int,
    val studyDateUtcMillis: Long,
    val dayLabel: String,
    val unitId: Long? = null,
    val unitCode: String,
    val unitName: String,
    val priorityRank: Int,
    val treatment: String,
    val reason: String,
    val completionTask: String,
    val plannedMinutes: Int,
    val isCompleted: Boolean = false,
    val sortOrder: Int
)
