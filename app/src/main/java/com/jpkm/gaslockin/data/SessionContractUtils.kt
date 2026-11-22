package com.jpkm.gaslockin.data

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class ExamPointCostEstimate(
    val points: Int,
    val basis: String
)

object SessionContractUtils {

    val DURATION_PRESETS = listOf(10, 15, 20, 25, 30)

    val QUICK_EXIT_REASONS = listOf(
        "Need a short break",
        "Stuck on the concept",
        "Urgent interruption",
        "Switching study task"
    )

    fun computeExamPointCost(
        unit: UnitEntity,
        allUnits: List<UnitEntity>
    ): ExamPointCostEstimate {
        val weight = unit.pastPaperWeight
        if (weight != null && weight > 0) {
            val clamped = weight.coerceIn(1, 100)
            val basisDetail = unit.weightBasis
                ?.trim()
                ?.takeIf { it.isNotEmpty() }
                ?.let { " — $it" }
                .orEmpty()
            return ExamPointCostEstimate(
                points = clamped,
                basis = "From past-paper weight ($weight pts)$basisDetail".take(300)
            )
        }

        val unitCount = allUnits.size.coerceAtLeast(1)
        val share = (100.0 / unitCount).roundToInt().coerceIn(2, 20)
        return ExamPointCostEstimate(
            points = share,
            basis = "Estimated share of a 100-point exam across $unitCount syllabus units".take(300)
        )
    }

    fun buildDefaultTargetSummary(
        unit: UnitEntity,
        planDay: PlanDayEntity?
    ): String {
        val planTask = planDay?.completionTask?.trim()?.takeIf { it.isNotBlank() }
        if (planTask != null) {
            return planTask.take(300)
        }
        val codePrefix = unit.code.trim().ifBlank { "this unit" }
        return "Study worked example and pass 1 source-checked task for $codePrefix: ${unit.name.trim()}"
            .take(300)
    }

    fun computePlannedEndMillis(startMillis: Long, durationMinutes: Int): Long {
        return startMillis + durationMinutes.coerceIn(5, 180) * 60_000L
    }

    fun computeRemainingSeconds(plannedEndMillis: Long, nowMillis: Long): Int {
        return ((plannedEndMillis - nowMillis) / 1000L).toInt().coerceAtLeast(0)
    }

    fun formatClockTime(epochMillis: Long): String {
        val formatter = SimpleDateFormat("HH:mm", Locale.getDefault())
        return formatter.format(Date(epochMillis))
    }

    fun isValidExitReason(reason: String?): Boolean {
        return !reason.isNullOrBlank() && reason.trim().length >= 3
    }
}
