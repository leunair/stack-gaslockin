package com.jpkm.gaslockin.data

import org.json.JSONArray
import org.json.JSONObject

data class WorkedExampleLesson(
    val conceptSummary: String,
    val workedExampleTitle: String,
    val workedExampleSteps: List<String>,
    val commonMistakeTip: String,
    val sourceReference: String
)

data class GeneratedTeachingSessionDraft(
    val lesson: WorkedExampleLesson,
    val task: GeneratedQuestionDraft
)

object TeachingSessionParser {

    private val FORMAT_ROTATION = listOf(
        QuestionFormat.MULTIPLE_CHOICE,
        QuestionFormat.FILL_BLANK,
        QuestionFormat.SHORT_ANSWER
    )

    fun chooseAdaptiveFormat(masteryStatus: String, attemptNumber: Int = 1): String {
        val baseFormat = when (masteryStatus) {
            MasteryStatus.SHAKY -> QuestionFormat.FILL_BLANK
            MasteryStatus.SOLID -> QuestionFormat.SHORT_ANSWER
            else -> QuestionFormat.MULTIPLE_CHOICE
        }
        val baseIdx = FORMAT_ROTATION.indexOf(baseFormat).coerceAtLeast(0)
        val safeAttempt = attemptNumber.coerceAtLeast(1)
        return FORMAT_ROTATION[(baseIdx + safeAttempt - 1) % FORMAT_ROTATION.size]
    }

    fun parseTeachingSessionJson(
        rawText: String,
        fallbackUnitCode: String,
        fallbackSourceReference: String
    ): GeneratedTeachingSessionDraft? {
        val root = extractJsonObject(rawText) ?: return null
        val lessonObj = root.optJSONObject("lesson") ?: root

        val conceptSummary = lessonObj.optString("concept_summary", "")
            .ifBlank { lessonObj.optString("conceptSummary", "") }
            .trim()
            .take(1500)
        if (conceptSummary.isEmpty()) return null

        val workedExampleTitle = lessonObj.optString("worked_example_title", "")
            .ifBlank { lessonObj.optString("workedExampleTitle", "") }
            .trim()
            .ifEmpty { "Worked Example" }
            .take(200)

        val steps = parseSteps(lessonObj)
        if (steps.isEmpty()) return null

        val commonMistakeTip = lessonObj.optString("common_mistake_tip", "")
            .ifBlank { lessonObj.optString("commonMistakeTip", "") }
            .trim()
            .take(500)

        val lessonSourceReference = lessonObj.optString("source_reference", "")
            .ifBlank { lessonObj.optString("sourceReference", "") }
            .trim()
            .ifEmpty { fallbackSourceReference.trim() }
            .ifEmpty { "Uploaded course material" }
            .take(250)

        val lesson = WorkedExampleLesson(
            conceptSummary = conceptSummary,
            workedExampleTitle = workedExampleTitle,
            workedExampleSteps = steps,
            commonMistakeTip = commonMistakeTip,
            sourceReference = lessonSourceReference
        )

        val rawTaskObj = root.optJSONObject("practice_task")
            ?: root.optJSONObject("practiceTask")
            ?: root.optJSONObject("task")
            ?: root.optJSONObject("question")
            ?: return null

        val taskCopy = JSONObject(rawTaskObj.toString())
        val existingCode = taskCopy.optString("unit_code", "")
            .ifBlank { taskCopy.optString("unitCode", "") }
            .trim()
        if (existingCode.isEmpty()) {
            taskCopy.put("unit_code", fallbackUnitCode.trim().ifEmpty { "U1" }.take(20))
        }

        val existingTaskSource = taskCopy.optString("source_reference", "")
            .ifBlank { taskCopy.optString("sourceReference", "") }
            .trim()
        if (existingTaskSource.isEmpty()) {
            taskCopy.put("source_reference", lessonSourceReference)
        }

        val wrappedJson = JSONObject()
            .put("questions", JSONArray().put(taskCopy))
            .toString()
        val parsedTask = DiagnosticParser.parseGeneratedQuestionsJson(wrappedJson).firstOrNull()
            ?: return null

        return GeneratedTeachingSessionDraft(
            lesson = lesson,
            task = parsedTask
        )
    }

    fun recomputeUnitKnowledgeMapEntry(
        unit: UnitEntity,
        gradedAttemptsForUnit: List<AttemptEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): KnowledgeMapEntryEntity {
        val graded = gradedAttemptsForUnit.filter { it.status == AttemptStatus.GRADED }
        return KnowledgeMapEntryEntity(
            unitId = unit.id,
            courseId = unit.courseId,
            unitCode = unit.code,
            unitName = unit.name,
            masteryStatus = ScorecardUtils.classifyMastery(graded),
            diagnosticAccuracy = averageScoreOrNull(graded),
            mcqAccuracy = averageScoreOrNull(graded.filter { it.format == QuestionFormat.MULTIPLE_CHOICE }),
            fillBlankAccuracy = averageScoreOrNull(graded.filter { it.format == QuestionFormat.FILL_BLANK }),
            shortAnswerAccuracy = averageScoreOrNull(graded.filter { it.format == QuestionFormat.SHORT_ANSWER }),
            attemptCount = graded.size,
            updatedAtMillis = nowMillis
        )
    }

    fun selectDefaultTeachingUnitId(
        planDays: List<PlanDayEntity>,
        units: List<UnitEntity>,
        knowledgeMap: Map<Long, KnowledgeMapEntryEntity>
    ): Long? {
        if (units.isEmpty()) return null
        val unitIds = units.map { it.id }.toSet()

        val scheduledUnitDays = planDays.filter { day ->
            day.unitId != null &&
                day.unitId in unitIds &&
                day.treatment != PlanTreatment.PENDING_TIME_LIMIT
        }

        if (scheduledUnitDays.isNotEmpty()) {
            val priorityComparator = compareBy<PlanDayEntity> { it.priorityRank }
                .thenBy { it.sortOrder }
                .thenBy { it.id }

            val firstIncomplete = scheduledUnitDays
                .filter { !it.isCompleted }
                .minWithOrNull(priorityComparator)
            if (firstIncomplete?.unitId != null) {
                return firstIncomplete.unitId
            }
            val firstScheduled = scheduledUnitDays.minWithOrNull(priorityComparator)
            if (firstScheduled?.unitId != null) {
                return firstScheduled.unitId
            }
        }

        return units.minWithOrNull(
            compareBy<UnitEntity> { unit ->
                weaknessRank(knowledgeMap[unit.id]?.masteryStatus ?: MasteryStatus.UNTESTED)
            }
                .thenByDescending { it.pastPaperWeight ?: -1 }
                .thenBy { it.sortOrder }
                .thenBy { it.id }
        )?.id
    }

    private fun weaknessRank(status: String): Int {
        return when (status) {
            MasteryStatus.NONE -> 0
            MasteryStatus.SHAKY -> 1
            MasteryStatus.UNTESTED -> 2
            MasteryStatus.SOLID -> 3
            else -> 2
        }
    }

    private fun averageScoreOrNull(attempts: List<AttemptEntity>): Double? {
        if (attempts.isEmpty()) return null
        return attempts.map { ScorecardUtils.effectiveScore(it) }.average().coerceIn(0.0, 1.0)
    }

    private fun parseSteps(lessonObj: JSONObject): List<String> {
        val array = lessonObj.optJSONArray("worked_example_steps")
            ?: lessonObj.optJSONArray("workedExampleSteps")
        if (array != null) {
            return buildList {
                for (i in 0 until array.length()) {
                    val step = array.optString(i, "").trim().take(500)
                    if (step.isNotEmpty()) add(step)
                }
            }
        }

        val rawString = lessonObj.optString("worked_example_steps", "")
            .ifBlank { lessonObj.optString("workedExampleSteps", "") }
        if (rawString.isBlank()) return emptyList()

        return rawString.split(Regex("""\r?\n"""))
            .map { it.trim().take(500) }
            .filter { it.isNotEmpty() }
    }

    private fun extractJsonObject(rawText: String): JSONObject? {
        val cleaned = stripMarkdownFences(rawText)
        if (cleaned.isEmpty()) return null
        return try {
            if (cleaned.startsWith("{")) {
                JSONObject(cleaned)
            } else {
                val start = cleaned.indexOf('{')
                val end = cleaned.lastIndexOf('}')
                if (start >= 0 && end > start) {
                    JSONObject(cleaned.substring(start, end + 1))
                } else {
                    null
                }
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun stripMarkdownFences(raw: String): String {
        var text = raw.trim()
        if (text.startsWith("```")) {
            val firstNewline = text.indexOf('\n')
            if (firstNewline >= 0) {
                text = text.substring(firstNewline + 1)
            }
            if (text.endsWith("```")) {
                text = text.substring(0, text.length - 3)
            }
        }
        return text.trim()
    }
}
