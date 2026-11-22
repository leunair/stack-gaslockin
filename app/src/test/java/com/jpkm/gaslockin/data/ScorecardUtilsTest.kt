package com.jpkm.gaslockin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ScorecardUtilsTest {

    @Test
    fun classifyMastery_respectsBoundaries() {
        assertEquals(MasteryStatus.UNTESTED, ScorecardUtils.classifyMastery(emptyList()))
        assertEquals(
            MasteryStatus.SOLID,
            ScorecardUtils.classifyMastery(listOf(sampleAttempt(unitId = 1L, score = 0.70)))
        )
        assertEquals(
            MasteryStatus.SHAKY,
            ScorecardUtils.classifyMastery(listOf(sampleAttempt(unitId = 1L, score = 0.69)))
        )
        assertEquals(
            MasteryStatus.SHAKY,
            ScorecardUtils.classifyMastery(listOf(sampleAttempt(unitId = 1L, score = 0.35)))
        )
        assertEquals(
            MasteryStatus.NONE,
            ScorecardUtils.classifyMastery(listOf(sampleAttempt(unitId = 1L, score = 0.34)))
        )
    }

    @Test
    fun buildKnowledgeMapEntries_keepsUntestedUnitsAndComputesFormatAccuracies() {
        val units = listOf(
            UnitEntity(id = 1L, code = "U1", name = "Stoikiometri", sourceReference = "Slide 1", isConfirmed = true),
            UnitEntity(id = 2L, code = "U2", name = "Termokimia", sourceReference = "Slide 2", isConfirmed = true),
            UnitEntity(id = 3L, code = "U3", name = "Kesetimbangan", sourceReference = "Slide 3", isConfirmed = true)
        )
        val attempts = listOf(
            sampleAttempt(unitId = 1L, unitCode = "U1", format = QuestionFormat.MULTIPLE_CHOICE, score = 1.0),
            sampleAttempt(unitId = 1L, unitCode = "U1", format = QuestionFormat.SHORT_ANSWER, score = 0.5),
            sampleAttempt(unitId = 99L, unitCode = "u2", format = QuestionFormat.FILL_BLANK, score = 0.0)
        )

        val entries = ScorecardUtils.buildKnowledgeMapEntries(units, attempts, nowMillis = 5000L)
        assertEquals(3, entries.size)

        val u1 = entries[0]
        assertEquals(MasteryStatus.SOLID, u1.masteryStatus) // (1.0 + 0.5) / 2 = 0.75
        assertEquals(0.75, u1.diagnosticAccuracy!!, 0.001)
        assertEquals(1.0, u1.mcqAccuracy!!, 0.001)
        assertNull(u1.fillBlankAccuracy)
        assertEquals(0.5, u1.shortAnswerAccuracy!!, 0.001)
        assertEquals(2, u1.attemptCount)

        val u2 = entries[1]
        assertEquals(MasteryStatus.NONE, u2.masteryStatus) // fallback matched by unitCode "u2"
        assertEquals(0.0, u2.fillBlankAccuracy!!, 0.001)
        assertEquals(1, u2.attemptCount)

        val u3 = entries[2]
        assertEquals(MasteryStatus.UNTESTED, u3.masteryStatus)
        assertNull(u3.diagnosticAccuracy)
        assertEquals(0, u3.attemptCount)
    }

    @Test
    fun buildFormatBreakdowns_computesCountsAccuracyAndConfidence() {
        val attempts = listOf(
            sampleAttempt(unitId = 1L, format = QuestionFormat.MULTIPLE_CHOICE, score = 1.0, confidence = 5, elapsedSeconds = 20),
            sampleAttempt(unitId = 2L, format = QuestionFormat.MULTIPLE_CHOICE, score = 0.0, confidence = 3, elapsedSeconds = 40),
            sampleAttempt(unitId = 3L, format = QuestionFormat.FILL_BLANK, score = 1.0, confidence = 4, elapsedSeconds = 30)
        )

        val breakdowns = ScorecardUtils.buildFormatBreakdowns(attempts)
        assertEquals(3, breakdowns.size)

        val mcq = breakdowns.first { it.format == QuestionFormat.MULTIPLE_CHOICE }
        assertEquals(2, mcq.questionCount)
        assertEquals(50, mcq.accuracyPercent)
        assertEquals(4.0, mcq.averageConfidence!!, 0.001)
        assertEquals(30, mcq.averageElapsedSeconds)

        val fill = breakdowns.first { it.format == QuestionFormat.FILL_BLANK }
        assertEquals(1, fill.questionCount)
        assertEquals(100, fill.accuracyPercent)

        val shortAnswer = breakdowns.first { it.format == QuestionFormat.SHORT_ANSWER }
        assertEquals(0, shortAnswer.questionCount)
        assertNull(shortAnswer.accuracyPercent)
        assertNull(shortAnswer.averageConfidence)
    }

    @Test
    fun interpretCalibrationGap_classifiesOverUnderAndCalibrated() {
        val over = ScorecardUtils.interpretCalibrationGap(predictedScore = 78, actualScore = 60)
        assertEquals(18, over.gap)
        assertTrue(over.badge.contains("Overconfident"))

        val under = ScorecardUtils.interpretCalibrationGap(predictedScore = 45, actualScore = 60)
        assertEquals(-15, under.gap)
        assertTrue(under.badge.contains("Underconfident"))

        val goodPos = ScorecardUtils.interpretCalibrationGap(predictedScore = 75, actualScore = 70)
        assertEquals(5, goodPos.gap)
        assertTrue(goodPos.badge.contains("Well-Calibrated"))

        val exact = ScorecardUtils.interpretCalibrationGap(predictedScore = 67, actualScore = 67)
        assertEquals(0, exact.gap)
        assertTrue(exact.badge.contains("Well-Calibrated"))
        assertNotNull(exact.summary)
    }

    private fun sampleAttempt(
        unitId: Long,
        unitCode: String = "U$unitId",
        format: String = QuestionFormat.MULTIPLE_CHOICE,
        score: Double,
        confidence: Int? = 3,
        elapsedSeconds: Int = 25
    ): AttemptEntity {
        return AttemptEntity(
            id = unitId,
            runId = "diag_1",
            kind = AttemptKind.DIAGNOSTIC,
            unitId = unitId,
            unitCode = unitCode,
            unitName = "Unit $unitId",
            orderIndex = 0,
            format = format,
            prompt = "Sample question",
            correctAnswer = "A",
            rubric = "Sample rubric",
            sourceReference = "Slide 1",
            validationNote = "Validated",
            seed = "seed-1",
            timeLimitSeconds = 540,
            confidenceBeforeAnswer = confidence,
            isCorrect = score >= 0.70,
            scoreFraction = score,
            elapsedSeconds = elapsedSeconds,
            status = AttemptStatus.GRADED,
            createdAtMillis = 1000L
        )
    }
}
