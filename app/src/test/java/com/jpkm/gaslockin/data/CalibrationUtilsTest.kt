package com.jpkm.gaslockin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class CalibrationUtilsTest {

    @Test
    fun computeActualScorePercent_handlesMixedPartialAndEmptyAttempts() {
        assertEquals(0, CalibrationUtils.computeActualScorePercent(emptyList()))

        val attempts = listOf(
            sampleAttempt(order = 0, isCorrect = true, scoreFraction = 1.0, confidence = 4),
            sampleAttempt(order = 1, isCorrect = false, scoreFraction = 0.5, confidence = 3),
            sampleAttempt(order = 2, isCorrect = false, scoreFraction = 0.0, confidence = 2),
            sampleAttempt(order = 3, isCorrect = true, scoreFraction = null, confidence = 5)
        )
        // (1.0 + 0.5 + 0.0 + 1.0) / 4 = 2.5 / 4 = 62.5% -> rounds to 63
        assertEquals(63, CalibrationUtils.computeActualScorePercent(attempts))
    }

    @Test
    fun computeCalibrationGap_handlesOverconfidentUnderconfidentExactAndClamping() {
        assertEquals(20, CalibrationUtils.computeCalibrationGap(predictedScore = 80, actualScore = 60))
        assertEquals(-15, CalibrationUtils.computeCalibrationGap(predictedScore = 50, actualScore = 65))
        assertEquals(0, CalibrationUtils.computeCalibrationGap(predictedScore = 75, actualScore = 75))
        assertEquals(100, CalibrationUtils.computeCalibrationGap(predictedScore = 130, actualScore = -10))
    }

    @Test
    fun computeAverageConfidence_handlesPresentAndMissingRatings() {
        assertEquals(0.0, CalibrationUtils.computeAverageConfidence(emptyList()), 0.001)

        val attempts = listOf(
            sampleAttempt(order = 0, isCorrect = true, scoreFraction = 1.0, confidence = 5),
            sampleAttempt(order = 1, isCorrect = false, scoreFraction = 0.0, confidence = null),
            sampleAttempt(order = 2, isCorrect = true, scoreFraction = 1.0, confidence = 3)
        )
        assertEquals(4.0, CalibrationUtils.computeAverageConfidence(attempts), 0.001)
    }

    @Test
    fun parseScoreInput_validatesZeroToHundredRange() {
        assertEquals(0, CalibrationUtils.parseScoreInput("0"))
        assertEquals(75, CalibrationUtils.parseScoreInput(" 75 "))
        assertEquals(100, CalibrationUtils.parseScoreInput("100"))
        assertNull(CalibrationUtils.parseScoreInput(""))
        assertNull(CalibrationUtils.parseScoreInput("-5"))
        assertNull(CalibrationUtils.parseScoreInput("101"))
        assertNull(CalibrationUtils.parseScoreInput("abc"))
    }

    private fun sampleAttempt(
        order: Int,
        isCorrect: Boolean,
        scoreFraction: Double?,
        confidence: Int?
    ): AttemptEntity {
        return AttemptEntity(
            id = order.toLong() + 1L,
            runId = "run_test",
            kind = AttemptKind.DIAGNOSTIC,
            unitId = 1L,
            unitCode = "U1",
            unitName = "Stoikiometri",
            orderIndex = order,
            format = QuestionFormat.MULTIPLE_CHOICE,
            prompt = "Sample prompt $order",
            correctAnswer = "A",
            rubric = "Sample rubric",
            sourceReference = "Slide 1",
            validationNote = "Validated",
            seed = "seed-$order",
            timeLimitSeconds = 540,
            confidenceBeforeAnswer = confidence,
            isCorrect = isCorrect,
            scoreFraction = scoreFraction,
            status = AttemptStatus.GRADED,
            createdAtMillis = 1000L
        )
    }
}
