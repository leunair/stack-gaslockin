package com.jpkm.gaslockin.data

import kotlin.math.ceil
import kotlin.math.min
import kotlin.math.roundToInt

data class FitCheckResult(
    val daysUntilExam: Int,
    val dailyStudyHours: Double,
    val hoursAvailable: Double,
    val eightyPercentLineHours: Double,
    val hoursRequiredFullDepth: Double,
    val probeMinutes: Double,
    val teachMinutes: Double,
    val gateMinutes: Double,
    val retrievalMinutes: Double,
    val simMinutes: Double,
    val clusterCount: Int,
    val compressedBestCaseHours: Double,
    val compressedUpperHours: Double,
    val retrievalReserveHours: Double,
    val verdict: String,
    val recommendedMode: String,
    val recommendationNote: String,
    val shortfallHours: Double
)

data class RankedUnit(
    val unit: UnitEntity,
    val masteryStatus: String,
    val diagnosticAccuracy: Double?,
    val priorityScore: Int,
    val priorityRank: Int,
    val reason: String
)

data class GeneratedStudyPlan(
    val plan: PlanEntity,
    val days: List<PlanDayEntity>,
    val fitCheck: FitCheckResult,
    val rankedUnits: List<RankedUnit>
)

private data class DraftStudyTask(
    val unitId: Long?,
    val unitCode: String,
    val unitName: String,
    val priorityRank: Int,
    val treatment: String,
    val reason: String,
    val completionTask: String,
    val plannedMinutes: Int
)

object StudyPlanGenerator {

    fun computeFitCheck(
        units: List<UnitEntity>,
        knowledgeMap: Map<Long, KnowledgeMapEntryEntity>,
        daysUntilExam: Int,
        dailyStudyHours: Double
    ): FitCheckResult {
        val effectiveDays = daysUntilExam.coerceAtLeast(1)
        val clampedDailyHours = dailyStudyHours.coerceIn(0.5, 12.0)
        val hoursAvailable = effectiveDays * clampedDailyHours
        val eightyPercentLineHours = 0.80 * hoursAvailable

        val totalUnits = units.size
        val solidCount = units.count { unit ->
            knowledgeMap[unit.id]?.masteryStatus == MasteryStatus.SOLID
        }
        val teachCount = totalUnits - solidCount

        val probeMinutes = 0.5 * totalUnits
        val teachMinutes = (9.0 * teachCount) + (3.0 * solidCount)
        val gateCount = if (totalUnits == 0) 0 else ceil(totalUnits / 3.0).toInt()
        val gateMinutes = 4.5 * gateCount
        val retrievalBlocks = totalUnits / 5
        val retrievalMinutes = (1..retrievalBlocks).sumOf { blockIndex ->
            min(blockIndex, 8)
        } * 1.5
        val simMinutes = if (totalUnits > 0) 90.0 else 0.0

        val hoursRequiredFullDepth =
            (probeMinutes + teachMinutes + gateMinutes + retrievalMinutes + simMinutes) / 60.0

        val clusterCount = if (totalUnits == 0) 0 else ceil(totalUnits / 3.0).toInt()
        val coldQuizMinutes = 3.0 * clusterCount
        val shortSimMinutes = if (totalUnits > 0) 30.0 else 0.0
        val compressedBestCaseHours = (coldQuizMinutes + shortSimMinutes) / 60.0
        val compressedUpperHours =
            (coldQuizMinutes + (9.0 * teachCount) + (3.0 * clusterCount) + shortSimMinutes) / 60.0
        val retrievalReserveHours = 0.20 * hoursAvailable
        val shortfallHours = (hoursRequiredFullDepth - hoursAvailable).coerceAtLeast(0.0)

        val (verdict, recommendedMode, note) = when {
            hoursRequiredFullDepth <= eightyPercentLineHours -> Triple(
                FitVerdict.ALLOWED,
                DeliveryMode.NORMAL,
                "Recommended: Normal full-depth mode. ${formatHours(hoursRequiredFullDepth)} required fits inside the ${formatHours(eightyPercentLineHours)} (80%) line of your ${formatHours(hoursAvailable)} available time."
            )

            compressedUpperHours + retrievalReserveHours <= hoursAvailable -> Triple(
                FitVerdict.OVER_80_PERCENT,
                DeliveryMode.COMPRESSED,
                "Recommended: Compressed mode ($clusterCount clusters of up to 3 units). Full depth needs ${formatHours(hoursRequiredFullDepth)}, above your 80% line (${formatHours(eightyPercentLineHours)}); compressed ranges from ${formatHours(compressedBestCaseHours)} to ${formatHours(compressedUpperHours)} plus 20% review reserve."
            )

            else -> Triple(
                FitVerdict.CANNOT_FIT,
                DeliveryMode.SHALLOW_PASS,
                "Recommended: Shallow Pass. Full depth (${formatHours(hoursRequiredFullDepth)}) and compressed worst case (${formatHours(compressedUpperHours)} + reserve) both exceed your ${formatHours(hoursAvailable)} available, so top-ranked units go first and remaining units are named explicitly."
            )
        }

        return FitCheckResult(
            daysUntilExam = daysUntilExam,
            dailyStudyHours = clampedDailyHours,
            hoursAvailable = hoursAvailable,
            eightyPercentLineHours = eightyPercentLineHours,
            hoursRequiredFullDepth = hoursRequiredFullDepth,
            probeMinutes = probeMinutes,
            teachMinutes = teachMinutes,
            gateMinutes = gateMinutes,
            retrievalMinutes = retrievalMinutes,
            simMinutes = simMinutes,
            clusterCount = clusterCount,
            compressedBestCaseHours = compressedBestCaseHours,
            compressedUpperHours = compressedUpperHours,
            retrievalReserveHours = retrievalReserveHours,
            verdict = verdict,
            recommendedMode = recommendedMode,
            recommendationNote = note.take(500),
            shortfallHours = shortfallHours
        )
    }

    fun rankUnits(
        units: List<UnitEntity>,
        knowledgeMap: Map<Long, KnowledgeMapEntryEntity>
    ): List<RankedUnit> {
        val prelim = units.map { unit ->
            val entry = knowledgeMap[unit.id]
            val status = entry?.masteryStatus ?: MasteryStatus.UNTESTED
            val accuracy = entry?.diagnosticAccuracy
            val weaknessPoints = when (status) {
                MasteryStatus.NONE -> 100
                MasteryStatus.SHAKY -> 75
                MasteryStatus.UNTESTED -> 50
                MasteryStatus.SOLID -> 15
                else -> 50
            }
            val weightBonus = ((unit.pastPaperWeight ?: 0).coerceIn(0, 50)) * 2
            val score = weaknessPoints + weightBonus
            Triple(unit, Triple(status, accuracy, score), unit.pastPaperWeight ?: 0)
        }.sortedWith(
            compareByDescending<Triple<UnitEntity, Triple<String, Double?, Int>, Int>> { it.second.third }
                .thenByDescending { it.third }
                .thenBy { it.first.sortOrder }
                .thenBy { it.first.id }
        )

        return prelim.mapIndexed { index, (unit, meta, _) ->
            val (status, accuracy, score) = meta
            val reason = buildUnitReason(unit, status, accuracy)
            RankedUnit(
                unit = unit,
                masteryStatus = status,
                diagnosticAccuracy = accuracy,
                priorityScore = score,
                priorityRank = index + 1,
                reason = reason
            )
        }
    }

    fun generatePlan(
        units: List<UnitEntity>,
        knowledgeMapEntries: List<KnowledgeMapEntryEntity>,
        examDateUtcMillis: Long,
        todayUtcMidnight: Long,
        dailyStudyHours: Double,
        useLearnerOverride: Boolean = false,
        nowMillis: Long = System.currentTimeMillis()
    ): GeneratedStudyPlan {
        val knowledgeMap = knowledgeMapEntries.associateBy { it.unitId }
        val daysLeft = daysUntilExam(examDateUtcMillis, todayUtcMidnight)
        val fitCheck = computeFitCheck(
            units = units,
            knowledgeMap = knowledgeMap,
            daysUntilExam = daysLeft,
            dailyStudyHours = dailyStudyHours
        )

        val activeMode: String
        val activeNote: String
        if (useLearnerOverride && fitCheck.verdict != FitVerdict.ALLOWED) {
            activeMode = DeliveryMode.LEARNER_OVERRIDE
            activeNote = ("Learner override active: full-depth plan needs " +
                "${formatHours(fitCheck.hoursRequiredFullDepth)} in ${formatHours(fitCheck.hoursAvailable)} " +
                "— expect ~${formatHours(fitCheck.shortfallHours)} unfinished.").take(500)
        } else {
            activeMode = fitCheck.recommendedMode
            activeNote = fitCheck.recommendationNote
        }

        val rankedUnits = rankUnits(units, knowledgeMap)
        val scheduledTasks = mutableListOf<DraftStudyTask>()
        val pendingTasks = mutableListOf<DraftStudyTask>()

        when (activeMode) {
            DeliveryMode.NORMAL, DeliveryMode.LEARNER_OVERRIDE -> {
                var taughtSinceReview = 0
                for (ranked in rankedUnits) {
                    val unitLabel = formatUnitLabel(ranked.unit)
                    if (ranked.masteryStatus == MasteryStatus.SOLID) {
                        scheduledTasks.add(
                            DraftStudyTask(
                                unitId = ranked.unit.id,
                                unitCode = ranked.unit.code.take(20),
                                unitName = ranked.unit.name.ifBlank { unitLabel }.take(250),
                                priorityRank = ranked.priorityRank,
                                treatment = PlanTreatment.VERIFY,
                                reason = ranked.reason,
                                completionTask = "Answer 2–3 quick verification checks for $unitLabel.".take(400),
                                plannedMinutes = 4
                            )
                        )
                    } else {
                        scheduledTasks.add(
                            DraftStudyTask(
                                unitId = ranked.unit.id,
                                unitCode = ranked.unit.code.take(20),
                                unitName = ranked.unit.name.ifBlank { unitLabel }.take(250),
                                priorityRank = ranked.priorityRank,
                                treatment = PlanTreatment.TEACH,
                                reason = ranked.reason,
                                completionTask = "Study worked example and complete 1 adaptive task for $unitLabel.".take(400),
                                plannedMinutes = 12
                            )
                        )
                        taughtSinceReview++
                        if (taughtSinceReview % 5 == 0) {
                            scheduledTasks.add(
                                DraftStudyTask(
                                    unitId = null,
                                    unitCode = "REV",
                                    unitName = "Spaced Retrieval Block",
                                    priorityRank = 0,
                                    treatment = PlanTreatment.RETRIEVAL_REVIEW,
                                    reason = "Spaced recall every 5 taught units to stop forgetting.",
                                    completionTask = "Answer 5–8 mixed recall questions from recent units without hints.",
                                    plannedMinutes = 10
                                )
                            )
                        }
                    }
                }
            }

            DeliveryMode.COMPRESSED -> {
                for (ranked in rankedUnits) {
                    val unitLabel = formatUnitLabel(ranked.unit)
                    if (ranked.masteryStatus == MasteryStatus.SOLID) {
                        scheduledTasks.add(
                            DraftStudyTask(
                                unitId = ranked.unit.id,
                                unitCode = ranked.unit.code.take(20),
                                unitName = ranked.unit.name.ifBlank { unitLabel }.take(250),
                                priorityRank = ranked.priorityRank,
                                treatment = PlanTreatment.VERIFY,
                                reason = ranked.reason,
                                completionTask = "Verify $unitLabel with 2 cold check questions; skip re-teaching if >=70%.".take(400),
                                plannedMinutes = 4
                            )
                        )
                    } else {
                        scheduledTasks.add(
                            DraftStudyTask(
                                unitId = ranked.unit.id,
                                unitCode = ranked.unit.code.take(20),
                                unitName = ranked.unit.name.ifBlank { unitLabel }.take(250),
                                priorityRank = ranked.priorityRank,
                                treatment = PlanTreatment.COLD_QUIZ,
                                reason = ranked.reason,
                                completionTask = "Cold-quiz $unitLabel, review only missed concepts, and re-check.".take(400),
                                plannedMinutes = 8
                            )
                        )
                    }
                }
            }

            else -> { // SHALLOW_PASS
                val totalAvailableMins = (fitCheck.hoursAvailable * 60.0).roundToInt().coerceAtLeast(30)
                val simReserveMins = 30
                val teachBudgetMins = ((totalAvailableMins - simReserveMins).coerceAtLeast(15) * 0.80)
                    .roundToInt()
                    .coerceAtLeast(10)
                var usedMins = 0

                for (ranked in rankedUnits) {
                    val unitLabel = formatUnitLabel(ranked.unit)
                    val isSolid = ranked.masteryStatus == MasteryStatus.SOLID
                    val mins = if (isSolid) 4 else 10
                    val treatment = if (isSolid) PlanTreatment.VERIFY else PlanTreatment.COLD_QUIZ

                    if (scheduledTasks.isEmpty() || usedMins + mins <= teachBudgetMins) {
                        scheduledTasks.add(
                            DraftStudyTask(
                                unitId = ranked.unit.id,
                                unitCode = ranked.unit.code.take(20),
                                unitName = ranked.unit.name.ifBlank { unitLabel }.take(250),
                                priorityRank = ranked.priorityRank,
                                treatment = treatment,
                                reason = ranked.reason,
                                completionTask = if (isSolid) {
                                    "Quick verification check on $unitLabel.".take(400)
                                } else {
                                    "Priority catch-up on $unitLabel: worked example + targeted check.".take(400)
                                },
                                plannedMinutes = mins
                            )
                        )
                        usedMins += mins
                    } else {
                        pendingTasks.add(
                            DraftStudyTask(
                                unitId = ranked.unit.id,
                                unitCode = ranked.unit.code.take(20),
                                unitName = ranked.unit.name.ifBlank { unitLabel }.take(250),
                                priorityRank = ranked.priorityRank,
                                treatment = PlanTreatment.PENDING_TIME_LIMIT,
                                reason = "Not enough study hours before exam — named explicitly so nothing is silently skipped. (${ranked.reason})".take(400),
                                completionTask = "Deferred under Shallow Pass due to calendar limit; study only if extra time opens up.",
                                plannedMinutes = 0
                            )
                        )
                    }
                }
            }
        }

        val effectiveDays = daysLeft.coerceAtLeast(1)
        val dayEntities = mutableListOf<PlanDayEntity>()
        var sortOrder = 0

        fun addDayEntity(offsetFromExam: Int, customLabel: String? = null, task: DraftStudyTask) {
            val studyDate = if (daysLeft <= 0) {
                todayUtcMidnight
            } else {
                examDateUtcMillis - (offsetFromExam.toLong() * MILLIS_PER_DAY)
            }
            val label = customLabel ?: if (daysLeft <= 0) "D-0" else "D-$offsetFromExam"
            dayEntities.add(
                PlanDayEntity(
                    planId = 0L,
                    courseId = CourseEntity.SINGLE_COURSE_ID,
                    dayOffsetFromExam = offsetFromExam,
                    studyDateUtcMillis = studyDate,
                    dayLabel = label.take(30),
                    unitId = task.unitId,
                    unitCode = task.unitCode.take(20),
                    unitName = task.unitName.ifBlank { "Study Task" }.take(250),
                    priorityRank = task.priorityRank.coerceAtLeast(0),
                    treatment = task.treatment,
                    reason = task.reason.ifBlank { "Scheduled from diagnostic profile" }.take(400),
                    completionTask = task.completionTask.ifBlank { "Complete assigned task" }.take(400),
                    plannedMinutes = task.plannedMinutes.coerceAtLeast(0),
                    isCompleted = false,
                    sortOrder = sortOrder++
                )
            )
        }

        val teachingOffsets = if (effectiveDays <= 1) {
            listOf(1)
        } else {
            (effectiveDays downTo 2).toList()
        }

        if (scheduledTasks.isNotEmpty()) {
            val dayCount = teachingOffsets.size
            scheduledTasks.forEachIndexed { index, task ->
                val bucket = ((index * dayCount) / scheduledTasks.size).coerceIn(0, dayCount - 1)
                addDayEntity(offsetFromExam = teachingOffsets[bucket], task = task)
            }
        }

        // Reserve D-1 (day right before exam) for retrieval review & terminal practice simulation.
        if (units.isNotEmpty()) {
            val isFullDepth = activeMode == DeliveryMode.NORMAL || activeMode == DeliveryMode.LEARNER_OVERRIDE
            if (!isFullDepth && effectiveDays > 1) {
                val reserveMinutes = (fitCheck.retrievalReserveHours * 60.0).roundToInt().coerceIn(15, 180)
                addDayEntity(
                    offsetFromExam = 1,
                    task = DraftStudyTask(
                        unitId = null,
                        unitCode = "REV",
                        unitName = "Final Spaced Retrieval Review",
                        priorityRank = 0,
                        treatment = PlanTreatment.RETRIEVAL_REVIEW,
                        reason = "Final 20% time reserved for your weakest units right before the exam.",
                        completionTask = "Re-test your lowest-scoring units from Step 5 without notes.",
                        plannedMinutes = reserveMinutes
                    )
                )
            }
            val simDuration = if (isFullDepth && effectiveDays > 1) 90 else 30
            val simLabel = if (simDuration >= 90) "Full Practice Exam Simulation" else "Short Timed Exam Simulation"
            addDayEntity(
                offsetFromExam = 1,
                task = DraftStudyTask(
                    unitId = null,
                    unitCode = "SIM",
                    unitName = simLabel,
                    priorityRank = 0,
                    treatment = PlanTreatment.EXAM_SIM,
                    reason = "Backward-reserved D-1 timed check under real exam conditions.",
                    completionTask = "Complete a $simDuration-minute mixed simulation at exam difficulty.",
                    plannedMinutes = simDuration
                )
            )
        }

        for (pending in pendingTasks) {
            addDayEntity(
                offsetFromExam = 0,
                customLabel = "Pending",
                task = pending
            )
        }

        val pendingCount = pendingTasks.size
        val plannedCount = (units.size - pendingCount).coerceAtLeast(0)

        val planEntity = PlanEntity(
            courseId = CourseEntity.SINGLE_COURSE_ID,
            generatedAtMillis = nowMillis,
            examDateUtcMillis = examDateUtcMillis,
            daysUntilExam = daysLeft,
            dailyStudyHours = fitCheck.dailyStudyHours,
            hoursAvailable = fitCheck.hoursAvailable,
            hoursRequiredFullDepth = fitCheck.hoursRequiredFullDepth,
            compressedBestCaseHours = fitCheck.compressedBestCaseHours,
            compressedUpperHours = fitCheck.compressedUpperHours,
            fitVerdict = fitCheck.verdict,
            deliveryMode = activeMode,
            recommendationNote = activeNote,
            totalUnits = units.size,
            plannedUnitsCount = plannedCount,
            pendingUnitsCount = pendingCount
        )

        return GeneratedStudyPlan(
            plan = planEntity,
            days = dayEntities,
            fitCheck = fitCheck,
            rankedUnits = rankedUnits
        )
    }

    fun formatHours(hours: Double): String {
        val safe = hours.coerceAtLeast(0.0)
        return String.format(java.util.Locale.US, "%.1f h", safe)
    }

    private fun buildUnitReason(unit: UnitEntity, status: String, accuracy: Double?): String {
        val pct = accuracy?.let { (it * 100.0).roundToInt() }
        val statusText = when (status) {
            MasteryStatus.NONE -> if (pct != null) "Missed on diagnostic ($pct%)" else "Missed on diagnostic"
            MasteryStatus.SHAKY -> if (pct != null) "Shaky on diagnostic ($pct%)" else "Partial understanding on diagnostic"
            MasteryStatus.SOLID -> if (pct != null) "Solid on diagnostic ($pct%) — verify only" else "Solid on diagnostic — verify only"
            else -> "Untested in diagnostic — needs coverage"
        }
        val weight = unit.pastPaperWeight
        val weightText = if (weight != null && weight > 0) {
            "Past-paper weight: $weight pts"
        } else {
            val sourceShort = unit.sourceReference.trim().take(35)
            if (sourceShort.isNotEmpty()) "Syllabus source: $sourceShort" else "Confirmed syllabus unit"
        }
        return "$statusText • $weightText".take(400)
    }

    private fun formatUnitLabel(unit: UnitEntity): String {
        return listOf(unit.code.trim(), unit.name.trim())
            .filter { it.isNotEmpty() }
            .joinToString(": ")
            .ifBlank { "Unit ${unit.id}" }
    }
}
