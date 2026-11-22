package com.jpkm.gaslockin.data

import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.content
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class ValidatedTeachingSessionDraft(
    val lesson: WorkedExampleLesson,
    val attemptDraft: AttemptEntity
)

class FirebaseAiTeachingService(
    private val router: FirebaseAiModelRouter = FirebaseAiModelRouter()
) {

    suspend fun generateAndValidateSession(
        courseTitle: String,
        unit: UnitEntity,
        material: MaterialEntity,
        masteryStatus: String,
        requestedFormat: String,
        runId: String,
        attemptNumber: Int,
        previousMisconception: String? = null,
        onProgress: (String) -> Unit = {}
    ): ValidatedTeachingSessionDraft = withContext(Dispatchers.IO) {
        val prepared = DocumentExtractor.prepareMaterial(material)
        val generationSession = router.newPrimarySession()
        val validationSession = router.newFastSession()
        val promptUnitCode = unit.code.trim().ifEmpty { "U${unit.id}" }.take(20)
        val fallbackSource = unit.sourceReference.trim().ifEmpty { material.displayName }.take(250)

        var rejectionNote: String? = null

        for (pass in 0..1) {
            if (pass == 0) {
                onProgress(
                    "Preparing worked example & practice task from ${material.displayName} (${generationSession.currentPreferredModel})..."
                )
            } else {
                delay(FirebaseAiModelRouter.INTER_REQUEST_DELAY_MILLIS)
                onProgress(
                    "Refining practice task against ${material.displayName} (${generationSession.currentPreferredModel})..."
                )
            }

            val draft = generateSessionDraft(
                session = generationSession,
                courseTitle = courseTitle,
                unit = unit,
                promptUnitCode = promptUnitCode,
                fallbackSource = fallbackSource,
                material = material,
                prepared = prepared,
                masteryStatus = masteryStatus,
                requestedFormat = requestedFormat,
                attemptNumber = attemptNumber,
                previousMisconception = previousMisconception,
                rejectionNote = rejectionNote,
                onProgress = onProgress
            )

            if (draft == null) {
                rejectionNote = "Previous output did not follow the required JSON schema for lesson and practice_task."
                continue
            }

            delay(FirebaseAiModelRouter.INTER_REQUEST_DELAY_MILLIS)
            onProgress(
                "Checking practice task against ${material.displayName} (${validationSession.currentPreferredModel})..."
            )
            val validation = validateTaskAgainstMaterial(
                session = validationSession,
                courseTitle = courseTitle,
                materialName = material.displayName,
                prepared = prepared,
                task = draft.task,
                onProgress = onProgress
            )

            if (validation?.isValid == true) {
                val safeUnitName = unit.name.trim().ifEmpty { "Syllabus Unit" }.take(250)
                val safeRunId = runId.trim().ifEmpty { "teach_${System.currentTimeMillis()}" }.take(80)
                val safeSeed = "$safeRunId-a${attemptNumber.coerceAtLeast(1)}".take(100)
                val attemptEntity = AttemptEntity(
                    courseId = CourseEntity.SINGLE_COURSE_ID,
                    runId = safeRunId,
                    kind = AttemptKind.SESSION_TASK,
                    unitId = unit.id,
                    unitCode = unit.code.trim().take(20),
                    unitName = safeUnitName,
                    orderIndex = 0,
                    format = draft.task.format,
                    prompt = draft.task.prompt,
                    optionsJson = DiagnosticParser.optionsToJson(draft.task.options),
                    correctAnswer = draft.task.correctAnswer,
                    acceptableAnswersJson = DiagnosticParser.stringListToJson(draft.task.acceptableAnswers),
                    rubric = draft.task.rubric,
                    sourceReference = draft.task.sourceReference,
                    isValidated = true,
                    validationNote = validation.reason.take(400),
                    seed = safeSeed,
                    timeLimitSeconds = 0,
                    status = AttemptStatus.PENDING,
                    createdAtMillis = System.currentTimeMillis()
                )
                return@withContext ValidatedTeachingSessionDraft(
                    lesson = draft.lesson,
                    attemptDraft = attemptEntity
                )
            }

            rejectionNote = validation?.reason?.take(300)
                ?: "Validation check did not confirm the task is strictly answerable from ${material.displayName}."
        }

        throw IllegalStateException(
            "Could not validate a practice task against ${material.displayName}. Please tap Retry."
        )
    }

    private suspend fun generateSessionDraft(
        session: StickyModelFallback<GenerateContentResponse>,
        courseTitle: String,
        unit: UnitEntity,
        promptUnitCode: String,
        fallbackSource: String,
        material: MaterialEntity,
        prepared: PreparedMaterial,
        masteryStatus: String,
        requestedFormat: String,
        attemptNumber: Int,
        previousMisconception: String?,
        rejectionNote: String?,
        onProgress: (String) -> Unit
    ): GeneratedTeachingSessionDraft? {
        val promptText = buildTeachingPrompt(
            courseTitle = courseTitle,
            unit = unit,
            promptUnitCode = promptUnitCode,
            materialName = material.displayName,
            masteryStatus = masteryStatus,
            requestedFormat = requestedFormat,
            attemptNumber = attemptNumber,
            previousMisconception = previousMisconception,
            rejectionNote = rejectionNote
        )
        val promptContent = content {
            text(promptText)
            attachPreparedMaterial(prepared)
        }
        val (_, response) = router.generateJsonWithFallback(
            session = session,
            temperature = 0.35f,
            promptContent = promptContent,
            onStatus = onProgress
        )
        return TeachingSessionParser.parseTeachingSessionJson(
            rawText = response.text.orEmpty(),
            fallbackUnitCode = promptUnitCode,
            fallbackSourceReference = fallbackSource
        )
    }

    private suspend fun validateTaskAgainstMaterial(
        session: StickyModelFallback<GenerateContentResponse>,
        courseTitle: String,
        materialName: String,
        prepared: PreparedMaterial,
        task: GeneratedQuestionDraft,
        onProgress: (String) -> Unit
    ): QuestionValidationResult? {
        val draftsArray = JSONArray().put(
            JSONObject().apply {
                put("unit_code", task.unitCode)
                put("format", task.format)
                put("prompt", task.prompt)
                put("options", JSONArray(task.options))
                put("correct_answer", task.correctAnswer)
                put("acceptable_answers", JSONArray(task.acceptableAnswers))
                put("rubric", task.rubric)
                put("source_reference", task.sourceReference)
            }
        )
        val promptContent = content {
            text(buildValidationPrompt(courseTitle, materialName, draftsArray.toString(2)))
            attachPreparedMaterial(prepared)
        }
        val (_, response) = router.generateJsonWithFallback(
            session = session,
            temperature = 0.1f,
            promptContent = promptContent,
            onStatus = onProgress
        )
        val results = DiagnosticParser.parseValidationResultsJson(response.text.orEmpty())
        return results.firstOrNull { it.unitCode.equals(task.unitCode, ignoreCase = true) }
            ?: results.firstOrNull()
    }

    private fun buildTeachingPrompt(
        courseTitle: String,
        unit: UnitEntity,
        promptUnitCode: String,
        materialName: String,
        masteryStatus: String,
        requestedFormat: String,
        attemptNumber: Int,
        previousMisconception: String?,
        rejectionNote: String?
    ): String {
        val retryAnalogyRule = if (!previousMisconception.isNullOrBlank()) {
            """
            - Re-teach rule (attempt #$attemptNumber): The student missed the previous task. Their gap/feedback was: "${previousMisconception.take(300)}".
              Teach the idea using a DIFFERENT analogy, perspective, or concrete breakdown — do NOT repeat the exact same explanation or numbers.
            """.trimIndent()
        } else {
            ""
        }
        val fixRule = if (!rejectionNote.isNullOrBlank()) {
            "- Previous draft issue to fix: $rejectionNote"
        } else {
            ""
        }

        return """
            You are a focused 1-to-1 university tutor for "$courseTitle".
            Teach ONLY this single syllabus unit using ONLY the attached uploaded file "$materialName":
            - unit_code: "$promptUnitCode"
            - unit_name: "${unit.name}"
            - source_hint: "${unit.sourceReference}"
            - current_mastery: "$masteryStatus"

            Part 1 — Worked Example (`lesson`):
            - Keep `concept_summary` clear, friendly, and brief (<= 200 words, never a wall of text).
            - Give ONE concrete `worked_example_title` and 3–5 step-by-step `worked_example_steps` using facts, equations, or examples directly from "$materialName".
            - Add one short `common_mistake_tip` highlighting what students often confuse on this topic.
            - Set `source_reference` to "$materialName" plus the exact slide or page number(s).
            $retryAnalogyRule

            Part 2 — Adaptive Practice Task (`practice_task`):
            - Create EXACTLY ONE source-bound practice question at fixed exam difficulty using FRESH numbers, scenario, or phrasing DIFFERENT from your worked example above (so the student cannot just copy the example).
            - Must use exact `format`: "$requestedFormat":
              - MULTIPLE_CHOICE: 4 plausible distinct choices in `options` (no "A." prefix needed) and `correct_answer` set to "A", "B", "C", or "D".
              - FILL_BLANK: Use `___` in `prompt`, empty `options` `[]`, concise `correct_answer`, and valid equivalents in `acceptable_answers`.
              - SHORT_ANSWER: Concise 1–2 sentence conceptual or calculation question, empty `options` `[]`, model `correct_answer`, and clear 1-sentence `rubric` for full vs partial credit.
            - Match the language and technical terms used in "$materialName".
            - Every fact needed to solve `practice_task` must come strictly from "$materialName".
            $fixRule

            Return ONLY a single valid JSON object:
            {
              "lesson": {
                "concept_summary": "Brief clear explanation (<= 200 words)...",
                "worked_example_title": "Worked Example: ...",
                "worked_example_steps": [
                  "Step 1: ...",
                  "Step 2: ...",
                  "Step 3: ..."
                ],
                "common_mistake_tip": "Watch out for...",
                "source_reference": "$materialName, slide 4"
              },
              "practice_task": {
                "unit_code": "$promptUnitCode",
                "format": "$requestedFormat",
                "prompt": "Fresh question text...",
                "options": [],
                "correct_answer": "...",
                "acceptable_answers": [],
                "rubric": "Slide 4 states...",
                "source_reference": "$materialName, slide 4"
              }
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
            Audit the drafted practice task below against ONLY the attached file "$materialName".

            Drafted task JSON:
            $draftsJson

            Mark `"is_valid": true` ONLY if ALL of these hold strictly according to "$materialName":
            1. Answerable from source alone: Everything needed to answer unambiguously appears in "$materialName".
            2. Accurate answer key: `correct_answer` (and MCQ options / `rubric`) is factually right per "$materialName", with no ambiguous or second-best valid MCQ option.
            3. Valid source citation: `source_reference` plausibly matches content in "$materialName".

            If any condition fails, set `"is_valid": false` and state the exact gap in `"reason"`.

            Return ONLY a single valid JSON object:
            {
              "validations": [
                {
                  "unit_code": "U1",
                  "is_valid": true,
                  "reason": "Verified directly on slide 4"
                }
              ]
            }
        """.trimIndent()
    }
}
