package com.jpkm.gaslockin.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SessionContractUtilsTest {

    @Test
    fun computeExamPointCost_usesPastPaperWeightWhenPresent() {
        val unit = UnitEntity(
            id = 1L,
            code = "U3",
            name = "Stoikiometri Gas",
            sourceReference = "Bab3.pdf",
            pastPaperWeight = 25,
            weightBasis = "25 pts in UAS 2025",
            isConfirmed = true,
            sortOrder = 2
        )

        val estimate = SessionContractUtils.computeExamPointCost(unit, listOf(unit))
        assertEquals(25, estimate.points)
        assertTrue(estimate.basis.contains("25 pts"))
        assertTrue(estimate.basis.contains("UAS 2025"))
    }

    @Test
    fun computeExamPointCost_fallsBackToUnitShareAndClampsBounds() {
        val tenUnits = (1..10).map { i ->
            UnitEntity(
                id = i.toLong(),
                code = "U$i",
                name = "Unit $i",
                sourceReference = "f$i",
                pastPaperWeight = null,
                isConfirmed = true,
                sortOrder = i - 1
            )
        }
        val fiftyUnits = (1..50).map { i ->
            UnitEntity(
                id = i.toLong(),
                code = "U$i",
                name = "Unit $i",
                sourceReference = "f$i",
                pastPaperWeight = null,
                isConfirmed = true,
                sortOrder = i - 1
            )
        }

        val tenEstimate = SessionContractUtils.computeExamPointCost(tenUnits.first(), tenUnits)
        assertEquals(10, tenEstimate.points)
        assertTrue(tenEstimate.basis.contains("10 syllabus units"))

        val fiftyEstimate = SessionContractUtils.computeExamPointCost(fiftyUnits.first(), fiftyUnits)
        assertEquals(2, fiftyEstimate.points)
    }

    @Test
    fun buildDefaultTargetSummary_prefersPlanCompletionTask() {
        val unit = UnitEntity(
            id = 1L,
            code = "U1",
            name = "Hukum Boyle",
            sourceReference = "Bab1.pdf",
            isConfirmed = true,
            sortOrder = 0
        )
        val day = PlanDayEntity(
            id = 5L,
            planId = 1L,
            dayOffsetFromExam = 2,
            studyDateUtcMillis = 1000L,
            dayLabel = "D-2",
            unitId = 1L,
            unitCode = "U1",
            unitName = "Hukum Boyle",
            priorityRank = 1,
            treatment = PlanTreatment.TEACH,
            reason = "Weak",
            completionTask = "Work through example on slide 4 and pass 1 practice problem.",
            plannedMinutes = 30,
            sortOrder = 0
        )

        assertEquals(
            "Work through example on slide 4 and pass 1 practice problem.",
            SessionContractUtils.buildDefaultTargetSummary(unit, day)
        )
        assertTrue(
            SessionContractUtils.buildDefaultTargetSummary(unit, null).contains("U1: Hukum Boyle")
        )
    }

    @Test
    fun endMillisRemainingSecondsAndExitReasonValidation_workAsExpected() {
        val start = 1_700_000_000_000L
        val end = SessionContractUtils.computePlannedEndMillis(start, 20)
        assertEquals(start + 20 * 60_000L, end)

        assertEquals(600, SessionContractUtils.computeRemainingSeconds(end, start + 10 * 60_000L))
        assertEquals(0, SessionContractUtils.computeRemainingSeconds(end, end + 5_000L))

        assertFalse(SessionContractUtils.isValidExitReason(null))
        assertFalse(SessionContractUtils.isValidExitReason("  "))
        assertFalse(SessionContractUtils.isValidExitReason("ok"))
        assertTrue(SessionContractUtils.isValidExitReason("Need a short break"))
    }
}
