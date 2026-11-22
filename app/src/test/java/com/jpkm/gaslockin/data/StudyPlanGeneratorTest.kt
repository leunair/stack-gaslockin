package com.jpkm.gaslockin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class StudyPlanGeneratorTest {

    private val todayUtc = 1_760_000_000_000L

    @Test
    fun computeFitCheck_identifiesAllowedOver80AndCannotFitVerdicts() {
        val smallUnits = makeUnits(6)
        val smallFit = StudyPlanGenerator.computeFitCheck(
            units = smallUnits,
            knowledgeMap = emptyMap(),
            daysUntilExam = 10,
            dailyStudyHours = 2.0
        )
        assertEquals(FitVerdict.ALLOWED, smallFit.verdict)
        assertEquals(DeliveryMode.NORMAL, smallFit.recommendedMode)
        assertTrue(smallFit.hoursRequiredFullDepth <= smallFit.eightyPercentLineHours)

        val mediumUnits = makeUnits(30)
        val mediumFit = StudyPlanGenerator.computeFitCheck(
            units = mediumUnits,
            knowledgeMap = emptyMap(),
            daysUntilExam = 4,
            dailyStudyHours = 2.0
        )
        // 8h available: full depth ~7.3h > 6.4h (80% line), compressed upper + 1.6h reserve <= 8.0h
        assertEquals(FitVerdict.OVER_80_PERCENT, mediumFit.verdict)
        assertEquals(DeliveryMode.COMPRESSED, mediumFit.recommendedMode)

        val largeUnits = makeUnits(52)
        val tightFit = StudyPlanGenerator.computeFitCheck(
            units = largeUnits,
            knowledgeMap = emptyMap(),
            daysUntilExam = 3,
            dailyStudyHours = 2.0
        )
        assertEquals(FitVerdict.CANNOT_FIT, tightFit.verdict)
        assertEquals(DeliveryMode.SHALLOW_PASS, tightFit.recommendedMode)
    }

    @Test
    fun rankUnits_prioritizesMissedAndWeightedUnitsOverSolidUnits() {
        val units = listOf(
            UnitEntity(id = 1L, code = "U1", name = "Solid Basics", sourceReference = "S1", pastPaperWeight = 20, isConfirmed = true, sortOrder = 0),
            UnitEntity(id = 2L, code = "U2", name = "Untested Low", sourceReference = "S2", pastPaperWeight = 5, isConfirmed = true, sortOrder = 1),
            UnitEntity(id = 3L, code = "U3", name = "Missed High Weight", sourceReference = "S3", pastPaperWeight = 15, isConfirmed = true, sortOrder = 2),
            UnitEntity(id = 4L, code = "U4", name = "Shaky High Weight", sourceReference = "S4", pastPaperWeight = 18, isConfirmed = true, sortOrder = 3)
        )
        val entries = listOf(
            KnowledgeMapEntryEntity(unitId = 1L, unitCode = "U1", unitName = "Solid Basics", masteryStatus = MasteryStatus.SOLID, diagnosticAccuracy = 1.0, attemptCount = 1, updatedAtMillis = 100L),
            KnowledgeMapEntryEntity(unitId = 2L, unitCode = "U2", unitName = "Untested Low", masteryStatus = MasteryStatus.UNTESTED, diagnosticAccuracy = null, attemptCount = 0, updatedAtMillis = 100L),
            KnowledgeMapEntryEntity(unitId = 3L, unitCode = "U3", unitName = "Missed High Weight", masteryStatus = MasteryStatus.NONE, diagnosticAccuracy = 0.0, attemptCount = 1, updatedAtMillis = 100L),
            KnowledgeMapEntryEntity(unitId = 4L, unitCode = "U4", unitName = "Shaky High Weight", masteryStatus = MasteryStatus.SHAKY, diagnosticAccuracy = 0.5, attemptCount = 1, updatedAtMillis = 100L)
        )

        val ranked = StudyPlanGenerator.rankUnits(units, entries.associateBy { it.unitId })
        assertEquals("U3", ranked[0].unit.code) // 100 + 30 = 130
        assertEquals("U4", ranked[1].unit.code) // 75 + 36 = 111
        assertEquals("U2", ranked[2].unit.code) // 50 + 10 = 60
        assertEquals("U1", ranked[3].unit.code) // 15 + 40 = 55
        assertTrue(ranked[0].reason.contains("15 pts"))
    }

    @Test
    fun generatePlan_schedulesBackwardFromExamAndPreservesAllUnits() {
        val units = makeUnits(52)
        val examDateUtc = todayUtc + 5L * MILLIS_PER_DAY
        val result = StudyPlanGenerator.generatePlan(
            units = units,
            knowledgeMapEntries = emptyList(),
            examDateUtcMillis = examDateUtc,
            todayUtcMidnight = todayUtc,
            dailyStudyHours = 1.5,
            nowMillis = 9999L
        )

        assertEquals(DeliveryMode.SHALLOW_PASS, result.plan.deliveryMode)
        assertEquals(52, result.plan.totalUnits)
        assertEquals(52, result.plan.plannedUnitsCount + result.plan.pendingUnitsCount)
        assertTrue(result.plan.pendingUnitsCount > 0)

        val simDays = result.days.filter { it.treatment == PlanTreatment.EXAM_SIM }
        assertEquals(1, simDays.size)
        assertEquals(1, simDays.first().dayOffsetFromExam)
        assertEquals("D-1", simDays.first().dayLabel)
        assertEquals(examDateUtc - MILLIS_PER_DAY, simDays.first().studyDateUtcMillis)

        // Verify exact backward date formula on every scheduled day.
        result.days.filter { it.dayOffsetFromExam > 0 }.forEach { day ->
            assertEquals(examDateUtc - day.dayOffsetFromExam.toLong() * MILLIS_PER_DAY, day.studyDateUtcMillis)
        }

        val pendingDays = result.days.filter { it.treatment == PlanTreatment.PENDING_TIME_LIMIT }
        assertEquals(result.plan.pendingUnitsCount, pendingDays.size)
        assertTrue(pendingDays.all { it.dayLabel == "Pending" && it.plannedMinutes == 0 })
    }

    @Test
    fun generatePlan_withLearnerOverrideTagsOverrideAndIncludesAllUnits() {
        val units = makeUnits(20)
        val examDateUtc = todayUtc + 2L * MILLIS_PER_DAY
        val result = StudyPlanGenerator.generatePlan(
            units = units,
            knowledgeMapEntries = emptyList(),
            examDateUtcMillis = examDateUtc,
            todayUtcMidnight = todayUtc,
            dailyStudyHours = 2.0,
            useLearnerOverride = true
        )

        assertEquals(DeliveryMode.LEARNER_OVERRIDE, result.plan.deliveryMode)
        assertEquals(20, result.plan.plannedUnitsCount)
        assertEquals(0, result.plan.pendingUnitsCount)
        assertTrue(result.plan.recommendationNote.contains("override", ignoreCase = true))
    }

    private fun makeUnits(count: Int): List<UnitEntity> {
        return (1..count).map { idx ->
            UnitEntity(
                id = idx.toLong(),
                code = "U$idx",
                name = "Chemistry Topic $idx",
                sourceReference = "Slide $idx",
                pastPaperWeight = if (idx % 3 == 0) 10 else null,
                isConfirmed = true,
                sortOrder = idx - 1
            )
        }
    }
}
