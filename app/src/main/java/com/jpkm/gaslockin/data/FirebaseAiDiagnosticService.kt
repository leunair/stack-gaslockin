package com.jpkm.gaslockin.data

import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class FirebaseAiDiagnosticService(
    private val router: FirebaseAiModelRouter = FirebaseAiModelRouter()
) {

    suspend fun generateAndValidateDiagnostic(
        courseTitle: String,
        runId: String,
        plannedItems: List<PlannedDiagnosticItem>,
        timeLimitSeconds: Int,
        onProgress: (String) -> Unit = {}
    ): List<AttemptEntity> = generateAndValidateRun(
        courseTitle = courseTitle,
        runId = runId,
        kind = AttemptKind.DIAGNOSTIC,
        seedPrefix = "q",
        plannedItems = plannedItems,
        timeLimitSeconds = timeLimitSeconds,
        previousPromptsByUnitCode = emptyMap(),
        onProgress = onProgress
    )

    suspend fun generateAndValidateRetake(
        courseTitle: String,
        runId: String,
        plannedItems: List<PlannedDiagnosticItem>,
        previousPromptsByUnitCode: Map<String, List<String>>,
        timeLimitSeconds: Int,
        onProgress: (String) -> Unit = {}
    ): List<AttemptEntity> = generateAndValidateRun(
        courseTitle = courseTitle,
        runId = runId,
        kind = AttemptKind.RETAKE,
        seedPrefix = "r",
        plannedItems = plannedItems,
        timeLimitSeconds = timeLimitSeconds,
        previousPromptsByUnitCode = previousPromptsByUnitCode,
        onProgress = onProgress
    )

    private suspend fun generateAndValidateRun(
        courseTitle: String,
        runId: String,
        kind: String,
        seedPrefix: String,
        plannedItems: List<PlannedDiagnosticItem>,
        timeLimitSeconds: Int,
        previousPromptsByUnitCode: Map<String, List<String>>,
        onProgress: (String) -> Unit
    ): List<AttemptEntity> = withContext(Dispatchers.IO) {
        require(plannedItems.isNotEmpty()) {
            "At least one confirmed syllabus unit is required to create questions."
        }

        val groupedByMaterial = linkedMapOf<Long, MutableList<PlannedDiagnosticItem>>()
        for (item in plannedItems) {
            groupedByMaterial.getOrPut(item.material.id) { mutableListOf() }.add(item)
        }

        val generationSession = router.newPrimarySession()
        val validationSession = router.newFastSession()
        val totalFiles = groupedByMaterial.size
        val validatedByOrderIndex = linkedMapOf<Int, ValidatedDraft>()

        groupedByMaterial.entries.forEachIndexed { fileIdx, (_, itemsInFile) ->
            val material = itemsInFile.first().material
            val prepared = DocumentExtractor.prepareMaterial(material)

            onProgress(
                "Generating question(s) from file ${fileIdx + 1} of $totalFiles: ${material.displayName} (${generationSession.currentPreferredModel})..."
            )
            val initialDrafts = generateDraftsForMaterial(
                session = generationSession,
                courseTitle = courseTitle,
                kind = kind,
                runId = runId,
                material = material,
                prepared = prepared,
                items = itemsInFile,
                previousPromptsByUnitCode = previousPromptsByUnitCode,
                rejectionNotes = emptyMap(),
                onProgress = onProgress
            )

            val retryTargets = mutableListOf<PlannedDiagnosticItem>()
            val rejectionNotes = mutableMapOf<String, String>()

            if (initialDrafts.isNotEmpty()) {
                delay(FirebaseAiModelRouter.INTER_REQUEST_DELAY_MILLIS)
                onProgress(
                    "Validating question(s) against file ${fileIdx + 1} of $totalFiles: ${material.displayName} (${validationSession.currentPreferredModel})..."
                )
                val validations = validateDraftsForMaterial(
                    session = validationSession,
                    courseTitle = courseTitle,
                    material = material,
                    prepared = prepared,
                    drafts = initialDrafts,
                    onProgress = onProgress
                )
                val validationByCode = validations.associateBy { it.unitCode.uppercase() }

                for (planned in itemsInFile) {
                    val key = planned.unit.code.uppercase()
                    val draft = initialDrafts.firstOrNull { it.unitCode.equals(planned.unit.code, ignoreCase = true) }
                    val validation = validationByCode[key]
                    if (draft != null && validation?.isValid == true) {
                        validatedByOrderIndex[planned.orderIndex] = ValidatedDraft(
                            planned = planned,
                            draft = draft,
                            validationNote = validation.reason
                        )
                    } else {
                        retryTargets.add(planned)
                        if (validation != null && !validation.isValid) {
                            rejectionNotes[planned.unit.code] = validation.reason
                        }
                    }
                }
            } else {
                retryTargets.addAll(itemsInFile)
            }

            if (retryTargets.isNotEmpty()) {
                delay(FirebaseAiModelRouter.INTER_REQUEST_DELAY_MILLIS)
                onProgress(
                    "Refining ${retryTargets.size} question(s) from file ${fileIdx + 1} of $totalFiles: ${material.displayName} (${generationSession.currentPreferredModel})..."
                )
                val retryDrafts = generateDraftsForMaterial(
                    session = generationSession,
                    courseTitle = courseTitle,
                    kind = kind,
                    runId = runId,
                    material = material,
                    prepared = prepared,
                    items = retryTargets,
                    previousPromptsByUnitCode = previousPromptsByUnitCode,
                    rejectionNotes = rejectionNotes,
                    onProgress = onProgress
                )

                if (retryDrafts.isNotEmpty()) {
                    delay(FirebaseAiModelRouter.INTER_REQUEST_DELAY_MILLIS)
                    onProgress(
                        "Re-validating refined question(s) for ${material.displayName} (${validationSession.currentPreferredModel})..."
                    )
                    val retryValidations = validateDraftsForMaterial(
                        session = validationSession,
                        courseTitle = courseTitle,
                        material = material,
                        prepared = prepared,
                        drafts = retryDrafts,
                        onProgress = onProgress
                    )
                    val retryValidationByCode = retryValidations.associateBy { it.unitCode.uppercase() }

                    for (planned in retryTargets) {
                        val key = planned.unit.code.uppercase()
                        val draft = retryDrafts.firstOrNull { it.unitCode.equals(planned.unit.code, ignoreCase = true) }
                        val validation = retryValidationByCode[key]
                        if (draft != null && validation?.isValid == true) {
                            validatedByOrderIndex[planned.orderIndex] = ValidatedDraft(
                                planned = planned,
                                draft = draft,
                                validationNote = validation.reason
                            )
                        }
                    }
                }
            }

            if (fileIdx < totalFiles - 1) {
                delay(FirebaseAiModelRouter.INTER_REQUEST_DELAY_MILLIS)
            }
        }

        val now = System.currentTimeMillis()
        val orderedValidated = plannedItems.mapNotNull { validatedByOrderIndex[it.orderIndex] }
        if (orderedValidated.isEmpty()) {
            throw IllegalStateException(
                "No generated questions passed source validation against your uploaded files. Please tap Retry."
            )
        }

        orderedValidated.mapIndexed { idx, entry ->
            val draft = entry.draft
            val unit = entry.planned.unit
            AttemptEntity(
                courseId = CourseEntity.SINGLE_COURSE_ID,
                runId = runId,
                kind = kind,
                unitId = unit.id,
                unitCode = unit.code,
                unitName = unit.name,
                orderIndex = idx,
                format = draft.format,
                prompt = draft.prompt,
                optionsJson = DiagnosticParser.optionsToJson(draft.options),
                correctAnswer = draft.correctAnswer,
                acceptableAnswersJson = DiagnosticParser.stringListToJson(draft.acceptableAnswers),
                rubric = draft.rubric,
                sourceReference = draft.sourceReference,
                isValidated = true,
                validationNote = entry.validationNote,
                seed = "$runId-$seedPrefix${idx + 1}".take(100),
                timeLimitSeconds = timeLimitSeconds,
                status = AttemptStatus.PENDING,
                createdAtMillis = now
            )
        }
    }

    suspend fun gradeOpenResponses(
        courseTitle: String,
        itemsToGrade: List<AttemptEntity>
    ): Map<Long, ShortAnswerGradeResult> = withContext(Dispatchers.IO) {
        if (itemsToGrade.isEmpty()) return@withContext emptyMap()

        val itemsArray = JSONArray()
        for (item in itemsToGrade) {
            itemsArray.put(
                JSONObject().apply {
                    put("attempt_id", item.id)
                    put("format", item.format)
                    put("prompt", item.prompt)
                    put("expected_answer", item.correctAnswer)
                    put("rubric", item.rubric)
                    put("source_reference", item.sourceReference)
                    put("student_answer", item.studentAnswer.orEmpty())
                }
            )
        }

        val promptText = """
            You are a fair university exam grader for "$courseTitle".
            Grade each student response strictly against the provided expected_answer and rubric.
            Rules:
            - Accept equivalent phrasing, minor spelling mistakes, or Indonesian/English scientific equivalents when the core concept is clearly right.
            - For FILL_BLANK items, accept mathematically or chemically equivalent notations/units if accurate.
            - For SHORT_ANSWER items, assign score_fraction of 1.0 (fully correct), 0.5 (partially correct: right key idea but missing part), or 0.0 (incorrect or blank).
            - Mark is_correct = true when score_fraction >= 0.7.
            - Write concise feedback (1 sentence) in the same language as the question/student answer.

            Items to grade:
            ${itemsArray.toString(2)}

            Return ONLY a single valid JSON object:
            {
              "grades": [
                {
                  "attempt_id": 1,
                  "is_correct": true,
                  "score_fraction": 1.0,
                  "feedback": "Concise explanation"
                }
              ]
            }
        """.trimIndent()

        val fastSession = router.newFastSession()
        val (_, response) = router.generateJsonWithFallback(
            session = fastSession,
            temperature = 0.1f,
            promptContent = content { text(promptText) }
        )
        val rawText = response.text.orEmpty()
        DiagnosticParser.parseShortAnswerGradesJson(rawText).associateBy { it.attemptId }
    }

    private suspend fun generateDraftsForMaterial(
        session: StickyModelFallback<GenerateContentResponse>,
        courseTitle: String,
        kind: String,
        runId: String,
        material: MaterialEntity,
        prepared: PreparedMaterial,
        items: List<PlannedDiagnosticItem>,
        previousPromptsByUnitCode: Map<String, List<String>>,
        rejectionNotes: Map<String, String>,
        onProgress: (String) -> Unit
    ): List<GeneratedQuestionDraft> {
        val promptContent = content {
            text(
                buildGenerationPrompt(
                    courseTitle = courseTitle,
                    kind = kind,
                    runId = runId,
                    material = material,
                    items = items,
                    previousPromptsByUnitCode = previousPromptsByUnitCode,
                    rejectionNotes = rejectionNotes
                )
            )
            attachPreparedMaterial(prepared)
        }
        val (_, response) = router.generateJsonWithFallback(
            session = session,
            temperature = 0.3f,
            promptContent = promptContent,
            onStatus = onProgress
        )
        val rawText = response.text.orEmpty()
        return DiagnosticParser.parseGeneratedQuestionsJson(rawText)
    }

    private suspend fun validateDraftsForMaterial(
        session: StickyModelFallback<GenerateContentResponse>,
        courseTitle: String,
        material: MaterialEntity,
        prepared: PreparedMaterial,
        drafts: List<GeneratedQuestionDraft>,
        onProgress: (String) -> Unit
    ): List<QuestionValidationResult> {
        val draftsArray = JSONArray()
        for (draft in drafts) {
            draftsArray.put(
                JSONObject().apply {
                    put("unit_code", draft.unitCode)
                    put("format", draft.format)
                    put("prompt", draft.prompt)
                    put("options", JSONArray(draft.options))
                    put("correct_answer", draft.correctAnswer)
                    put("acceptable_answers", JSONArray(draft.acceptableAnswers))
                    put("rubric", draft.rubric)
                    put("source_reference", draft.sourceReference)
                }
            )
        }

        val promptContent = content {
            text(buildValidationPrompt(courseTitle, material.displayName, draftsArray.toString(2)))
            attachPreparedMaterial(prepared)
        }
        val (_, response) = router.generateJsonWithFallback(
            session = session,
            temperature = 0.1f,
            promptContent = promptContent,
            onStatus = onProgress
        )
        val rawText = response.text.orEmpty()
        return DiagnosticParser.parseValidationResultsJson(rawText)
    }

    private fun buildGenerationPrompt(
        courseTitle: String,
        kind: String,
        runId: String,
        material: MaterialEntity,
        items: List<PlannedDiagnosticItem>,
        previousPromptsByUnitCode: Map<String, List<String>>,
        rejectionNotes: Map<String, String>
    ): String {
        val isRetake = kind == AttemptKind.RETAKE
        val targetsText = items.joinToString("\n") { item ->
            val priorText = if (isRetake) {
                val priors = previousPromptsByUnitCode[item.unit.code].orEmpty()
                if (priors.isNotEmpty()) {
                    " | Prior question(s) NOT to repeat: ${priors.joinToString(" ; ").take(350)}"
                } else {
                    ""
                }
            } else {
                ""
            }
            val retryReason = rejectionNotes[item.unit.code]?.let { " | Previous issue to fix: $it" }.orEmpty()
            "- unit_code=${item.unit.code} | unit_name=\"${item.unit.name}\" | source=\"${item.unit.sourceReference}\" | requested_format=${item.format}$priorText$retryReason"
        }

        val retakeDirective = if (isRetake) {
            """
            NEW-SEED RETAKE RULES (seed=$runId):
            - Test the SAME core syllabus concepts at the SAME fixed exam difficulty (NEVER make questions easier).
            - Use FRESH numbers, DIFFERENT scenarios/examples, and DIFFERENT wording from any prior question(s) listed above.
            """.trimIndent()
        } else {
            ""
        }

        val roleLabel = if (isRetake) "new-seed exam retake author" else "diagnostic test author"

        return """
            You are an academic $roleLabel for the university course "$courseTitle".
            Generate EXACTLY ONE question for EACH target syllabus unit below using ONLY the attached uploaded file "${material.displayName}".

            Targets:
            $targetsText

            $retakeDirective

            Strict Rules:
            1. Source-bound ONLY: Every question and its correct answer MUST be 100% answerable from facts, formulas, definitions, or examples explicitly present in the attached file "${material.displayName}". Do NOT rely on outside facts not taught in this file.
            2. One concept per question: Test only the single named unit cleanly, without giving away the answer inside another question.
            3. Format matching: Each object MUST use the exact `requested_format` listed above:
               - MULTIPLE_CHOICE: Provide 4 plausible, distinct choices in `options` (plain choice text, no "A." prefix needed) and set `correct_answer` to `"A"`, `"B"`, `"C"`, or `"D"`. Distractors must reflect realistic student misconceptions from the material.
               - FILL_BLANK: Use `___` in `prompt` where one concise term, value, formula, or phrase is expected. Leave `options` empty `[]`, set concise `correct_answer`, and list valid synonyms/notations in `acceptable_answers`.
               - SHORT_ANSWER: Ask a concise 1–2 sentence conceptual or calculation question. Leave `options` empty `[]`, provide a model `correct_answer`, and write a clear 1-sentence `rubric` describing what earns full vs partial credit.
            4. Language fidelity: Match the language and technical terms used in "${material.displayName}" (for example, keep Indonesian prose with standard chemistry/technical terms as written in the slides).
            5. Citation: Set `source_reference` to "${material.displayName}" plus the exact slide or page number(s) that prove the answer.

            Return ONLY a single valid JSON object:
            {
              "questions": [
                {
                  "unit_code": "U1",
                  "format": "MULTIPLE_CHOICE",
                  "prompt": "Question text...",
                  "options": ["Option 1", "Option 2", "Option 3", "Option 4"],
                  "correct_answer": "A",
                  "acceptable_answers": [],
                  "rubric": "Slide X states...",
                  "source_reference": "${material.displayName}, slide 3"
                }
              ]
            }
        """.trimIndent()
    }

    private fun buildValidationPrompt(
        courseTitle: String,
        materialName: String,
        draftsJson: String
    ): String {
        return """
            You are a strict academic quality auditor for "$courseTitle".
            Audit each drafted diagnostic question below against ONLY the attached file "$materialName".

            Drafted questions JSON:
            $draftsJson

            Mark `"is_valid": true` ONLY if ALL of these hold strictly according to "$materialName":
            1. Answerable from source alone: Everything needed to answer the question unambiguously appears in "$materialName".
            2. Accurate answer key: `correct_answer` (and MCQ options / `rubric`) is factually right per "$materialName", with no ambiguous or second-best valid MCQ option.
            3. Valid source citation: `source_reference` plausibly matches content in "$materialName".

            If any condition fails, set `"is_valid": false` and state the exact gap in `"reason"`.

            Return ONLY a single valid JSON object:
            {
              "validations": [
                {
                  "unit_code": "U1",
                  "is_valid": true,
                  "reason": "Verified directly on slide 3"
                }
              ]
            }
        """.trimIndent()
    }

    private data class ValidatedDraft(
        val planned: PlannedDiagnosticItem,
        val draft: GeneratedQuestionDraft,
        val validationNote: String
    )
}
