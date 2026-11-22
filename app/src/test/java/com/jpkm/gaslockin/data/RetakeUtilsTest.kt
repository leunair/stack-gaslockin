package com.jpkm.gaslockin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RetakeUtilsTest {

    @Test
    fun selectRetakeItems_preservesDiagnosticUnitsAndFallsBackWhenNoDiagnosticExists() {
        val materials = listOf(
            MaterialEntity(
                id = 1L,
                kind = MaterialKind.SLIDE,
                displayName = "Bab1_Gas.pdf",
                mimeType = "application/pdf",
                localFilePath = "/tmp/Bab1_Gas.pdf",
                sizeBytes = 1000L,
                addedAtMillis = 1000L
            ),
            MaterialEntity(
                id = 2L,
                kind = MaterialKind.SLIDE,
                displayName = "Bab2_Termo.pdf",
                mimeType = "application/pdf",
                localFilePath = "/tmp/Bab2_Termo.pdf",
                sizeBytes = 1000L,
                addedAtMillis = 1001L
            )
        )
        val units = listOf(
            UnitEntity(id = 1L, code = "U1", name = "Hukum Boyle", sourceReference = "Bab1_Gas.pdf", pastPaperWeight = 10, isConfirmed = true, sortOrder = 0),
            UnitEntity(id = 2L, code = "U2", name = "Hukum Charles", sourceReference = "Bab1_Gas.pdf", pastPaperWeight = 5, isConfirmed = true, sortOrder = 1),
            UnitEntity(id = 3L, code = "U3", name = "Entalpi", sourceReference = "Bab2_Termo.pdf", pastPaperWeight = 30, isConfirmed = true, sortOrder = 2)
        )

        val diagAttempts = listOf(
            baseAttempt(id = 1L, unitId = 3L, unitCode = "U3", unitName = "Entalpi", orderIndex = 0, kind = AttemptKind.DIAGNOSTIC, scoreFraction = 0.0),
            baseAttempt(id = 2L, unitId = 1L, unitCode = "U1", unitName = "Hukum Boyle", orderIndex = 1, kind = AttemptKind.DIAGNOSTIC, scoreFraction = 1.0),
            baseAttempt(id = 3L, unitId = 3L, unitCode = "U3", unitName = "Entalpi", orderIndex = 2, kind = AttemptKind.DIAGNOSTIC, scoreFraction = 0.5)
        )

        val selectedFromDiag = RetakeUtils.selectRetakeItems(diagAttempts, units, materials, maxQuestions = 6)
        assertEquals(listOf("U3", "U1"), selectedFromDiag.map { it.unit.code })
        assertEquals("Bab2_Termo.pdf", selectedFromDiag[0].material.displayName)
        assertEquals("Bab1_Gas.pdf", selectedFromDiag[1].material.displayName)

        val fallbackSelection = RetakeUtils.selectRetakeItems(emptyList(), units, materials, maxQuestions = 3)
        assertEquals(3, fallbackSelection.size)
    }

    @Test
    fun buildRetakeComparison_computesPositiveNegativeZeroDeltasAndNullBefore() {
        val diagAttempts = listOf(
            baseAttempt(id = 1L, unitId = 1L, unitCode = "U1", unitName = "Hukum Boyle", orderIndex = 0, kind = AttemptKind.DIAGNOSTIC, scoreFraction = 0.0, conf = 4),
            baseAttempt(id = 2L, unitId = 2L, unitCode = "U2", unitName = "Hukum Charles", orderIndex = 1, kind = AttemptKind.DIAGNOSTIC, scoreFraction = 1.0, conf = 3)
        )
        // Before overall: 50%
        val retakeImproved = listOf(
            baseAttempt(id = 10L, unitId = 1L, unitCode = "U1", unitName = "Hukum Boyle", orderIndex = 0, kind = AttemptKind.RETAKE, scoreFraction = 1.0, conf = 5),
            baseAttempt(id = 11L, unitId = 2L, unitCode = "U2", unitName = "Hukum Charles", orderIndex = 1, kind = AttemptKind.RETAKE, scoreFraction = 1.0, conf = 4)
        )
        val summaryImproved = RetakeUtils.buildRetakeComparison(diagAttempts, retakeImproved)
        assertEquals(50, summaryImproved.beforeScorePercent)
        assertEquals(100, summaryImproved.afterScorePercent)
        assertEquals(50, summaryImproved.deltaPercent)
        assertEquals(4.5, summaryImproved.averageConfidence, 0.001)
        assertEquals(100, summaryImproved.unitComparisons[0].deltaPercent) // U1: 0 -> 100
        assertEquals(0, summaryImproved.unitComparisons[1].deltaPercent)   // U2: 100 -> 100

        // Negative delta check
        val retakeDropped = listOf(
            baseAttempt(id = 20L, unitId = 1L, unitCode = "U1", unitName = "Hukum Boyle", orderIndex = 0, kind = AttemptKind.RETAKE, scoreFraction = 0.0, conf = 2),
            baseAttempt(id = 21L, unitId = 2L, unitCode = "U2", unitName = "Hukum Charles", orderIndex = 1, kind = AttemptKind.RETAKE, scoreFraction = 0.5, conf = 2)
        )
        val summaryDropped = RetakeUtils.buildRetakeComparison(diagAttempts, retakeDropped)
        assertEquals(25, summaryDropped.afterScorePercent)
        assertEquals(-25, summaryDropped.deltaPercent)

        // Null baseline check
        val summaryNoDiag = RetakeUtils.buildRetakeComparison(emptyList(), retakeImproved)
        assertNull(summaryNoDiag.beforeScorePercent)
        assertEquals(100, summaryNoDiag.afterScorePercent)
        assertNull(summaryNoDiag.deltaPercent)
    }

    private fun baseAttempt(
        id: Long,
        unitId: Long,
        unitCode: String,
        unitName: String,
        orderIndex: Int,
        kind: String,
        scoreFraction: Double,
        conf: Int = 3
    ): AttemptEntity {
        return AttemptEntity(
            id = id,
            runId = "${kind.lowercase()}_1",
            kind = kind,
            unitId = unitId,
            unitCode = unitCode,
            unitName = unitName,
            orderIndex = orderIndex,
            format = QuestionFormat.MULTIPLE_CHOICE,
            prompt = "Prompt $id",
            correctAnswer = "A",
            rubric = "R",
            sourceReference = "Bab1.pdf",
            validationNote = "OK",
            seed = "seed_$id",
            timeLimitSeconds = 540,
            studentAnswer = if (scoreFraction >= 0.7) "A" else "B",
            confidenceBeforeAnswer = conf,
            isCorrect = scoreFraction >= 0.7,
            scoreFraction = scoreFraction,
            status = AttemptStatus.GRADED,
            createdAtMillis = 1000L + id
        )
    }
}
