package com.jpkm.gaslockin.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object MasteryStatus {
    const val SOLID = "SOLID"
    const val SHAKY = "SHAKY"
    const val NONE = "NONE"
    const val UNTESTED = "UNTESTED"
}

@Entity(tableName = "knowledge_map_entries")
data class KnowledgeMapEntryEntity(
    @PrimaryKey val unitId: Long,
    val courseId: Int = CourseEntity.SINGLE_COURSE_ID,
    val unitCode: String,
    val unitName: String,
    val masteryStatus: String,
    val diagnosticAccuracy: Double? = null,
    val mcqAccuracy: Double? = null,
    val fillBlankAccuracy: Double? = null,
    val shortAnswerAccuracy: Double? = null,
    val attemptCount: Int = 0,
    val updatedAtMillis: Long
)
