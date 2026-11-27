package com.jpkm.gaslockin.ui.plan

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.DeliveryMode
import com.jpkm.gaslockin.data.FitCheckResult
import com.jpkm.gaslockin.data.FitVerdict
import com.jpkm.gaslockin.data.PlanDayEntity
import com.jpkm.gaslockin.data.PlanTreatment
import com.jpkm.gaslockin.data.StudyPlanGenerator
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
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
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text("Step 6: Study Plan")
                        Text(
                            text = uiState.courseTitle.ifBlank { "Course" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!uiState.isLoaded) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                return@Column
            }

            if (!uiState.hasConfirmedUnits) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Confirm your syllabus units first",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Please extract and confirm units in Step 2 before building a backward study plan.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onBack) {
                            Text("Back to Step 5")
                        }
                    }
                }
                return@Column
            }

            // 1. Exam Countdown Banner
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val countdownText = when {
                        uiState.daysUntilExam > 0 -> "D-${uiState.daysUntilExam} (${uiState.daysUntilExam} day(s) left)"
                        uiState.daysUntilExam == 0 -> "Exam is today (urgent single-day schedule)"
                        else -> "Exam date has passed (${uiState.daysUntilExam} days) — urgent catch-up schedule"
                    }
                    Text(
                        text = "Exam Date: ${uiState.examDateText}",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "$countdownText • Planned backward from exam day",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 2. Daily Study Hours Budget & Rebuild
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Daily study hours",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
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
                        Text("0.5 h/day", style = MaterialTheme.typography.labelSmall)
                        Text("4.0 h/day", style = MaterialTheme.typography.labelSmall)
                        Text("8.0 h/day", style = MaterialTheme.typography.labelSmall)
                    }

                    Button(
                        onClick = { viewModel.rebuildAndSyncPlan(useLearnerOverride = false) },
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !uiState.isGenerating
                    ) {
                        Text(
                            if (uiState.isGenerating) {
                                "Updating Plan & Syncing..."
                            } else {
                                "Build / Update Study Plan"
                            }
                        )
                    }
                }
            }

            // 3. Binding Fit Check Card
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
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            uiState.syncedUid?.let { uid ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    val plan = uiState.activePlan
                    val countNote = if (plan != null) {
                        "${plan.plannedUnitsCount}/${plan.totalUnits} units scheduled"
                    } else {
                        "Study plan saved"
                    }
                    Text(
                        text = "$countNote and synced to Firebase! (User ID: ${uid.take(8)}...)",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            uiState.errorMessage?.let { error ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = error,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onErrorContainer
                        )
                        OutlinedButton(
                            onClick = viewModel::retrySync,
                            enabled = !uiState.isGenerating
                        ) {
                            Text("Retry Sync to Firebase")
                        }
                    }
                }
            }

            // 4. Backward Schedule Day Cards
            if (uiState.scheduledDayGroups.isNotEmpty()) {
                Text(
                    text = "Backward Schedule (From Today to D-1)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                uiState.scheduledDayGroups.forEach { group ->
                    DayGroupCard(group = group)
                }
            }

            // 5. Explicit Pending / Deferred Units (Never Silently Skipped)
            if (uiState.pendingItems.isNotEmpty()) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(modifier = Modifier.padding(14.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Deferred Units (${uiState.pendingItems.size}) — Time Limit",
                                    style = MaterialTheme.typography.titleSmall,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = "Named explicitly here so nothing is silently dropped.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            TextButton(onClick = { showPendingList = !showPendingList }) {
                                Text(if (showPendingList) "Hide" else "Show")
                                Icon(
                                    imageVector = if (showPendingList) {
                                        Icons.Filled.KeyboardArrowUp
                                    } else {
                                        Icons.Filled.KeyboardArrowDown
                                    },
                                    contentDescription = if (showPendingList) "Hide deferred units" else "Show deferred units"
                                )
                            }
                        }

                        if (showPendingList) {
                            Column(
                                modifier = Modifier.padding(top = 8.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                uiState.pendingItems.forEachIndexed { idx, item ->
                                    if (idx > 0) HorizontalDivider()
                                    PlanTaskRow(item = item)
                                }
                            }
                        }
                    }
                }
            }

            // Step 7 navigation
            Button(
                onClick = onContinueToTeachingSession,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                enabled = uiState.activePlan != null && !uiState.isGenerating
            ) {
                Text("Continue to Step 7: Teaching Session")
            }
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
    val containerColor = when (fitCheck.verdict) {
        FitVerdict.ALLOWED -> MaterialTheme.colorScheme.primaryContainer
        FitVerdict.OVER_80_PERCENT -> MaterialTheme.colorScheme.tertiaryContainer
        else -> MaterialTheme.colorScheme.secondaryContainer
    }
    val contentColor = when (fitCheck.verdict) {
        FitVerdict.ALLOWED -> MaterialTheme.colorScheme.onPrimaryContainer
        FitVerdict.OVER_80_PERCENT -> MaterialTheme.colorScheme.onTertiaryContainer
        else -> MaterialTheme.colorScheme.onSecondaryContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = containerColor)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Fit Check (80% Rule)",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = contentColor
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small
                ) {
                    val modeText = deliveryModeLabel(activeMode ?: fitCheck.recommendedMode)
                    Text(
                        text = modeText,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                FitMetricColumn(
                    label = "Required (full)",
                    value = StudyPlanGenerator.formatHours(fitCheck.hoursRequiredFullDepth),
                    color = contentColor
                )
                FitMetricColumn(
                    label = "Available",
                    value = StudyPlanGenerator.formatHours(fitCheck.hoursAvailable),
                    color = contentColor
                )
                FitMetricColumn(
                    label = "80% line",
                    value = StudyPlanGenerator.formatHours(fitCheck.eightyPercentLineHours),
                    color = contentColor
                )
            }

            if (fitCheck.verdict != FitVerdict.ALLOWED) {
                Text(
                    text = "Compressed range (${fitCheck.clusterCount} clusters): " +
                        "${StudyPlanGenerator.formatHours(fitCheck.compressedBestCaseHours)} to " +
                        "${StudyPlanGenerator.formatHours(fitCheck.compressedUpperHours)} + " +
                        "${StudyPlanGenerator.formatHours(fitCheck.retrievalReserveHours)} reserve",
                    style = MaterialTheme.typography.labelMedium,
                    color = contentColor
                )
            }

            Text(
                text = activeRecommendation,
                style = MaterialTheme.typography.bodyMedium,
                color = contentColor
            )

            if (fitCheck.verdict != FitVerdict.ALLOWED && activeMode != DeliveryMode.LEARNER_OVERRIDE) {
                OutlinedButton(
                    onClick = onOverrideFullDepth,
                    enabled = !isGenerating
                ) {
                    Text("Override: Force full-depth anyway")
                }
            }
        }
    }
}

@Composable
private fun FitMetricColumn(
    label: String,
    value: String,
    color: androidx.compose.ui.graphics.Color
) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = color
        )
        Text(
            text = value,
            style = MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = color
        )
    }
}

@Composable
private fun DayGroupCard(group: StudyPlanDayGroup) {
    val isFinalDay = group.dayOffsetFromExam == 1
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "${group.dayLabel} • ${group.dateText}",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold
                    )
                    if (isFinalDay) {
                        Text(
                            text = "Reserved right before your exam",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "${group.totalMinutes} min",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            group.items.forEach { item ->
                HorizontalDivider()
                PlanTaskRow(item = item)
            }
        }
    }
}

@Composable
private fun PlanTaskRow(item: PlanDayEntity) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            val rankPrefix = if (item.priorityRank > 0) "#${item.priorityRank} • " else ""
            val codePrefix = if (item.unitCode.isNotBlank()) "${item.unitCode}: " else ""
            Text(
                text = "$rankPrefix$codePrefix${item.unitName}",
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (item.isCompleted) {
                    Surface(
                        color = MaterialTheme.colorScheme.primaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "Done",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }
                }
                TreatmentBadge(treatment = item.treatment, minutes = item.plannedMinutes)
            }
        }
        Text(
            text = "Why: ${item.reason}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Task: ${item.completionTask}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Normal
        )
    }
}

@Composable
private fun TreatmentBadge(treatment: String, minutes: Int) {
    val label = when (treatment) {
        PlanTreatment.TEACH -> "Teach • ${minutes}m"
        PlanTreatment.VERIFY -> "Verify • ${minutes}m"
        PlanTreatment.COLD_QUIZ -> "Cold Quiz • ${minutes}m"
        PlanTreatment.RETRIEVAL_REVIEW -> "Review • ${minutes}m"
        PlanTreatment.EXAM_SIM -> "Exam Sim • ${minutes}m"
        else -> "Pending"
    }
    Surface(
        color = MaterialTheme.colorScheme.surfaceVariant,
        shape = MaterialTheme.shapes.small
    ) {
        Text(
            text = label,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold
        )
    }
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
