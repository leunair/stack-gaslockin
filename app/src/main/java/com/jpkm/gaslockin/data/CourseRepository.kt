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
    private val courseDao: CourseDao,
    private val unitDao: UnitDao,
    private val extractionService: FirebaseAiExtractionService = FirebaseAiExtractionService(),
    private val cloudSync: FirebaseCloudSync = FirebaseCloudSync()
) {
    private val appContext = context.applicationContext

    fun observeCourse(): Flow<CourseEntity?> = courseDao.observeCourse()

    fun observeMaterials(): Flow<List<MaterialEntity>> = courseDao.observeMaterials()

    fun observeUnits(): Flow<List<UnitEntity>> = unitDao.observeUnits()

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

    suspend fun extractUnitsFromSavedMaterials(
        onProgress: (String) -> Unit = {}
    ): Int = withContext(Dispatchers.IO) {
        val course = courseDao.getCourseSnapshot()
            ?: throw IllegalStateException("Please save your course name and exam date in Step 1 first.")
        val materials = courseDao.getMaterialsSnapshot()
        if (materials.isEmpty()) {
            throw IllegalStateException("Please add at least one slide deck or course file in Step 1 first.")
        }

        try {
            cloudSync.ensureSignedInUid()
            val drafts = extractionService.extractUnits(course.title, materials, onProgress)
            val entities = drafts.mapIndexed { index, draft ->
                UnitEntity(
                    courseId = CourseEntity.SINGLE_COURSE_ID,
                    code = draft.code,
                    name = draft.name,
                    sourceReference = draft.sourceReference,
                    pastPaperWeight = draft.pastPaperWeight,
                    weightBasis = draft.weightBasis,
                    isConfirmed = false,
                    sortOrder = index
                )
            }
            unitDao.replaceAllUnits(entities)
            courseDao.updateAllMaterialStatus(ExtractionStatus.EXTRACTED)
            entities.size
        } catch (e: Exception) {
            courseDao.updateAllMaterialStatus(ExtractionStatus.FAILED)
            throw e
        }
    }

    suspend fun saveEditedUnit(
        existing: UnitEntity,
        name: String,
        sourceReference: String,
        pastPaperWeight: Int?
    ) = withContext(Dispatchers.IO) {
        val updated = existing.copy(
            name = name.trim(),
            sourceReference = sourceReference.trim().ifEmpty { "Manually edited" },
            pastPaperWeight = pastPaperWeight?.takeIf { it > 0 },
            weightBasis = if (pastPaperWeight != null && pastPaperWeight > 0) {
                existing.weightBasis ?: "Edited by student"
            } else {
                null
            },
            isConfirmed = false
        )
        unitDao.upsertUnit(updated)
    }

    suspend fun addUnit(
        name: String,
        sourceReference: String,
        pastPaperWeight: Int?
    ) = withContext(Dispatchers.IO) {
        val existingUnits = unitDao.getUnitsSnapshot()
        val nextIndex = existingUnits.size + 1
        val newUnit = UnitEntity(
            courseId = CourseEntity.SINGLE_COURSE_ID,
            code = "U$nextIndex",
            name = name.trim(),
            sourceReference = sourceReference.trim().ifEmpty { "Added by student" },
            pastPaperWeight = pastPaperWeight?.takeIf { it > 0 },
            weightBasis = if (pastPaperWeight != null && pastPaperWeight > 0) {
                "Added by student"
            } else {
                null
            },
            isConfirmed = false,
            sortOrder = existingUnits.size
        )
        unitDao.upsertUnit(newUnit)
    }

    suspend fun deleteUnit(unitId: Long) = withContext(Dispatchers.IO) {
        unitDao.deleteUnitById(unitId)
    }

    suspend fun confirmUnitsAndSync(): String = withContext(Dispatchers.IO) {
        val course = courseDao.getCourseSnapshot()
            ?: throw IllegalStateException("Please save your course first.")
        val currentUnits = unitDao.getUnitsSnapshot()
        if (currentUnits.isEmpty()) {
            throw IllegalStateException("Add or extract at least one syllabus unit before confirming.")
        }

        unitDao.setAllConfirmed(true)
        val confirmedUnits = unitDao.getUnitsSnapshot()
        val materials = courseDao.getMaterialsSnapshot()
        cloudSync.syncCourseAndUnits(course, materials, confirmedUnits)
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
