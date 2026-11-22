package com.jpkm.gaslockin.data

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import java.io.File
import java.io.IOException
import java.util.UUID

data class ActiveTeachingSession(
    val lesson: WorkedExampleLesson,
    val attempt: AttemptEntity,
    val matchedMaterialName: String
)

data class TeachingTaskOutcome(
    val gradedAttempt: AttemptEntity,
    val updatedKnowledgeEntry: KnowledgeMapEntryEntity,
    val passed: Boolean,
    val markedPlanDone: Boolean,
    val syncedUid: String?,
    val syncError: String?
)

class CourseRepository(
    context: Context,
    private val courseDao: CourseDao,
    private val unitDao: UnitDao,
    private val attemptDao: AttemptDao? = null,
    private val calibrationDao: CalibrationDao? = null,
    private val knowledgeMapDao: KnowledgeMapDao? = null,
    private val studyPlanDao: StudyPlanDao? = null,
    private val extractionService: FirebaseAiExtractionService = FirebaseAiExtractionService(),
    private val diagnosticService: FirebaseAiDiagnosticService = FirebaseAiDiagnosticService(),
    private val cloudSync: FirebaseCloudSync = FirebaseCloudSync(),
    private val teachingService: FirebaseAiTeachingService = FirebaseAiTeachingService(),
    private val sessionContractDao: SessionContractDao? = null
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

    suspend fun getLatestDiagnosticAttempts(): List<AttemptEntity> = withContext(Dispatchers.IO) {
        val dao = requireAttemptDao()
        val runId = dao.getLatestRunId(AttemptKind.DIAGNOSTIC) ?: return@withContext emptyList()
        dao.getAttemptsByRunSnapshot(runId)
    }

    suspend fun getLatestRetakeAttempts(): List<AttemptEntity> = withContext(Dispatchers.IO) {
        val dao = requireAttemptDao()
        val runId = dao.getLatestRunId(AttemptKind.RETAKE) ?: return@withContext emptyList()
        dao.getAttemptsByRunSnapshot(runId)
    }

    suspend fun generateRetakeRun(
        onProgress: (String) -> Unit = {}
    ): List<AttemptEntity> = withContext(Dispatchers.IO) {
        val dao = requireAttemptDao()
        val course = courseDao.getCourseSnapshot()
            ?: throw IllegalStateException("Please save your course in Step 1 first.")
        val materials = courseDao.getMaterialsSnapshot()
        if (materials.isEmpty()) {
            throw IllegalStateException("Please upload your course slides in Step 1 first.")
        }
        val confirmedUnits = getConfirmedUnitsSnapshot()
        if (confirmedUnits.isEmpty()) {
            throw IllegalStateException("Please confirm your syllabus units in Step 2 first.")
        }

        val diagnosticAttempts = getLatestDiagnosticAttempts()
        val priorRetakes = getLatestRetakeAttempts()
        val planned = RetakeUtils.selectRetakeItems(
            diagnosticAttempts = diagnosticAttempts,
            units = confirmedUnits,
            materials = materials,
            maxQuestions = 6
        )

        val previousPromptsByUnitCode = (diagnosticAttempts + priorRetakes)
            .filter { it.unitCode.isNotBlank() && it.prompt.isNotBlank() }
            .groupBy({ it.unitCode.trim() }, { it.prompt.trim().take(180) })

        val runId = "retake_${UUID.randomUUID().toString().take(8)}_${System.currentTimeMillis()}"
        val timeLimitSeconds = (planned.size * 90).coerceAtLeast(300)

        cloudSync.ensureSignedInUid()
        val draftedAttempts = diagnosticService.generateAndValidateRetake(
            courseTitle = course.title,
            runId = runId,
            plannedItems = planned,
            previousPromptsByUnitCode = previousPromptsByUnitCode,
            timeLimitSeconds = timeLimitSeconds,
            onProgress = onProgress
        )

        val insertedIds = dao.insertAll(draftedAttempts)
        draftedAttempts.mapIndexed { index, attempt ->
            attempt.copy(id = insertedIds.getOrElse(index) { attempt.id })
        }
    }

    suspend fun generateDiagnosticRun(
        preset: DiagnosticPreset,
        onProgress: (String) -> Unit = {}
    ): List<AttemptEntity> = withContext(Dispatchers.IO) {
        val dao = requireAttemptDao()
        val course = courseDao.getCourseSnapshot()
            ?: throw IllegalStateException("Please save your course in Step 1 first.")
        val materials = courseDao.getMaterialsSnapshot()
        if (materials.isEmpty()) {
            throw IllegalStateException("Please upload your course slides in Step 1 first.")
        }
        val confirmedUnits = unitDao.getUnitsSnapshot().filter { it.isConfirmed }
        if (confirmedUnits.isEmpty()) {
            throw IllegalStateException("Please confirm your syllabus units in Step 2 first.")
        }

        val planned = DiagnosticSelectionUtils.selectDiagnosticItems(
            units = confirmedUnits,
            materials = materials,
            targetCount = preset.targetQuestions
        )
        val runId = "diag_${UUID.randomUUID().toString().take(8)}_${System.currentTimeMillis()}"
        val timeLimitSeconds = preset.durationMinutes * 60

        cloudSync.ensureSignedInUid()
        val draftedAttempts = diagnosticService.generateAndValidateDiagnostic(
            courseTitle = course.title,
            runId = runId,
            plannedItems = planned,
            timeLimitSeconds = timeLimitSeconds,
            onProgress = onProgress
        )

        val insertedIds = dao.insertAll(draftedAttempts)
        draftedAttempts.mapIndexed { index, attempt ->
            attempt.copy(id = insertedIds.getOrElse(index) { attempt.id })
        }
    }

    suspend fun saveAttemptResponse(
        attempt: AttemptEntity,
        answer: String,
        confidence: Int,
        elapsedSeconds: Int
    ): AttemptEntity = withContext(Dispatchers.IO) {
        val dao = requireAttemptDao()
        val updated = attempt.copy(
            studentAnswer = answer.trim(),
            confidenceBeforeAnswer = confidence.coerceIn(1, 5),
            elapsedSeconds = elapsedSeconds.coerceAtLeast(0),
            status = AttemptStatus.ANSWERED,
            completedAtMillis = System.currentTimeMillis()
        )
        dao.updateAttempt(updated)
        updated
    }

    suspend fun gradeAndSyncDiagnosticRun(runId: String): Pair<List<AttemptEntity>, String> =
        withContext(Dispatchers.IO) {
            val dao = requireAttemptDao()
            val courseTitle = courseDao.getCourseSnapshot()?.title.orEmpty().ifBlank { "Course" }
            val currentAttempts = dao.getAttemptsByRunSnapshot(runId)
            if (currentAttempts.isEmpty()) {
                throw IllegalStateException("No diagnostic questions were found for this run.")
            }

            if (currentAttempts.all {
                    it.status == AttemptStatus.GRADED && it.isCorrect != null && it.scoreFraction != null
                }
            ) {
                val uid = cloudSync.syncDiagnosticAttempts(currentAttempts)
                return@withContext currentAttempts to uid
            }

            val completedAttempts = markPendingAttemptsAsAnswered(currentAttempts)
            val gradedAttempts = gradeAttemptsBatch(courseTitle, completedAttempts)

            dao.updateAttempts(gradedAttempts)
            val uid = cloudSync.syncDiagnosticAttempts(gradedAttempts)
            gradedAttempts to uid
        }

    suspend fun gradeAndSyncRetakeRun(runId: String): Pair<List<AttemptEntity>, String> =
        withContext(Dispatchers.IO) {
            val dao = requireAttemptDao()
            val kmDao = requireKnowledgeMapDao()
            val courseTitle = courseDao.getCourseSnapshot()?.title.orEmpty().ifBlank { "Course" }
            val currentAttempts = dao.getAttemptsByRunSnapshot(runId)
            if (currentAttempts.isEmpty()) {
                throw IllegalStateException("No retake questions were found for this run.")
            }

            val gradedAttempts = if (currentAttempts.all {
                    it.status == AttemptStatus.GRADED && it.isCorrect != null && it.scoreFraction != null
                }
            ) {
                currentAttempts
            } else {
                val completedAttempts = markPendingAttemptsAsAnswered(currentAttempts)
                val graded = gradeAttemptsBatch(courseTitle, completedAttempts)
                dao.updateAttempts(graded)
                graded
            }

            val unitsById = getConfirmedUnitsSnapshot().associateBy { it.id }
            for (unitId in gradedAttempts.map { it.unitId }.distinct()) {
                val unit = unitsById[unitId] ?: continue
                val unitGradedAttempts = dao.getGradedAttemptsForUnit(unitId)
                val updatedEntry = TeachingSessionParser.recomputeUnitKnowledgeMapEntry(
                    unit = unit,
                    gradedAttemptsForUnit = unitGradedAttempts
                )
                kmDao.upsert(updatedEntry)
            }

            val uid = cloudSync.syncDiagnosticAttempts(gradedAttempts)
            val allEntries = kmDao.getAllSnapshot()
            if (allEntries.isNotEmpty()) {
                cloudSync.syncKnowledgeMap(allEntries)
            }
            gradedAttempts to uid
        }

    private fun markPendingAttemptsAsAnswered(attempts: List<AttemptEntity>): List<AttemptEntity> {
        val now = System.currentTimeMillis()
        return attempts.map { attempt ->
            if (attempt.status == AttemptStatus.PENDING) {
                attempt.copy(
                    studentAnswer = attempt.studentAnswer ?: "",
                    confidenceBeforeAnswer = attempt.confidenceBeforeAnswer ?: 1,
                    status = AttemptStatus.ANSWERED,
                    completedAtMillis = attempt.completedAtMillis ?: now
                )
            } else {
                attempt
            }
        }
    }

    private suspend fun gradeAttemptsBatch(
        courseTitle: String,
        completedAttempts: List<AttemptEntity>
    ): List<AttemptEntity> {
        val openItemsToGrade = mutableListOf<AttemptEntity>()
        val provisionalById = linkedMapOf<Long, Triple<Boolean, Double, String>>()

        for (attempt in completedAttempts) {
            if (attempt.status == AttemptStatus.GRADED &&
                attempt.isCorrect != null &&
                attempt.scoreFraction != null
            ) {
                provisionalById[attempt.id] = Triple(
                    attempt.isCorrect,
                    attempt.scoreFraction,
                    attempt.graderFeedback.orEmpty()
                )
                continue
            }
            when (attempt.format) {
                QuestionFormat.MULTIPLE_CHOICE -> {
                    val (ok, fraction) = DiagnosticParser.gradeMultipleChoice(
                        studentAnswer = attempt.studentAnswer,
                        correctAnswer = attempt.correctAnswer
                    )
                    val msg = if (ok) {
                        "Matched option ${attempt.correctAnswer}"
                    } else {
                        "Expected option ${attempt.correctAnswer}"
                    }
                    provisionalById[attempt.id] = Triple(ok, fraction, msg)
                }

                QuestionFormat.FILL_BLANK -> {
                    val det = DiagnosticParser.gradeFillBlankDeterministic(
                        studentAnswer = attempt.studentAnswer,
                        correctAnswer = attempt.correctAnswer,
                        acceptableAnswersJson = attempt.acceptableAnswersJson
                    )
                    if (det != null) {
                        val msg = if (det.first) {
                            "Matched expected answer"
                        } else {
                            "No answer submitted"
                        }
                        provisionalById[attempt.id] = Triple(det.first, det.second, msg)
                    } else {
                        openItemsToGrade.add(attempt)
                    }
                }

                else -> {
                    if (attempt.studentAnswer.isNullOrBlank()) {
                        provisionalById[attempt.id] = Triple(false, 0.0, "No answer submitted")
                    } else {
                        openItemsToGrade.add(attempt)
                    }
                }
            }
        }

        val openGrades = if (openItemsToGrade.isNotEmpty()) {
            diagnosticService.gradeOpenResponses(courseTitle, openItemsToGrade)
        } else {
            emptyMap()
        }

        return completedAttempts.map { attempt ->
            val openResult = openGrades[attempt.id]
            val provisional = provisionalById[attempt.id]
            when {
                provisional != null -> attempt.copy(
                    isCorrect = provisional.first,
                    scoreFraction = provisional.second,
                    graderFeedback = provisional.third,
                    status = AttemptStatus.GRADED
                )

                openResult != null -> attempt.copy(
                    isCorrect = openResult.isCorrect,
                    scoreFraction = openResult.scoreFraction,
                    graderFeedback = openResult.feedback,
                    status = AttemptStatus.GRADED
                )

                else -> attempt.copy(
                    isCorrect = false,
                    scoreFraction = 0.0,
                    graderFeedback = "Expected: ${attempt.correctAnswer}",
                    status = AttemptStatus.GRADED
                )
            }
        }
    }

    suspend fun getCalibrationForRun(runId: String): CalibrationRecordEntity? =
        withContext(Dispatchers.IO) {
            requireCalibrationDao().getByRunId(runId)
        }

    suspend fun saveAndSyncScorePrediction(
        runId: String,
        predictedScore: Int
    ): Pair<CalibrationRecordEntity, String> = withContext(Dispatchers.IO) {
        val dao = requireAttemptDao()
        val calibDao = requireCalibrationDao()

        calibDao.getByRunId(runId)?.let { existing ->
            val uid = cloudSync.syncCalibrationRecord(existing)
            return@withContext existing to uid
        }

        val attempts = dao.getAttemptsByRunSnapshot(runId)
        if (attempts.isEmpty()) {
            throw IllegalStateException("No diagnostic test attempts found to calibrate.")
        }
        if (attempts.any { it.status != AttemptStatus.GRADED }) {
            throw IllegalStateException("Finish grading your diagnostic test before predicting your score.")
        }

        val clampedPrediction = predictedScore.coerceIn(0, 100)
        val actualScore = CalibrationUtils.computeActualScorePercent(attempts)
        val gap = CalibrationUtils.computeCalibrationGap(clampedPrediction, actualScore)
        val avgConfidence = CalibrationUtils.computeAverageConfidence(attempts)

        val record = CalibrationRecordEntity(
            courseId = CourseEntity.SINGLE_COURSE_ID,
            runId = runId,
            predictedScore = clampedPrediction,
            actualScore = actualScore,
            calibrationGap = gap,
            averageConfidence = avgConfidence,
            createdAtMillis = System.currentTimeMillis()
        )
        val rowId = calibDao.insert(record)
        val savedRecord = record.copy(id = rowId)
        val uid = cloudSync.syncCalibrationRecord(savedRecord)
        savedRecord to uid
    }

    fun observeKnowledgeMap(): Flow<List<KnowledgeMapEntryEntity>> {
        return requireKnowledgeMapDao().observeAll()
    }

    suspend fun getKnowledgeMapSnapshot(): List<KnowledgeMapEntryEntity> = withContext(Dispatchers.IO) {
        requireKnowledgeMapDao().getAllSnapshot()
    }

    suspend fun getConfirmedUnitsSnapshot(): List<UnitEntity> = withContext(Dispatchers.IO) {
        val allUnits = unitDao.getUnitsSnapshot()
        allUnits.filter { it.isConfirmed }.ifEmpty { allUnits }
    }

    suspend fun buildAndSaveKnowledgeMapLocal(runId: String): List<KnowledgeMapEntryEntity> =
        withContext(Dispatchers.IO) {
            val units = getConfirmedUnitsSnapshot()
            val gradedAttempts = requireAttemptDao()
                .getAttemptsByRunSnapshot(runId)
                .filter { it.status == AttemptStatus.GRADED }
            val entries = ScorecardUtils.buildKnowledgeMapEntries(
                units = units,
                gradedAttempts = gradedAttempts
            )
            requireKnowledgeMapDao().replaceAll(entries)
            entries
        }

    suspend fun buildAndSyncKnowledgeMap(runId: String): Pair<List<KnowledgeMapEntryEntity>, String> =
        withContext(Dispatchers.IO) {
            val entries = buildAndSaveKnowledgeMapLocal(runId)
            val uid = cloudSync.syncKnowledgeMap(entries)
            entries to uid
        }

    suspend fun syncSavedKnowledgeMap(): String = withContext(Dispatchers.IO) {
        val entries = requireKnowledgeMapDao().getAllSnapshot()
        cloudSync.syncKnowledgeMap(entries)
    }

    suspend fun getCourseSnapshot(): CourseEntity? = withContext(Dispatchers.IO) {
        courseDao.getCourseSnapshot()
    }

    suspend fun getMaterialsSnapshot(): List<MaterialEntity> = withContext(Dispatchers.IO) {
        courseDao.getMaterialsSnapshot()
    }

    suspend fun getLatestStudyPlan(): Pair<PlanEntity, List<PlanDayEntity>>? =
        withContext(Dispatchers.IO) {
            val planDao = requireStudyPlanDao()
            val plan = planDao.getLatestPlan() ?: return@withContext null
            val days = planDao.getPlanDays(plan.id)
            plan to days
        }

    suspend fun generateTeachingSession(
        unit: UnitEntity,
        masteryStatus: String,
        attemptNumber: Int = 1,
        previousMisconception: String? = null,
        onProgress: (String) -> Unit = {}
    ): ActiveTeachingSession = withContext(Dispatchers.IO) {
        val dao = requireAttemptDao()
        val course = courseDao.getCourseSnapshot()
            ?: throw IllegalStateException("Please save your course in Step 1 first.")
        val materials = courseDao.getMaterialsSnapshot()
        if (materials.isEmpty()) {
            throw IllegalStateException("Please upload your course slides in Step 1 first.")
        }
        val matchedMaterial = DiagnosticSelectionUtils.matchMaterialForUnit(unit, materials)
        cloudSync.ensureSignedInUid()

        val requestedFormat = TeachingSessionParser.chooseAdaptiveFormat(
            masteryStatus = masteryStatus,
            attemptNumber = attemptNumber
        )
        val runId = "teach_${unit.id}_${UUID.randomUUID().toString().take(8)}"

        val validated = teachingService.generateAndValidateSession(
            courseTitle = course.title,
            unit = unit,
            material = matchedMaterial,
            masteryStatus = masteryStatus,
            requestedFormat = requestedFormat,
            runId = runId,
            attemptNumber = attemptNumber,
            previousMisconception = previousMisconception,
            onProgress = onProgress
        )

        val insertedId = dao.insertAttempt(validated.attemptDraft)
        ActiveTeachingSession(
            lesson = validated.lesson,
            attempt = validated.attemptDraft.copy(id = insertedId),
            matchedMaterialName = matchedMaterial.displayName
        )
    }

    suspend fun gradeAndSyncTeachingTask(
        attempt: AttemptEntity,
        unit: UnitEntity,
        planDayId: Long?,
        answer: String,
        confidence: Int,
        elapsedSeconds: Int
    ): TeachingTaskOutcome = withContext(Dispatchers.IO) {
        val dao = requireAttemptDao()
        val kmDao = requireKnowledgeMapDao()
        val courseTitle = courseDao.getCourseSnapshot()?.title.orEmpty().ifBlank { "Course" }

        val answeredAttempt = attempt.copy(
            studentAnswer = answer.trim(),
            confidenceBeforeAnswer = confidence.coerceIn(1, 5),
            elapsedSeconds = elapsedSeconds.coerceAtLeast(0),
            status = AttemptStatus.ANSWERED,
            completedAtMillis = System.currentTimeMillis()
        )
        dao.updateAttempt(answeredAttempt)

        val gradedAttempt = gradeAttemptsBatch(courseTitle, listOf(answeredAttempt)).first()
        dao.updateAttempt(gradedAttempt)

        val unitGradedAttempts = dao.getGradedAttemptsForUnit(unit.id)
        val updatedEntry = TeachingSessionParser.recomputeUnitKnowledgeMapEntry(
            unit = unit,
            gradedAttemptsForUnit = unitGradedAttempts
        )
        kmDao.upsert(updatedEntry)

        val passed = ScorecardUtils.effectiveScore(gradedAttempt) >= 0.7
        val markedPlanDone = if (passed) {
            markPlanCompletedForUnit(unitId = unit.id, planDayId = planDayId)
        } else {
            false
        }

        var syncedUid: String? = null
        var syncError: String? = null
        try {
            syncedUid = syncTeachingOutcomeToCloud(gradedAttempt)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            syncError = e.localizedMessage ?: e.javaClass.simpleName
        }

        TeachingTaskOutcome(
            gradedAttempt = gradedAttempt,
            updatedKnowledgeEntry = updatedEntry,
            passed = passed,
            markedPlanDone = markedPlanDone,
            syncedUid = syncedUid,
            syncError = syncError
        )
    }

    suspend fun syncTeachingOutcomeToCloud(attempt: AttemptEntity): String =
        withContext(Dispatchers.IO) {
            val uid = cloudSync.syncDiagnosticAttempts(listOf(attempt))
            val entries = requireKnowledgeMapDao().getAllSnapshot()
            if (entries.isNotEmpty()) {
                cloudSync.syncKnowledgeMap(entries)
            }
            val latestPlan = studyPlanDao?.let { dao ->
                val plan = dao.getLatestPlan() ?: return@let null
                plan to dao.getPlanDays(plan.id)
            }
            if (latestPlan != null) {
                cloudSync.syncStudyPlan(latestPlan.first, latestPlan.second)
            }
            uid
        }

    suspend fun generateAndSaveStudyPlanLocal(
        dailyStudyHours: Double,
        useLearnerOverride: Boolean = false
    ): GeneratedStudyPlan = withContext(Dispatchers.IO) {
        val course = courseDao.getCourseSnapshot()
            ?: throw IllegalStateException("Please save your course and exam date in Step 1 first.")
        val units = getConfirmedUnitsSnapshot()
        if (units.isEmpty()) {
            throw IllegalStateException("Please confirm your syllabus units in Step 2 first.")
        }

        val knowledgeMapEntries = ensureKnowledgeMapEntries(units)
        val generated = StudyPlanGenerator.generatePlan(
            units = units,
            knowledgeMapEntries = knowledgeMapEntries,
            examDateUtcMillis = course.examDateUtcMillis,
            todayUtcMidnight = todayUtcMidnightMillis(),
            dailyStudyHours = dailyStudyHours,
            useLearnerOverride = useLearnerOverride
        )

        val (savedPlan, savedDays) = requireStudyPlanDao().replaceActivePlan(
            plan = generated.plan,
            days = generated.days
        )
        generated.copy(plan = savedPlan, days = savedDays)
    }

    suspend fun syncActiveStudyPlan(): String = withContext(Dispatchers.IO) {
        val latest = getLatestStudyPlan()
            ?: throw IllegalStateException("Build a study plan before syncing.")
        cloudSync.syncStudyPlan(latest.first, latest.second)
    }

    suspend fun getLatestSessionContract(): SessionContractEntity? = withContext(Dispatchers.IO) {
        requireSessionContractDao().getLatestSession()
    }

    suspend fun getActiveSessionContract(): SessionContractEntity? = withContext(Dispatchers.IO) {
        requireSessionContractDao().getActiveSession()
    }

    suspend fun getRecentSessionContracts(): List<SessionContractEntity> = withContext(Dispatchers.IO) {
        requireSessionContractDao().getRecentSessions()
    }

    suspend fun getSessionContractById(id: Long): SessionContractEntity? = withContext(Dispatchers.IO) {
        requireSessionContractDao().getSessionById(id)
    }

    suspend fun createSessionContract(
        unit: UnitEntity,
        allUnits: List<UnitEntity>,
        planDay: PlanDayEntity?,
        targetSummary: String,
        durationMinutes: Int,
        isForceMode: Boolean
    ): Pair<SessionContractEntity, Pair<String?, String?>> = withContext(Dispatchers.IO) {
        val dao = requireSessionContractDao()
        val now = System.currentTimeMillis()
        val safeMinutes = durationMinutes.coerceIn(5, 180)
        val cost = SessionContractUtils.computeExamPointCost(unit, allUnits)
        val safeTarget = targetSummary.trim()
            .ifEmpty { SessionContractUtils.buildDefaultTargetSummary(unit, planDay) }
            .take(400)

        val draft = SessionContractEntity(
            courseId = CourseEntity.SINGLE_COURSE_ID,
            unitId = unit.id,
            unitCode = unit.code.trim().take(20),
            unitName = unit.name.trim().ifEmpty { "Syllabus Unit" }.take(250),
            planDayId = planDay?.id,
            targetSummary = safeTarget,
            plannedStartMillis = now,
            plannedEndMillis = SessionContractUtils.computePlannedEndMillis(now, safeMinutes),
            durationMinutes = safeMinutes,
            examPointCost = cost.points,
            costBasis = cost.basis.take(300),
            isForceMode = isForceMode,
            status = SessionStatus.PLANNED,
            exitReason = null,
            endedAtMillis = null,
            createdAtMillis = now
        )
        val newId = dao.insertSession(draft)
        val saved = draft.copy(id = newId)
        val syncResult = syncSessionSafely(saved, alsoSyncPlan = false)
        saved to syncResult
    }

    suspend fun activateSessionContract(
        sessionId: Long
    ): Pair<SessionContractEntity, Pair<String?, String?>> = withContext(Dispatchers.IO) {
        val dao = requireSessionContractDao()
        val existing = dao.getSessionById(sessionId)
            ?: throw IllegalStateException("Session contract not found.")
        val now = System.currentTimeMillis()
        val activated = existing.copy(
            plannedStartMillis = now,
            plannedEndMillis = SessionContractUtils.computePlannedEndMillis(now, existing.durationMinutes),
            status = SessionStatus.ACTIVE,
            exitReason = null,
            endedAtMillis = null
        )
        dao.updateSession(activated)
        val syncResult = syncSessionSafely(activated, alsoSyncPlan = false)
        activated to syncResult
    }

    suspend fun completeSessionContract(
        session: SessionContractEntity,
        markPlanDayDone: Boolean = true
    ): Pair<SessionContractEntity, Pair<String?, String?>> = withContext(Dispatchers.IO) {
        val dao = requireSessionContractDao()
        val now = System.currentTimeMillis()
        val completed = session.copy(
            status = SessionStatus.COMPLETED,
            exitReason = null,
            endedAtMillis = now
        )
        dao.updateSession(completed)
        val markedPlan = if (markPlanDayDone) {
            markPlanCompletedForUnit(unitId = completed.unitId, planDayId = completed.planDayId)
        } else {
            false
        }
        val syncResult = syncSessionSafely(completed, alsoSyncPlan = markedPlan)
        completed to syncResult
    }

    suspend fun exitSessionContractEarly(
        session: SessionContractEntity,
        exitReason: String
    ): Pair<SessionContractEntity, Pair<String?, String?>> = withContext(Dispatchers.IO) {
        val dao = requireSessionContractDao()
        val now = System.currentTimeMillis()
        val cleanReason = exitReason.trim().ifEmpty { "Exited early by student" }.take(400)
        val exited = session.copy(
            status = SessionStatus.EXITED_EARLY,
            exitReason = cleanReason,
            endedAtMillis = now
        )
        dao.updateSession(exited)
        val syncResult = syncSessionSafely(exited, alsoSyncPlan = false)
        exited to syncResult
    }

    suspend fun syncSessionContract(session: SessionContractEntity): String =
        withContext(Dispatchers.IO) {
            cloudSync.syncSessionContract(session)
        }

    private suspend fun markPlanCompletedForUnit(unitId: Long, planDayId: Long?): Boolean {
        val planDao = studyPlanDao ?: return false
        var marked = false
        if (planDayId != null) {
            planDao.updatePlanDayCompleted(planDayId, true)
            marked = true
        }
        val latestPlan = planDao.getLatestPlan()
        if (latestPlan != null) {
            val hasMatchingUnitDay = planDao.getPlanDays(latestPlan.id).any { it.unitId == unitId }
            if (hasMatchingUnitDay) {
                planDao.updateUnitPlanDaysCompleted(latestPlan.id, unitId, true)
                marked = true
            }
        }
        return marked
    }

    private suspend fun syncSessionSafely(
        session: SessionContractEntity,
        alsoSyncPlan: Boolean
    ): Pair<String?, String?> {
        return try {
            val uid = cloudSync.syncSessionContract(session)
            if (alsoSyncPlan) {
                val latestPlan = studyPlanDao?.let { dao ->
                    val plan = dao.getLatestPlan() ?: return@let null
                    plan to dao.getPlanDays(plan.id)
                }
                if (latestPlan != null) {
                    cloudSync.syncStudyPlan(latestPlan.first, latestPlan.second)
                }
            }
            uid to null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            null to (e.localizedMessage ?: e.javaClass.simpleName)
        }
    }

    private suspend fun ensureKnowledgeMapEntries(units: List<UnitEntity>): List<KnowledgeMapEntryEntity> {
        val kmDao = knowledgeMapDao
        val existing = kmDao?.getAllSnapshot().orEmpty()
        if (existing.size == units.size && existing.map { it.unitId }.toSet() == units.map { it.id }.toSet()) {
            return existing
        }
        val latestAttempts = attemptDao?.let { dao ->
            val runId = dao.getLatestRunId(AttemptKind.DIAGNOSTIC)
            if (runId != null) {
                dao.getAttemptsByRunSnapshot(runId).filter { it.status == AttemptStatus.GRADED }
            } else {
                emptyList()
            }
        }.orEmpty()
        val built = ScorecardUtils.buildKnowledgeMapEntries(units = units, gradedAttempts = latestAttempts)
        kmDao?.replaceAll(built)
        return built
    }

    private fun requireAttemptDao(): AttemptDao {
        return requireNotNull(attemptDao) { "AttemptDao is required for diagnostic operations." }
    }

    private fun requireCalibrationDao(): CalibrationDao {
        return requireNotNull(calibrationDao) { "CalibrationDao is required for calibration operations." }
    }

    private fun requireKnowledgeMapDao(): KnowledgeMapDao {
        return requireNotNull(knowledgeMapDao) { "KnowledgeMapDao is required for knowledge map operations." }
    }

    private fun requireStudyPlanDao(): StudyPlanDao {
        return requireNotNull(studyPlanDao) { "StudyPlanDao is required for study plan operations." }
    }

    private fun requireSessionContractDao(): SessionContractDao {
        return requireNotNull(sessionContractDao) { "SessionContractDao is required for session contracts." }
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
