package com.jpkm.gaslockin.data

import androidx.room.Entity
import androidx.room.PrimaryKey

object MaterialKind {
    const val SLIDE = "SLIDE"
    const val PAST_PAPER = "PAST_PAPER"
}

object ExtractionStatus {
    const val SAVED_LOCAL = "SAVED_LOCAL"
    const val EXTRACTED = "EXTRACTED"
    const val FAILED = "FAILED"
}

@Entity(tableName = "materials")
data class MaterialEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Int = CourseEntity.SINGLE_COURSE_ID,
    val kind: String,
    val displayName: String,
    val mimeType: String,
    val localFilePath: String,
    val sizeBytes: Long,
    val extractionStatus: String = ExtractionStatus.SAVED_LOCAL,
    val cloudStoragePath: String? = null,
    val addedAtMillis: Long
)
