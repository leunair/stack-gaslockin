package com.jpkm.gaslockin.data

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CourseDao {
    @Query("SELECT * FROM courses WHERE id = 1 LIMIT 1")
    fun observeCourse(): Flow<CourseEntity?>

    @Query("SELECT * FROM courses WHERE id = 1 LIMIT 1")
    suspend fun getCourseSnapshot(): CourseEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertCourse(course: CourseEntity)

    @Query("SELECT * FROM materials WHERE courseId = 1 ORDER BY addedAtMillis DESC")
    fun observeMaterials(): Flow<List<MaterialEntity>>

    @Query("SELECT * FROM materials WHERE courseId = 1 ORDER BY addedAtMillis DESC")
    suspend fun getMaterialsSnapshot(): List<MaterialEntity>

    @Insert
    suspend fun insertMaterial(material: MaterialEntity): Long

    @Query("DELETE FROM materials WHERE id = :materialId")
    suspend fun deleteMaterialById(materialId: Long)

    @Query("UPDATE materials SET extractionStatus = :status WHERE courseId = 1")
    suspend fun updateAllMaterialStatus(status: String)
}
