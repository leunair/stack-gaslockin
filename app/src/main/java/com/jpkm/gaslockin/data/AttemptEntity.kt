package com.jpkm.gaslockin.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object AttemptKind {
    const val DIAGNOSTIC = "DIAGNOSTIC"
    const val SESSION_TASK = "SESSION_TASK"
    const val RETAKE = "RETAKE"
}

object QuestionFormat {
    const val MULTIPLE_CHOICE = "MULTIPLE_CHOICE"
    const val FILL_BLANK = "FILL_BLANK"
    const val SHORT_ANSWER = "SHORT_ANSWER"
}

object AttemptStatus {
    const val PENDING = "PENDING"
    const val ANSWERED = "ANSWERED"
    const val GRADED = "GRADED"
}

@Entity(tableName = "attempts")
data class AttemptEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Int = CourseEntity.SINGLE_COURSE_ID,
    val runId: String,
    val kind: String,
    val unitId: Long,
    val unitCode: String,
    val unitName: String,
    val orderIndex: Int,
    val format: String,
    val prompt: String,
    val optionsJson: String? = null,
    val correctAnswer: String,
    val acceptableAnswersJson: String? = null,
    val rubric: String,
    val sourceReference: String,
    val isValidated: Boolean = true,
    val validationNote: String,
    val seed: String,
    val timeLimitSeconds: Int,
    val studentAnswer: String? = null,
    val confidenceBeforeAnswer: Int? = null,
    val isCorrect: Boolean? = null,
    val scoreFraction: Double? = null,
    val graderFeedback: String? = null,
    val elapsedSeconds: Int = 0,
    val status: String = AttemptStatus.PENDING,
    val createdAtMillis: Long,
    val completedAtMillis: Long? = null
)
