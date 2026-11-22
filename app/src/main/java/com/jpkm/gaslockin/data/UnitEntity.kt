package com.jpkm.gaslockin.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "units")
data class UnitEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val courseId: Int = CourseEntity.SINGLE_COURSE_ID,
    val code: String,
    val name: String,
    val sourceReference: String,
    val pastPaperWeight: Int? = null,
    val weightBasis: String? = null,
    val isConfirmed: Boolean = false,
    val sortOrder: Int = 0
)
