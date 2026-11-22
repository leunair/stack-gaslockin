package com.jpkm.gaslockin.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

class CourseRepository(
    context: Context,
    private val courseDao: CourseDao
) {
    private val appContext = context.applicationContext

    fun observeCourse(): Flow<CourseEntity?> = courseDao.observeCourse()

    fun observeMaterials(): Flow<List<MaterialEntity>> = courseDao.observeMaterials()

    suspend fun saveCourse(title: String, examDateUtcMillis: Long) {
        val course = CourseEntity(
            id = CourseEntity.SINGLE_COURSE_ID,
            title = title.trim(),
            examDateUtcMillis = examDateUtcMillis,
            updatedAtMillis = System.currentTimeMillis()
        )
        courseDao.upsertCourse(course)
    }

    suspend fun importMaterials(uris: List<Uri>, kind: String): Int = withContext(Dispatchers.IO) {
        val materialsDir = File(appContext.filesDir, "materials").apply { mkdirs() }
        var importedCount = 0

        for (uri in uris) {
            val displayName = queryDisplayName(uri) ?: "document_${System.currentTimeMillis()}"
            val mimeType = appContext.contentResolver.getType(uri) ?: "application/octet-stream"
            val safeName = displayName.replace(Regex("[^A-Za-z0-9._-]"), "_")
            val targetFile = File(materialsDir, "${UUID.randomUUID()}_$safeName")

            val inputStream = appContext.contentResolver.openInputStream(uri)
                ?: throw IOException("Could not open $displayName")

            inputStream.use { input ->
                targetFile.outputStream().use { output ->
                    input.copyTo(output)
                }
            }

            val entity = MaterialEntity(
                courseId = CourseEntity.SINGLE_COURSE_ID,
                kind = kind,
                displayName = displayName,
                mimeType = mimeType,
                localFilePath = targetFile.absolutePath,
                sizeBytes = targetFile.length(),
                extractionStatus = ExtractionStatus.SAVED_LOCAL,
                cloudStoragePath = null,
                addedAtMillis = System.currentTimeMillis()
            )
            courseDao.insertMaterial(entity)
            importedCount++
        }

        importedCount
    }

    suspend fun removeMaterial(material: MaterialEntity) = withContext(Dispatchers.IO) {
        val localFile = File(material.localFilePath)
        if (localFile.exists()) {
            localFile.delete()
        }
        courseDao.deleteMaterialById(material.id)
    }

    private fun queryDisplayName(uri: Uri): String? {
        appContext.contentResolver.query(
            uri,
            arrayOf(OpenableColumns.DISPLAY_NAME),
            null,
            null,
            null
        )?.use { cursor ->
            if (cursor.moveToFirst()) {
                val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (index >= 0) {
                    return cursor.getString(index)
                }
            }
        }
        return uri.lastPathSegment?.substringAfterLast('/')
    }
}
