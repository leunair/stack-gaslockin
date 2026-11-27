package com.jpkm.gaslockin.ui.plan

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.DeliveryMode
import com.jpkm.gaslockin.data.FitCheckResult
import com.jpkm.gaslockin.data.FitVerdict
import com.jpkm.gaslockin.data.PlanDayEntity
import com.jpkm.gaslockin.data.PlanTreatment
import com.jpkm.gaslockin.data.StudyPlanGenerator
import com.jpkm.gaslockin.ui.components.GasLockInBannerTone
import com.jpkm.gaslockin.ui.components.GasLockInCard
import com.jpkm.gaslockin.ui.components.GasLockInHeroCard
import com.jpkm.gaslockin.ui.components.GasLockInHeroPill
import com.jpkm.gaslockin.ui.components.GasLockInPillBadge
import com.jpkm.gaslockin.ui.components.GasLockInPrimaryButton
import com.jpkm.gaslockin.ui.components.GasLockInStatusBanner
import com.jpkm.gaslockin.ui.components.GasLockInTintedCard
import com.jpkm.gaslockin.ui.theme.gasLockInColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun StudyPlanScreen(
    viewModel: StudyPlanViewModel,
    onBack: () -> Unit,
    onContinueToTeachingSession: () -> Unit = {},
    onOpenDrawer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showPendingList by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(Unit) {
        viewModel.refresh()
    }

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text(
                            text = "Step 6 • Study Plan",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = uiState.courseTitle.ifBlank { "Course" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    if (onOpenDrawer != null) {
                        IconButton(onClick = onOpenDrawer) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Open Session Picker"
                            )
                        }
                    } else {
                        IconButton(onClick = onBack) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Scorecard"
                            )
                        }
                    }
                }
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!uiState.isLoaded) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
                return@Column
            }

            if (!uiState.hasConfirmedUnits) {
                GasLockInCard {
                    Text(
                        text = "Confirm your syllabus units first",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Please extract and confirm units in Step 2 before building a backward study plan.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GasLockInPrimaryButton(
                        text = "Back to Step 5",
                        onClick = onBack
                    )
                }
                return@Column
            }

            // 1. Backward Countdown Hero Card
            val onHero = MaterialTheme.gasLockInColors.onHero
            GasLockInHeroCard {
                Text(
                    text = "BACKWARD PLANNER • STEP 6",
                    style = MaterialTheme.typography.labelSmall,
                    color = onHero.copy(alpha = 0.85f)
                )
                Text(
                    text = "Exam: ${uiState.examDateText}",
                    style = MaterialTheme.typography.headlineSmall,
                    color = onHero
                )
                val countdownPill = when {
                    uiState.daysUntilExam > 0 -> "D-${uiState.daysUntilExam} (${uiState.daysUntilExam}d left)"
                    uiState.daysUntilExam == 0 -> "Exam Day"
                    else -> "Catch-up Mode"
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GasLockInHeroPill(text = countdownPill, leadingIcon = Icons.Default.DateRange)
                    val modeLabel = uiState.activePlan?.deliveryMode?.let(::deliveryModeLabel)
                        ?: uiState.previewFitCheck?.recommendedMode?.let(::deliveryModeLabel)
                    if (modeLabel != null) {
                        GasLockInHeroPill(text = modeLabel)
                    }
                    uiState.activePlan?.let { plan ->
                        GasLockInHeroPill(text = "${plan.plannedUnitsCount}/${plan.totalUnits} units")
                    }
                }
            }

            // 2. Daily Study Hours Budget & Rebuild
            GasLockInCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Daily Study Budget",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "${StudyPlanGenerator.formatHours(uiState.dailyStudyHours)} / day",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Slider(
                    value = uiState.dailyStudyHours.toFloat(),
                    onValueChange = { raw ->
                        val halfHourSteps = ((raw * 2f).roundToInt() / 2.0)
                        viewModel.onDailyHoursChange(halfHourSteps)
                    },
                    valueRange = 0.5f..8.0f,
                    steps = 14,
                    enabled = !uiState.isGenerating
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("0.5 h/day", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("4.0 h/day", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text("8.0 h/day", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                GasLockInPrimaryButton(
                    text = if (uiState.isGenerating) {
                        "Updating Plan & Syncing..."
                    } else {
                        "Build / Update Study Plan"
                    },
                    onClick = { viewModel.rebuildAndSyncPlan(useLearnerOverride = false) },
                    enabled = !uiState.isGenerating
                )
            }

            // 3. Binding 80% Fit Check Card
            uiState.previewFitCheck?.let { fit ->
                FitCheckCard(
                    fitCheck = fit,
                    activeMode = uiState.activePlan?.deliveryMode,
                    activeRecommendation = uiState.activePlan?.recommendationNote ?: fit.recommendationNote,
                    isGenerating = uiState.isGenerating,
                    onOverrideFullDepth = { viewModel.rebuildAndSyncPlan(useLearnerOverride = true) }
                )
            }

            if (uiState.isGenerating) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
            }

            uiState.syncedUid?.let { uid ->
                val plan = uiState.activePlan
                val countNote = if (plan != null) {
                    "${plan.plannedUnitsCount}/${plan.totalUnits} units scheduled"
                } else {
                    "Study plan saved"
                }
                GasLockInStatusBanner(
                    message = "$countNote and synced to Firebase (User ID: ${uid.take(8)}...).",
                    tone = GasLockInBannerTone.SUCCESS
                )
            }

            uiState.errorMessage?.let { error ->
                GasLockInStatusBanner(
                    message = error,
                    tone = GasLockInBannerTone.ERROR,
                    action = {
                        OutlinedButton(
                            onClick = viewModel::retrySync,
                            enabled = !uiState.isGenerating,
                            shape = CircleShape
                        ) {
                            Text("Retry Sync to Firebase")
                        }
                    }
                )
            }

            // 4. Backward Schedule Day Cards (D-N down to D-1)
            if (uiState.scheduledDayGroups.isNotEmpty()) {
                Text(
                    text = "BACKWARD SCHEDULE (TODAY → D-1)",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                uiState.scheduledDayGroups.forEach { group ->
                    DayGroupCard(group = group)
                }
            }

            // 5. Explicit Pending / Deferred Units (Never Silently Dropped)
            if (uiState.pendingItems.isNotEmpty()) {
                val semantic = MaterialTheme.gasLockInColors
                GasLockInTintedCard(
                    containerColor = semantic.reviewContainer,
                    border = BorderStroke(1.dp, semantic.reviewAccent.copy(alpha = 0.4f)),
                    contentPadding = 16.dp
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = semantic.onReviewContainer
                                )
                                Text(
                                    text = "Pending — Time Limit (${uiState.pendingItems.size})",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = semantic.onReviewContainer
                                )
                            }
                            Text(
                                text = "Named explicitly here so nothing is silently skipped.",
                                style = MaterialTheme.typography.bodySmall,
                                color = semantic.onReviewContainer
                            )
                        }
                        TextButton(onClick = { showPendingList = !showPendingList }) {
                            Text(
                                text = if (showPendingList) "Hide" else "Show",
                                color = semantic.onReviewContainer
                            )
                            Icon(
                                imageVector = if (showPendingList) {
                                    Icons.Filled.KeyboardArrowUp
                                } else {
                                    Icons.Filled.KeyboardArrowDown
                                },
                                contentDescription = if (showPendingList) "Hide deferred units" else "Show deferred units",
                                tint = semantic.onReviewContainer
                            )
                        }
                    }

                    if (showPendingList) {
                        Surface(
                            shape = MaterialTheme.shapes.small,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                uiState.pendingItems.forEachIndexed { idx, item ->
                                    if (idx > 0) {
                                        HorizontalDivider(color = semantic.cardBorder)
                                    }
                                    PlanTaskRow(item = item)
                                }
                            }
                        }
                    }
                }
            }

            GasLockInPrimaryButton(
                text = "Continue to Step 7: Teaching Session",
                onClick = onContinueToTeachingSession,
                enabled = uiState.activePlan != null && !uiState.isGenerating
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun FitCheckCard(
    fitCheck: FitCheckResult,
    activeMode: String?,
    activeRecommendation: String,
    isGenerating: Boolean,
    onOverrideFullDepth: () -> Unit
) {
    val semantic = MaterialTheme.gasLockInColors
    val (badgeBg, badgeFg, barColor, borderColor) = when (fitCheck.verdict) {
        FitVerdict.ALLOWED -> FitVisualStyle(
            badgeBg = semantic.masteryContainer,
            badgeFg = semantic.onMasteryContainer,
            barColor = semantic.masteryAccent,
            borderColor = semantic.masteryAccent.copy(alpha = 0.45f)
        )
        FitVerdict.OVER_80_PERCENT -> FitVisualStyle(
            badgeBg = semantic.reviewContainer,
            badgeFg = semantic.onReviewContainer,
            barColor = semantic.reviewAccent,
            borderColor = semantic.reviewAccent.copy(alpha = 0.45f)
        )
        else -> FitVisualStyle(
            badgeBg = semantic.urgentContainer,
            badgeFg = semantic.onUrgentContainer,
            barColor = semantic.urgentAccent,
            borderColor = semantic.urgentAccent.copy(alpha = 0.45f)
        )
    }

    GasLockInCard(border = BorderStroke(1.5.dp, borderColor)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "80% Fit Check",
                style = MaterialTheme.typography.titleLarge
            )
            val modeText = deliveryModeLabel(activeMode ?: fitCheck.recommendedMode)
            GasLockInPillBadge(
                text = modeText,
                containerColor = badgeBg,
                contentColor = badgeFg
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FitMetricTile(
                label = "Required",
                value = StudyPlanGenerator.formatHours(fitCheck.hoursRequiredFullDepth),
                modifier = Modifier.weight(1f)
            )
            FitMetricTile(
                label = "Available",
                value = StudyPlanGenerator.formatHours(fitCheck.hoursAvailable),
                modifier = Modifier.weight(1f)
            )
            FitMetricTile(
                label = "80% line",
                value = StudyPlanGenerator.formatHours(fitCheck.eightyPercentLineHours),
                modifier = Modifier.weight(1f)
            )
        }

        // Visual capacity bar showing Required vs. Available with an 80% threshold line
        val safeAvail = fitCheck.hoursAvailable.coerceAtLeast(0.1)
        val rawLoadRatio = (fitCheck.hoursRequiredFullDepth / safeAvail).toFloat()
        val fillFraction = rawLoadRatio.coerceIn(0f, 1f)
        val loadPercent = (rawLoadRatio * 100.0).roundToInt()

        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(14.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.surfaceContainer)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(fillFraction)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .background(barColor)
                )
                Box(
                    modifier = Modifier
                        .offset(x = maxWidth * 0.8f)
                        .width(2.dp)
                        .fillMaxHeight()
                        .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.6f))
                )
            }
            Text(
                text = "Load: $loadPercent% of available budget (80% threshold marked)",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        if (fitCheck.verdict != FitVerdict.ALLOWED) {
            GasLockInTintedCard(contentPadding = 10.dp) {
                Text(
                    text = "Compressed range (${fitCheck.clusterCount} clusters): " +
                        "${StudyPlanGenerator.formatHours(fitCheck.compressedBestCaseHours)} to " +
                        "${StudyPlanGenerator.formatHours(fitCheck.compressedUpperHours)} + " +
                        "${StudyPlanGenerator.formatHours(fitCheck.retrievalReserveHours)} reserve",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Text(
            text = activeRecommendation,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (fitCheck.verdict != FitVerdict.ALLOWED && activeMode != DeliveryMode.LEARNER_OVERRIDE) {
            OutlinedButton(
                onClick = onOverrideFullDepth,
                enabled = !isGenerating,
                shape = CircleShape,
                modifier = Modifier.fillMaxWidth()
            ) {
                Text("Learner Override: Force full-depth anyway")
            }
        }
    }
}

private data class FitVisualStyle(
    val badgeBg: Color,
    val badgeFg: Color,
    val barColor: Color,
    val borderColor: Color
)

@Composable
private fun FitMetricTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.gasLockInColors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun DayGroupCard(group: StudyPlanDayGroup) {
    val isFinalDay = group.dayOffsetFromExam == 1
    val semantic = MaterialTheme.gasLockInColors
    GasLockInCard(contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp)
            ) {
                Text(
                    text = "${group.dayLabel} • ${group.dateText}",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                if (isFinalDay) {
                    Text(
                        text = "Final day right before your exam",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
            GasLockInPillBadge(
                text = "${group.totalMinutes} min",
                containerColor = semantic.activeContainer,
                contentColor = semantic.onActiveContainer
            )
        }

        group.items.forEach { item ->
            HorizontalDivider(color = semantic.cardBorder)
            PlanTaskRow(item = item)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PlanTaskRow(item: PlanDayEntity) {
    val semantic = MaterialTheme.gasLockInColors
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        val rankPrefix = if (item.priorityRank > 0) "#${item.priorityRank} • " else ""
        val codePrefix = if (item.unitCode.isNotBlank()) "${item.unitCode}: " else ""
        Text(
            text = "$rankPrefix$codePrefix${item.unitName}",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (item.isCompleted) {
                GasLockInPillBadge(
                    text = "Done",
                    containerColor = semantic.masteryContainer,
                    contentColor = semantic.onMasteryContainer,
                    leadingIcon = Icons.Default.CheckCircle
                )
            }
            TreatmentBadge(treatment = item.treatment, minutes = item.plannedMinutes)
        }
        Text(
            text = "Why: ${item.reason}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Task: ${item.completionTask}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun TreatmentBadge(treatment: String, minutes: Int) {
    val semantic = MaterialTheme.gasLockInColors
    val (label, bg, fg) = when (treatment) {
        PlanTreatment.TEACH -> Triple("Teach • ${minutes}m", semantic.activeContainer, semantic.onActiveContainer)
        PlanTreatment.VERIFY -> Triple("Verify • ${minutes}m", semantic.secondaryBadgeContainer, semantic.onSecondaryBadgeContainer)
        PlanTreatment.COLD_QUIZ -> Triple("Cold Quiz • ${minutes}m", semantic.reviewContainer, semantic.onReviewContainer)
        PlanTreatment.RETRIEVAL_REVIEW -> Triple("Review • ${minutes}m", semantic.masteryContainer, semantic.onMasteryContainer)
        PlanTreatment.EXAM_SIM -> Triple("Exam Sim • ${minutes}m", semantic.urgentContainer, semantic.onUrgentContainer)
        else -> Triple("Pending", MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.colorScheme.onSurfaceVariant)
    }
    GasLockInPillBadge(
        text = label,
        containerColor = bg,
        contentColor = fg
    )
}

private fun deliveryModeLabel(mode: String): String {
    return when (mode) {
        DeliveryMode.NORMAL -> "Normal"
        DeliveryMode.COMPRESSED -> "Compressed"
        DeliveryMode.SHALLOW_PASS -> "Shallow Pass"
        DeliveryMode.LEARNER_OVERRIDE -> "Full Override"
        else -> mode
    }
}
