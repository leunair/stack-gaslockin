package com.jpkm.gaslockin.data

import kotlin.math.roundToInt

object CalibrationUtils {

    fun computeActualScorePercent(attempts: List<AttemptEntity>): Int {
        if (attempts.isEmpty()) return 0
        val totalFraction = attempts.sumOf { attempt ->
            (attempt.scoreFraction ?: if (attempt.isCorrect == true) 1.0 else 0.0).coerceIn(0.0, 1.0)
        }
        return ((totalFraction / attempts.size.toDouble()) * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
    }

    fun computeCalibrationGap(predictedScore: Int, actualScore: Int): Int {
        return predictedScore.coerceIn(0, 100) - actualScore.coerceIn(0, 100)
    }

    fun computeAverageConfidence(attempts: List<AttemptEntity>): Double {
        val ratings = attempts.mapNotNull { it.confidenceBeforeAnswer?.coerceIn(1, 5) }
        if (ratings.isEmpty()) return 0.0
        return ratings.average()
    }

    fun parseScoreInput(raw: String): Int? {
        val trimmed = raw.trim()
        if (trimmed.isEmpty() || trimmed.any { !it.isDigit() }) return null
        val value = trimmed.toIntOrNull() ?: return null
        return value.takeIf { it in 0..100 }
    }
}
