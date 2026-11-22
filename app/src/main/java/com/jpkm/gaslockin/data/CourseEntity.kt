package com.jpkm.gaslockin.data

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "courses")
data class CourseEntity(
    @PrimaryKey val id: Int = SINGLE_COURSE_ID,
    val title: String,
    val examDateUtcMillis: Long,
    val updatedAtMillis: Long
) {
    companion object {
        const val SINGLE_COURSE_ID = 1
    }
}
