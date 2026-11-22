package com.jpkm.gaslockin.data

import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.Content
import com.google.firebase.ai.type.GenerateContentResponse
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.RequestOptions
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

class FirebaseAiDiagnosticService {

    private val generatorModel by lazy {
        createModel(temperature = 0.3f)
    }

    private val strictModel by lazy {
        createModel(temperature = 0.1f)
    }

    private fun createModel(temperature: Float): GenerativeModel {
        return Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = FirebaseAiExtractionService.MODEL_NAME,
            generationConfig = generationConfig {
                this.temperature = temperature
                responseMimeType = "application/json"
            },
            requestOptions = RequestOptions(timeoutInMillis = REQUEST_TIMEOUT_MILLIS)
        )
    }

    suspend fun generateAndValidateDiagnostic(
        courseTitle: String,
        runId: String,
        plannedItems: List<PlannedDiagnosticItem>,
        timeLimitSeconds: Int,
        onProgress: (String) -> Unit = {}
    ): List<AttemptEntity> = withContext(Dispatchers.IO) {
        require(plannedItems.isNotEmpty()) {
            "At least one confirmed syllabus unit is required to create a diagnostic test."
        }

        val groupedByMaterial = linkedMapOf<Long, MutableList<PlannedDiagnosticItem>>()
        for (item in plannedItems) {
            groupedByMaterial.getOrPut(item.material.id) { mutableListOf() }.add(item)
        }

        val totalFiles = groupedByMaterial.size
        val validatedByOrderIndex = linkedMapOf<Int, ValidatedDraft>()

        groupedByMaterial.entries.forEachIndexed { fileIdx, (_, itemsInFile) ->
            val material = itemsInFile.first().material
            val prepared = DocumentExtractor.prepareMaterial(material)

            onProgress("Generating question(s) from file ${fileIdx + 1} of $totalFiles: ${material.displayName}...")
            val initialDrafts = generateDraftsForMaterial(
                courseTitle = courseTitle,
                material = material,
                prepared = prepared,
                items = itemsInFile,
                rejectionNotes = emptyMap()
            )

            val retryTargets = mutableListOf<PlannedDiagnosticItem>()
            val rejectionNotes = mutableMapOf<String, String>()

            if (initialDrafts.isNotEmpty()) {
                delay(INTER_REQUEST_DELAY_MILLIS)
                onProgress("Validating question(s) against file ${fileIdx + 1} of $totalFiles: ${material.displayName}...")
                val validations = validateDraftsForMaterial(
                    courseTitle = courseTitle,
                    material = material,
                    prepared = prepared,
                    drafts = initialDrafts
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
                delay(INTER_REQUEST_DELAY_MILLIS)
                onProgress(
                    "Refining ${retryTargets.size} question(s) from file ${fileIdx + 1} of $totalFiles: ${material.displayName}..."
                )
                val retryDrafts = generateDraftsForMaterial(
                    courseTitle = courseTitle,
                    material = material,
                    prepared = prepared,
                    items = retryTargets,
                    rejectionNotes = rejectionNotes
                )

                if (retryDrafts.isNotEmpty()) {
                    delay(INTER_REQUEST_DELAY_MILLIS)
                    onProgress("Re-validating refined question(s) for ${material.displayName}...")
                    val retryValidations = validateDraftsForMaterial(
                        courseTitle = courseTitle,
                        material = material,
                        prepared = prepared,
                        drafts = retryDrafts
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
                delay(INTER_REQUEST_DELAY_MILLIS)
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
                kind = AttemptKind.DIAGNOSTIC,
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
                seed = "$runId-q${idx + 1}",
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

        val response = generateWithSingleRetry {
            strictModel.generateContent(content { text(promptText) })
        }
        val rawText = response.text.orEmpty()
        DiagnosticParser.parseShortAnswerGradesJson(rawText).associateBy { it.attemptId }
    }

    private suspend fun generateDraftsForMaterial(
        courseTitle: String,
        material: MaterialEntity,
        prepared: PreparedMaterial,
        items: List<PlannedDiagnosticItem>,
        rejectionNotes: Map<String, String>
    ): List<GeneratedQuestionDraft> {
        val promptContent = content {
            text(buildGenerationPrompt(courseTitle, material, items, rejectionNotes))
            attachPreparedMaterial(prepared)
        }
        val response = generateWithSingleRetry { generatorModel.generateContent(promptContent) }
        val rawText = response.text.orEmpty()
        return DiagnosticParser.parseGeneratedQuestionsJson(rawText)
    }

    private suspend fun validateDraftsForMaterial(
        courseTitle: String,
        material: MaterialEntity,
        prepared: PreparedMaterial,
        drafts: List<GeneratedQuestionDraft>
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
        val response = generateWithSingleRetry { strictModel.generateContent(promptContent) }
        val rawText = response.text.orEmpty()
        return DiagnosticParser.parseValidationResultsJson(rawText)
    }

    private fun Content.Builder.attachPreparedMaterial(item: PreparedMaterial) {
        val kindLabel = if (item.kind == MaterialKind.SLIDE) "SLIDE DECK" else "PAST PAPER"
        text("\n=== $kindLabel: ${item.displayName} ===")
        when (item) {
            is PreparedMaterial.BinaryInline -> inlineData(item.bytes, item.mimeType)
            is PreparedMaterial.ExtractedText -> text(item.text)
        }
    }

    private suspend fun generateWithSingleRetry(
        block: suspend () -> GenerateContentResponse
    ): GenerateContentResponse {
        try {
            return block()
        } catch (firstError: Exception) {
            val msg = (firstError.localizedMessage ?: firstError.javaClass.simpleName).lowercase()
            val shouldRetry = msg.contains("429") ||
                msg.contains("quota") ||
                msg.contains("rate") ||
                msg.contains("timeout") ||
                msg.contains("allotted time") ||
                msg.contains("high demand") ||
                msg.contains("overloaded") ||
                msg.contains("503") ||
                msg.contains("unavailable")
            if (!shouldRetry) throw firstError
            delay(RETRY_DELAY_MILLIS)
            return block()
        }
    }

    private fun buildGenerationPrompt(
        courseTitle: String,
        material: MaterialEntity,
        items: List<PlannedDiagnosticItem>,
        rejectionNotes: Map<String, String>
    ): String {
        val targetsText = items.joinToString("\n") { item ->
            val retryReason = rejectionNotes[item.unit.code]?.let { " | Previous issue to fix: $it" }.orEmpty()
            "- unit_code=${item.unit.code} | unit_name=\"${item.unit.name}\" | source=\"${item.unit.sourceReference}\" | requested_format=${item.format}$retryReason"
        }

        return """
            You are an academic diagnostic test author for the university course "$courseTitle".
            Generate EXACTLY ONE diagnostic question for EACH target syllabus unit below using ONLY the attached uploaded file "${material.displayName}".

            Targets:
            $targetsText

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

    companion object {
        private const val REQUEST_TIMEOUT_MILLIS = 240_000L
        private const val INTER_REQUEST_DELAY_MILLIS = 1_500L
        private const val RETRY_DELAY_MILLIS = 5_000L
    }
}
