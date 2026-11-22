package com.jpkm.gaslockin.data

import org.json.JSONArray
import org.json.JSONObject

data class GeneratedQuestionDraft(
    val unitCode: String,
    val format: String,
    val prompt: String,
    val options: List<String>,
    val correctAnswer: String,
    val acceptableAnswers: List<String>,
    val rubric: String,
    val sourceReference: String
)

data class QuestionValidationResult(
    val unitCode: String,
    val isValid: Boolean,
    val reason: String
)

data class ShortAnswerGradeResult(
    val attemptId: Long,
    val isCorrect: Boolean,
    val scoreFraction: Double,
    val feedback: String
)

object DiagnosticParser {

    private val OPTION_PREFIX_REGEX = Regex("""^[A-Da-d][.):]\s+""")
    private val LETTER_ANSWER_REGEX = Regex("""^([A-Da-d])(?:[.):](?:\s.*|$)|$)""")
    private val DECIMAL_COMMA_REGEX = Regex("""(\d),(\d)""")
    private val MULTI_SPACE_REGEX = Regex("""\s+""")

    fun parseGeneratedQuestionsJson(rawText: String): List<GeneratedQuestionDraft> {
        val cleaned = stripMarkdownFences(rawText)
        if (cleaned.isEmpty()) return emptyList()

        val array = extractNamedOrBareArray(cleaned, "questions") ?: return emptyList()
        val drafts = mutableListOf<GeneratedQuestionDraft>()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val unitCode = item.optString("unit_code", "")
                .ifBlank { item.optString("unitCode", "") }
                .trim()
                .take(20)
            if (unitCode.isEmpty()) continue

            val format = normalizeFormat(item.optString("format", ""))
            val prompt = item.optString("prompt", "").trim().take(2000)
            val sourceReference = item.optString("source_reference", "")
                .ifBlank { item.optString("sourceReference", "") }
                .trim()
                .take(250)
            if (prompt.isEmpty() || sourceReference.isEmpty()) continue

            val rawAnswer = item.optString("correct_answer", "")
                .ifBlank { item.optString("correctAnswer", "") }
                .trim()
            if (rawAnswer.isEmpty()) continue

            val rawOptions = readStringList(item.optJSONArray("options"))
            val cleanOptions = rawOptions.map { it.replace(OPTION_PREFIX_REGEX, "").trim() }

            val normalizedAnswer = if (format == QuestionFormat.MULTIPLE_CHOICE) {
                if (cleanOptions.size != 4 || cleanOptions.any { it.isEmpty() }) continue
                normalizeMcqAnswer(rawAnswer, cleanOptions, rawOptions) ?: continue
            } else {
                rawAnswer.take(500)
            }

            val acceptableAnswers = readStringList(
                item.optJSONArray("acceptable_answers") ?: item.optJSONArray("acceptableAnswers")
            ).map { it.take(300) }

            val rubric = item.optString("rubric", "")
                .trim()
                .ifEmpty { "Expected answer: $normalizedAnswer" }
                .take(1000)

            drafts.add(
                GeneratedQuestionDraft(
                    unitCode = unitCode,
                    format = format,
                    prompt = prompt,
                    options = if (format == QuestionFormat.MULTIPLE_CHOICE) cleanOptions else emptyList(),
                    correctAnswer = normalizedAnswer,
                    acceptableAnswers = acceptableAnswers,
                    rubric = rubric,
                    sourceReference = sourceReference
                )
            )
        }

        return drafts
    }

    fun parseValidationResultsJson(rawText: String): List<QuestionValidationResult> {
        val cleaned = stripMarkdownFences(rawText)
        if (cleaned.isEmpty()) return emptyList()

        val array = extractNamedOrBareArray(cleaned, "validations")
            ?: extractNamedOrBareArray(cleaned, "results")
            ?: return emptyList()

        val results = mutableListOf<QuestionValidationResult>()
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val unitCode = item.optString("unit_code", "")
                .ifBlank { item.optString("unitCode", "") }
                .trim()
                .take(20)
            if (unitCode.isEmpty()) continue

            val isValid = when {
                item.has("is_valid") -> item.optBoolean("is_valid", false)
                item.has("isValid") -> item.optBoolean("isValid", false)
                else -> item.optBoolean("valid", false)
            }

            val reason = item.optString("reason", "")
                .trim()
                .ifEmpty { if (isValid) "Verified against uploaded material" else "Failed source verification" }
                .take(400)

            results.add(
                QuestionValidationResult(
                    unitCode = unitCode,
                    isValid = isValid,
                    reason = reason
                )
            )
        }
        return results
    }

    fun parseShortAnswerGradesJson(rawText: String): List<ShortAnswerGradeResult> {
        val cleaned = stripMarkdownFences(rawText)
        if (cleaned.isEmpty()) return emptyList()

        val array = extractNamedOrBareArray(cleaned, "grades") ?: return emptyList()
        val grades = mutableListOf<ShortAnswerGradeResult>()

        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val attemptId = when {
                item.has("attempt_id") -> item.optLong("attempt_id", -1L)
                item.has("attemptId") -> item.optLong("attemptId", -1L)
                else -> -1L
            }
            if (attemptId <= 0L) continue

            val rawFraction = when {
                item.has("score_fraction") -> item.optDouble("score_fraction", Double.NaN)
                item.has("scoreFraction") -> item.optDouble("scoreFraction", Double.NaN)
                else -> Double.NaN
            }
            val isCorrect = when {
                item.has("is_correct") -> item.optBoolean("is_correct", false)
                item.has("isCorrect") -> item.optBoolean("isCorrect", false)
                else -> !rawFraction.isNaN() && rawFraction >= 0.7
            }
            val fraction = if (rawFraction.isNaN()) {
                if (isCorrect) 1.0 else 0.0
            } else {
                rawFraction.coerceIn(0.0, 1.0)
            }
            val feedback = item.optString("feedback", "").trim().take(500)

            grades.add(
                ShortAnswerGradeResult(
                    attemptId = attemptId,
                    isCorrect = isCorrect,
                    scoreFraction = fraction,
                    feedback = feedback
                )
            )
        }
        return grades
    }

    fun optionsToJson(options: List<String>): String? {
        if (options.isEmpty()) return null
        val arr = JSONArray()
        options.forEach { arr.put(it) }
        return arr.toString()
    }

    fun parseOptionsJson(json: String?): List<String> = parseStringListJson(json)

    fun stringListToJson(items: List<String>): String? {
        if (items.isEmpty()) return null
        val arr = JSONArray()
        items.forEach { arr.put(it) }
        return arr.toString()
    }

    fun parseStringListJson(json: String?): List<String> {
        if (json.isNullOrBlank()) return emptyList()
        return try {
            val arr = JSONArray(json)
            readStringList(arr)
        } catch (_: Exception) {
            emptyList()
        }
    }

    fun gradeMultipleChoice(studentAnswer: String?, correctAnswer: String): Pair<Boolean, Double> {
        val trimmed = studentAnswer?.trim().orEmpty()
        if (trimmed.isEmpty()) return false to 0.0
        val correct = trimmed.equals(correctAnswer.trim(), ignoreCase = true)
        return correct to if (correct) 1.0 else 0.0
    }

    fun gradeFillBlankDeterministic(
        studentAnswer: String?,
        correctAnswer: String,
        acceptableAnswersJson: String?
    ): Pair<Boolean, Double>? {
        val trimmed = studentAnswer?.trim().orEmpty()
        if (trimmed.isEmpty()) return false to 0.0

        val normalizedStudent = normalizeShortToken(trimmed)
        val candidates = buildList {
            add(correctAnswer)
            addAll(parseStringListJson(acceptableAnswersJson))
        }.map(::normalizeShortToken).filter { it.isNotEmpty() }

        return if (normalizedStudent in candidates) {
            true to 1.0
        } else {
            null
        }
    }

    private fun normalizeShortToken(value: String): String {
        return value.trim()
            .lowercase()
            .replace(DECIMAL_COMMA_REGEX, "$1.$2")
            .replace(MULTI_SPACE_REGEX, " ")
    }

    private fun normalizeFormat(raw: String): String {
        val key = raw.trim().uppercase().replace('-', '_').replace(' ', '_')
        return when {
            key.contains("MULTIPLE") || key == "MCQ" -> QuestionFormat.MULTIPLE_CHOICE
            key.contains("FILL") || key.contains("BLANK") -> QuestionFormat.FILL_BLANK
            key.contains("SHORT") || key.contains("OPEN") -> QuestionFormat.SHORT_ANSWER
            else -> QuestionFormat.SHORT_ANSWER
        }
    }

    private fun normalizeMcqAnswer(
        rawAnswer: String,
        cleanOptions: List<String>,
        rawOptions: List<String>
    ): String? {
        val letterMatch = LETTER_ANSWER_REGEX.matchEntire(rawAnswer.trim())
        if (letterMatch != null) {
            return letterMatch.groupValues[1].uppercase()
        }

        val cleanTarget = rawAnswer.trim().replace(OPTION_PREFIX_REGEX, "").trim()
        val cleanIdx = cleanOptions.indexOfFirst { it.equals(cleanTarget, ignoreCase = true) }
        if (cleanIdx in 0..3) {
            return ('A' + cleanIdx).toString()
        }

        val rawIdx = rawOptions.indexOfFirst { it.equals(rawAnswer.trim(), ignoreCase = true) }
        if (rawIdx in 0..3) {
            return ('A' + rawIdx).toString()
        }

        return null
    }

    private fun readStringList(array: JSONArray?): List<String> {
        if (array == null) return emptyList()
        return buildList {
            for (i in 0 until array.length()) {
                val value = array.optString(i, "").trim()
                if (value.isNotEmpty()) add(value)
            }
        }
    }

    private fun extractNamedOrBareArray(cleaned: String, fieldName: String): JSONArray? {
        return try {
            when {
                cleaned.startsWith("{") -> JSONObject(cleaned).optJSONArray(fieldName)
                cleaned.startsWith("[") -> JSONArray(cleaned)
                else -> {
                    val objStart = cleaned.indexOf('{')
                    val objEnd = cleaned.lastIndexOf('}')
                    if (objStart >= 0 && objEnd > objStart) {
                        JSONObject(cleaned.substring(objStart, objEnd + 1)).optJSONArray(fieldName)
                    } else {
                        val arrStart = cleaned.indexOf('[')
                        val arrEnd = cleaned.lastIndexOf(']')
                        if (arrStart >= 0 && arrEnd > arrStart) {
                            JSONArray(cleaned.substring(arrStart, arrEnd + 1))
                        } else {
                            null
                        }
                    }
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
