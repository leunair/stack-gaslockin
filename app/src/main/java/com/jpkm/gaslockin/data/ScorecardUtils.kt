package com.jpkm.gaslockin.data

import kotlin.math.abs
import kotlin.math.roundToInt

data class CalibrationInterpretation(
    val badge: String,
    val summary: String,
    val gap: Int
)

data class FormatBreakdown(
    val format: String,
    val label: String,
    val questionCount: Int,
    val accuracyPercent: Int?,
    val averageConfidence: Double?,
    val averageElapsedSeconds: Int
)

object ScorecardUtils {

    private val FORMAT_ORDER = listOf(
        QuestionFormat.MULTIPLE_CHOICE to "Multiple Choice",
        QuestionFormat.FILL_BLANK to "Fill in the Blank",
        QuestionFormat.SHORT_ANSWER to "Short Answer"
    )

    fun effectiveScore(attempt: AttemptEntity): Double {
        return (attempt.scoreFraction ?: if (attempt.isCorrect == true) 1.0 else 0.0)
            .coerceIn(0.0, 1.0)
    }

    fun classifyMastery(gradedAttempts: List<AttemptEntity>): String {
        if (gradedAttempts.isEmpty()) return MasteryStatus.UNTESTED
        val avg = gradedAttempts.map { effectiveScore(it) }.average()
        return when {
            avg >= 0.70 -> MasteryStatus.SOLID
            avg >= 0.35 -> MasteryStatus.SHAKY
            else -> MasteryStatus.NONE
        }
    }

    fun buildKnowledgeMapEntries(
        units: List<UnitEntity>,
        gradedAttempts: List<AttemptEntity>,
        nowMillis: Long = System.currentTimeMillis()
    ): List<KnowledgeMapEntryEntity> {
        if (units.isEmpty()) return emptyList()

        val validUnitIds = units.map { it.id }.toSet()
        val matchedByUnitId = mutableMapOf<Long, MutableList<AttemptEntity>>()

        for (attempt in gradedAttempts) {
            val targetUnitId = when {
                attempt.unitId in validUnitIds -> attempt.unitId
                else -> units.firstOrNull {
                    it.code.equals(attempt.unitCode.trim(), ignoreCase = true) && attempt.unitCode.isNotBlank()
                }?.id
            }
            if (targetUnitId != null) {
                matchedByUnitId.getOrPut(targetUnitId) { mutableListOf() }.add(attempt)
            }
        }

        return units.map { unit ->
            val unitAttempts = matchedByUnitId[unit.id].orEmpty()
            KnowledgeMapEntryEntity(
                unitId = unit.id,
                courseId = unit.courseId,
                unitCode = unit.code,
                unitName = unit.name,
                masteryStatus = classifyMastery(unitAttempts),
                diagnosticAccuracy = averageScoreOrNull(unitAttempts),
                mcqAccuracy = averageScoreOrNull(unitAttempts.filter { it.format == QuestionFormat.MULTIPLE_CHOICE }),
                fillBlankAccuracy = averageScoreOrNull(unitAttempts.filter { it.format == QuestionFormat.FILL_BLANK }),
                shortAnswerAccuracy = averageScoreOrNull(unitAttempts.filter { it.format == QuestionFormat.SHORT_ANSWER }),
                attemptCount = unitAttempts.size,
                updatedAtMillis = nowMillis
            )
        }
    }

    fun buildFormatBreakdowns(gradedAttempts: List<AttemptEntity>): List<FormatBreakdown> {
        return FORMAT_ORDER.map { (format, label) ->
            val matching = gradedAttempts.filter { it.format == format }
            if (matching.isEmpty()) {
                FormatBreakdown(
                    format = format,
                    label = label,
                    questionCount = 0,
                    accuracyPercent = null,
                    averageConfidence = null,
                    averageElapsedSeconds = 0
                )
            } else {
                val accuracy = (matching.map { effectiveScore(it) }.average() * 100.0)
                    .roundToInt()
                    .coerceIn(0, 100)
                val confidenceValues = matching.mapNotNull { it.confidenceBeforeAnswer?.coerceIn(1, 5) }
                val avgConf = if (confidenceValues.isEmpty()) null else confidenceValues.average()
                val avgSec = matching.map { it.elapsedSeconds.coerceAtLeast(0) }.average().roundToInt()
                FormatBreakdown(
                    format = format,
                    label = label,
                    questionCount = matching.size,
                    accuracyPercent = accuracy,
                    averageConfidence = avgConf,
                    averageElapsedSeconds = avgSec
                )
            }
        }
    }

    fun interpretCalibrationGap(predictedScore: Int, actualScore: Int): CalibrationInterpretation {
        val clampedPredicted = predictedScore.coerceIn(0, 100)
        val clampedActual = actualScore.coerceIn(0, 100)
        val gap = clampedPredicted - clampedActual
        val absGap = abs(gap)

        return when {
            gap > 10 -> CalibrationInterpretation(
                badge = "Overconfident (+$gap pts)",
                summary = "Your prediction was $gap points higher than your actual score. Step 6 will focus on your weakest units first.",
                gap = gap
            )

            gap < -10 -> CalibrationInterpretation(
                badge = "Underconfident ($gap pts)",
                summary = "You scored $absGap points higher than you predicted. Your recall is stronger than it felt, though we will still verify weak spots.",
                gap = gap
            )

            else -> {
                val prefix = if (gap > 0) "+$gap" else "$gap"
                CalibrationInterpretation(
                    badge = "Well-Calibrated ($prefix pts)",
                    summary = "Your prediction was within $absGap points of your actual score, showing a realistic sense of what you know.",
                    gap = gap
                )
            }
        }
    }

    fun buildConfidenceCalibrationNote(gradedAttempts: List<AttemptEntity>): String? {
        val answeredWithConf = gradedAttempts.filter { it.confidenceBeforeAnswer != null }
        if (answeredWithConf.isEmpty()) return null

        val highConf = answeredWithConf.filter { (it.confidenceBeforeAnswer ?: 0) >= 4 }
        val lowConf = answeredWithConf.filter { (it.confidenceBeforeAnswer ?: 0) <= 2 }
        if (highConf.isEmpty() || lowConf.isEmpty()) return null

        val highAcc = (highConf.map { effectiveScore(it) }.average() * 100.0).roundToInt()
        val lowAcc = (lowConf.map { effectiveScore(it) }.average() * 100.0).roundToInt()

        return when {
            highAcc < lowAcc ->
                "On confidence 4–5 you scored $highAcc%, compared to $lowAcc% on confidence 1–2 — watch out for traps where answers feel easy."
            highAcc < 70 ->
                "Even on your high-confidence answers (4–5), accuracy was $highAcc%, so Step 6 includes verification checks."
            else ->
                "High-confidence items (4–5) reached $highAcc% accuracy vs. $lowAcc% on low-confidence items (1–2)."
        }
    }

    fun masteryLabel(status: String): String {
        return when (status) {
            MasteryStatus.SOLID -> "Solid"
            MasteryStatus.SHAKY -> "Shaky"
            MasteryStatus.NONE -> "Needs Work"
            else -> "Untested"
        }
    }

    private fun averageScoreOrNull(attempts: List<AttemptEntity>): Double? {
        if (attempts.isEmpty()) return null
        return attempts.map { effectiveScore(it) }.average().coerceIn(0.0, 1.0)
    }
}
