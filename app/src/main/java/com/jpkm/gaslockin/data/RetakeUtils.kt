package com.jpkm.gaslockin.data

import kotlin.math.roundToInt

data class RetakeUnitComparison(
    val unitId: Long,
    val unitCode: String,
    val unitName: String,
    val beforePercent: Int?,
    val afterPercent: Int,
    val deltaPercent: Int?
)

data class RetakeComparisonSummary(
    val beforeScorePercent: Int?,
    val afterScorePercent: Int,
    val deltaPercent: Int?,
    val unitComparisons: List<RetakeUnitComparison>,
    val averageConfidence: Double
)

object RetakeUtils {

    fun selectRetakeItems(
        diagnosticAttempts: List<AttemptEntity>,
        units: List<UnitEntity>,
        materials: List<MaterialEntity>,
        maxQuestions: Int = 6
    ): List<PlannedDiagnosticItem> {
        if (units.isEmpty() || materials.isEmpty() || maxQuestions <= 0) {
            return emptyList()
        }

        val confirmedUnits = units.filter { it.isConfirmed }.ifEmpty { units }
        val unitsById = confirmedUnits.associateBy { it.id }

        val selectedUnits = mutableListOf<UnitEntity>()
        val seenIds = mutableSetOf<Long>()

        for (attempt in diagnosticAttempts.sortedBy { it.orderIndex }) {
            val matchedUnit = unitsById[attempt.unitId]
                ?: confirmedUnits.firstOrNull {
                    attempt.unitCode.isNotBlank() && it.code.equals(attempt.unitCode.trim(), ignoreCase = true)
                }
            if (matchedUnit != null && seenIds.add(matchedUnit.id)) {
                selectedUnits.add(matchedUnit)
                if (selectedUnits.size >= maxQuestions) break
            }
        }

        if (selectedUnits.isEmpty()) {
            return DiagnosticSelectionUtils.selectDiagnosticItems(
                units = confirmedUnits,
                materials = materials,
                targetCount = maxQuestions
            )
        }

        val formats = DiagnosticSelectionUtils.assignFormats(selectedUnits.size)
        return selectedUnits.mapIndexed { idx, unit ->
            PlannedDiagnosticItem(
                unit = unit,
                material = DiagnosticSelectionUtils.matchMaterialForUnit(unit, materials),
                format = formats[idx],
                orderIndex = idx
            )
        }
    }

    fun buildRetakeComparison(
        diagnosticAttempts: List<AttemptEntity>,
        retakeAttempts: List<AttemptEntity>
    ): RetakeComparisonSummary {
        val gradedDiagnostics = diagnosticAttempts.filter { it.status == AttemptStatus.GRADED }
        val gradedRetakes = retakeAttempts.filter { it.status == AttemptStatus.GRADED }

        val beforeScore = if (gradedDiagnostics.isNotEmpty()) {
            CalibrationUtils.computeActualScorePercent(gradedDiagnostics)
        } else {
            null
        }
        val afterScore = CalibrationUtils.computeActualScorePercent(gradedRetakes)
        val overallDelta = beforeScore?.let { afterScore - it }
        val avgConf = CalibrationUtils.computeAverageConfidence(gradedRetakes)

        val unitGroups = gradedRetakes.groupBy { it.unitId }
        val unitComparisons = unitGroups.entries.map { (unitId, retakesForUnit) ->
            val first = retakesForUnit.first()
            val afterPct = averagePercent(retakesForUnit)

            val diagForUnit = gradedDiagnostics.filter { diag ->
                diag.unitId == unitId ||
                    (first.unitCode.isNotBlank() && diag.unitCode.equals(first.unitCode.trim(), ignoreCase = true))
            }
            val beforePct = if (diagForUnit.isNotEmpty()) averagePercent(diagForUnit) else null
            val unitDelta = beforePct?.let { afterPct - it }

            RetakeUnitComparison(
                unitId = unitId,
                unitCode = first.unitCode,
                unitName = first.unitName,
                beforePercent = beforePct,
                afterPercent = afterPct,
                deltaPercent = unitDelta
            )
        }.sortedBy { it.unitCode }

        return RetakeComparisonSummary(
            beforeScorePercent = beforeScore,
            afterScorePercent = afterScore,
            deltaPercent = overallDelta,
            unitComparisons = unitComparisons,
            averageConfidence = avgConf
        )
    }

    private fun averagePercent(attempts: List<AttemptEntity>): Int {
        if (attempts.isEmpty()) return 0
        return (attempts.map { ScorecardUtils.effectiveScore(it) }.average() * 100.0)
            .roundToInt()
            .coerceIn(0, 100)
    }
}
