package com.jpkm.gaslockin.ui.retake

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.data.QuestionFormat
import com.jpkm.gaslockin.data.RetakeComparisonSummary
import com.jpkm.gaslockin.data.RetakeUnitComparison
import com.jpkm.gaslockin.ui.components.GasLockInBannerTone
import com.jpkm.gaslockin.ui.components.GasLockInCard
import com.jpkm.gaslockin.ui.components.GasLockInHeroCard
import com.jpkm.gaslockin.ui.components.GasLockInHeroPill
import com.jpkm.gaslockin.ui.components.GasLockInPillBadge
import com.jpkm.gaslockin.ui.components.GasLockInPrimaryButton
import com.jpkm.gaslockin.ui.components.GasLockInStatusBanner
import com.jpkm.gaslockin.ui.components.GasLockInTintedCard
import com.jpkm.gaslockin.ui.components.GasLockInTonalButton
import com.jpkm.gaslockin.ui.theme.gasLockInColors

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RetakeScreen(
    viewModel: RetakeViewModel,
    onBack: () -> Unit,
    onBackToCourseSetup: () -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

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
                            text = "Step 10 • Retake Result",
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
                    if (uiState.phase != RetakePhase.GRADING) {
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
                                    contentDescription = "Back"
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (uiState.phase == RetakePhase.IN_PROGRESS) {
                        val isLowTime = uiState.remainingSeconds <= 60
                        val semantic = MaterialTheme.gasLockInColors
                        Surface(
                            modifier = Modifier.padding(end = 16.dp),
                            color = if (isLowTime) semantic.urgentContainer else semantic.activeContainer,
                            shape = CircleShape,
                            border = BorderStroke(
                                1.dp,
                                if (isLowTime) semantic.urgentAccent else semantic.cobaltAccent.copy(alpha = 0.4f)
                            )
                        ) {
                            Text(
                                text = DiagnosticSelectionUtils.formatSecondsAsClock(uiState.remainingSeconds),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isLowTime) semantic.onUrgentContainer else semantic.onActiveContainer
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
                .imePadding()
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

            when (uiState.phase) {
                RetakePhase.SETUP -> RetakeSetupContent(
                    uiState = uiState,
                    onStartRetake = viewModel::startNewRetake,
                    onViewLatestResults = viewModel::viewLatestResults,
                    onBack = onBack
                )

                RetakePhase.GENERATING -> RetakeGeneratingContent(
                    uiState = uiState,
                    onRetry = viewModel::startNewRetake,
                    onBackToSetup = viewModel::returnToSetup
                )

                RetakePhase.IN_PROGRESS -> RetakeInProgressContent(
                    uiState = uiState,
                    onAnswerDraftChange = viewModel::onAnswerDraftChange,
                    onConfidenceSelected = viewModel::onConfidenceSelected,
                    onSubmit = viewModel::submitCurrentAnswer,
                    onSkip = viewModel::skipCurrentQuestion
                )

                RetakePhase.GRADING -> RetakeGradingContent()

                RetakePhase.RESULTS -> RetakeResultsContent(
                    uiState = uiState,
                    onRetrySync = viewModel::retrySyncResults,
                    onTakeAnotherRetake = viewModel::startNewRetake,
                    onBackToCourseSetup = onBackToCourseSetup
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RetakeSetupContent(
    uiState: RetakeUiState,
    onStartRetake: () -> Unit,
    onViewLatestResults: () -> Unit,
    onBack: () -> Unit
) {
    if (!uiState.hasUnitsAndMaterials) {
        GasLockInCard {
            Text(
                text = "Course files and units needed",
                style = MaterialTheme.typography.titleLarge
            )
            Text(
                text = "Please upload slides in Step 1 and confirm your units in Step 2 first.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            GasLockInPrimaryButton(
                text = "Go Back",
                onClick = onBack
            )
        }
        return
    }

    val onHero = MaterialTheme.gasLockInColors.onHero
    GasLockInHeroCard {
        Text(
            text = "RETENTION CHECK • STEP 10",
            style = MaterialTheme.typography.labelSmall,
            color = onHero.copy(alpha = 0.85f)
        )
        Text(
            text = "New-Seed Retake",
            style = MaterialTheme.typography.headlineMedium,
            color = onHero
        )
        Text(
            text = "Tests the same syllabus concepts at fixed exam difficulty using fresh numbers and wording, validated against your uploaded slides.",
            style = MaterialTheme.typography.bodySmall,
            color = onHero.copy(alpha = 0.9f)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val baselinePill = uiState.diagnosticBaselinePercent?.let { "Before: $it%" }
                ?: "New baseline"
            GasLockInHeroPill(text = baselinePill)
            if (uiState.plannedUnitLabels.isNotEmpty()) {
                GasLockInHeroPill(text = "${uiState.plannedUnitLabels.size} concepts")
            }
            GasLockInHeroPill(text = "Fixed difficulty")
        }
    }

    if (uiState.plannedUnitLabels.isNotEmpty()) {
        GasLockInCard {
            Text(
                text = "Concepts to Re-test (${uiState.plannedUnitLabels.size})",
                style = MaterialTheme.typography.titleLarge
            )
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                uiState.plannedUnitLabels.forEach { label ->
                    GasLockInTintedCard(contentPadding = 10.dp) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
            }
        }
    }

    uiState.previousRetakePercent?.let { prevPct ->
        val semantic = MaterialTheme.gasLockInColors
        GasLockInTintedCard(
            containerColor = semantic.masteryContainer,
            border = BorderStroke(1.dp, semantic.masteryAccent.copy(alpha = 0.45f)),
            contentPadding = 16.dp
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = semantic.onMasteryContainer,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "Latest completed retake score: $prevPct%",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.onMasteryContainer
                )
            }
            GasLockInPrimaryButton(
                text = "View Latest Retake Results",
                onClick = onViewLatestResults
            )
        }
    }

    uiState.errorMessage?.let { err ->
        GasLockInStatusBanner(
            message = err,
            tone = GasLockInBannerTone.ERROR
        )
    }

    GasLockInPrimaryButton(
        text = "Generate New-Seed Retake",
        onClick = onStartRetake,
        leadingIcon = Icons.Default.Refresh
    )
}

@Composable
private fun RetakeGeneratingContent(
    uiState: RetakeUiState,
    onRetry: () -> Unit,
    onBackToSetup: () -> Unit
) {
    if (uiState.errorMessage == null) {
        val semantic = MaterialTheme.gasLockInColors
        GasLockInTintedCard(
            containerColor = semantic.activeContainer,
            border = BorderStroke(1.dp, semantic.cobaltAccent.copy(alpha = 0.35f)),
            contentPadding = 18.dp
        ) {
            GasLockInPillBadge(
                text = "LIVE GEMINI • NEW SEED",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = uiState.progressText ?: "Generating fresh retake questions...",
                style = MaterialTheme.typography.titleMedium,
                color = semantic.onActiveContainer
            )
            LinearProgressIndicator(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(6.dp)
                    .clip(CircleShape)
            )
            Text(
                text = "Each new-seed question uses fresh numbers and scenarios at exam difficulty and is verified against your uploaded files.",
                style = MaterialTheme.typography.bodySmall,
                color = semantic.onActiveContainer
            )
        }
    } else {
        GasLockInStatusBanner(
            message = uiState.errorMessage,
            tone = GasLockInBannerTone.ERROR,
            action = {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onRetry,
                        shape = CircleShape,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    ) {
                        Text("Retry")
                    }
                    OutlinedButton(
                        onClick = onBackToSetup,
                        shape = CircleShape
                    ) {
                        Text("Back to Setup")
                    }
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RetakeInProgressContent(
    uiState: RetakeUiState,
    onAnswerDraftChange: (String) -> Unit,
    onConfidenceSelected: (Int) -> Unit,
    onSubmit: () -> Unit,
    onSkip: () -> Unit
) {
    val question = uiState.currentQuestion ?: return
    val totalQuestions = uiState.questions.size.coerceAtLeast(1)
    val progress = (uiState.currentIndex + 1).toFloat() / totalQuestions.toFloat()
    val semantic = MaterialTheme.gasLockInColors

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Retake Question ${uiState.currentIndex + 1} of $totalQuestions",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            GasLockInPillBadge(
                text = formatDisplayName(question.format),
                containerColor = semantic.activeContainer,
                contentColor = semantic.onActiveContainer
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
        )
    }

    GasLockInCard {
        val unitTitle = listOf(question.unitCode, question.unitName)
            .filter { it.isNotBlank() }
            .joinToString(": ")
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GasLockInPillBadge(
                text = unitTitle,
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            GasLockInPillBadge(
                text = "New Seed • Source-checked",
                containerColor = semantic.masteryContainer,
                contentColor = semantic.onMasteryContainer,
                leadingIcon = Icons.Default.CheckCircle
            )
        }

        Text(
            text = "Ref: ${question.sourceReference}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Text(
            text = question.prompt,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
    }

    if (question.format == QuestionFormat.MULTIPLE_CHOICE && question.options.size == 4) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            question.options.forEachIndexed { idx, optionText ->
                val letter = ('A' + idx).toString()
                val isSelected = uiState.answerDraft.equals(letter, ignoreCase = true)
                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.medium)
                        .clickable { onAnswerDraftChange(letter) },
                    shape = MaterialTheme.shapes.medium,
                    color = if (isSelected) {
                        semantic.activeContainer.copy(alpha = 0.65f)
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerLowest
                    },
                    border = if (isSelected) {
                        BorderStroke(2.dp, semantic.cobaltAccent)
                    } else {
                        BorderStroke(1.dp, semantic.cardBorder)
                    }
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(14.dp),
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Surface(
                            shape = CircleShape,
                            color = if (isSelected) {
                                MaterialTheme.colorScheme.primaryContainer
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            modifier = Modifier.size(32.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Text(
                                    text = letter,
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = if (isSelected) {
                                        MaterialTheme.colorScheme.onPrimaryContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    }
                                )
                            }
                        }
                        Text(
                            text = optionText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    } else {
        OutlinedTextField(
            value = uiState.answerDraft,
            onValueChange = onAnswerDraftChange,
            modifier = Modifier.fillMaxWidth(),
            shape = MaterialTheme.shapes.small,
            label = {
                Text(
                    if (question.format == QuestionFormat.FILL_BLANK) {
                        "Type the missing word, formula, or value"
                    } else {
                        "Type your short answer"
                    }
                )
            },
            minLines = if (question.format == QuestionFormat.SHORT_ANSWER) 3 else 1,
            maxLines = 6
        )
    }

    GasLockInCard(contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Confidence Before Answering",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            GasLockInPillBadge(
                text = if (uiState.confidenceSelected != null) "${uiState.confidenceSelected} / 5" else "Required",
                containerColor = if (uiState.confidenceSelected != null) semantic.masteryContainer else semantic.reviewContainer,
                contentColor = if (uiState.confidenceSelected != null) semantic.onMasteryContainer else semantic.onReviewContainer
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            (1..5).forEach { level ->
                val chosen = uiState.confidenceSelected == level
                Button(
                    onClick = { onConfidenceSelected(level) },
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp),
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (chosen) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        contentColor = if (chosen) {
                            MaterialTheme.colorScheme.onPrimaryContainer
                        } else {
                            MaterialTheme.colorScheme.onSurface
                        }
                    ),
                    border = if (chosen) null else BorderStroke(1.dp, semantic.cardBorder),
                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                    contentPadding = PaddingValues(0.dp)
                ) {
                    Text(
                        text = "$level",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }
    }

    uiState.errorMessage?.let { err ->
        GasLockInStatusBanner(
            message = err,
            tone = GasLockInBannerTone.ERROR
        )
    }

    val isLast = uiState.currentIndex == uiState.questions.lastIndex
    GasLockInPrimaryButton(
        text = if (isLast) "Finish & Compare Scores" else "Submit & Next",
        onClick = onSubmit,
        enabled = uiState.answerDraft.isNotBlank() && uiState.confidenceSelected != null
    )

    GasLockInTonalButton(
        text = "Skip / Don't Know",
        onClick = onSkip
    )
}

@Composable
private fun RetakeGradingContent() {
    val semantic = MaterialTheme.gasLockInColors
    GasLockInTintedCard(
        containerColor = semantic.activeContainer,
        border = BorderStroke(1.dp, semantic.cobaltAccent.copy(alpha = 0.35f)),
        contentPadding = 18.dp
    ) {
        Text(
            text = "Grading your retake & computing score change...",
            style = MaterialTheme.typography.titleMedium,
            color = semantic.onActiveContainer
        )
        LinearProgressIndicator(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
        )
    }
}

@Composable
private fun RetakeResultsContent(
    uiState: RetakeUiState,
    onRetrySync: () -> Unit,
    onTakeAnotherRetake: () -> Unit,
    onBackToCourseSetup: () -> Unit
) {
    val summary = uiState.comparisonSummary ?: return
    var showReviews by rememberSaveable { mutableStateOf(false) }

    // 1. Before vs. After Hero Card
    BeforeAfterHeroCard(summary = summary, runId = uiState.runId)

    // 2. Per-Unit Change Card
    if (summary.unitComparisons.isNotEmpty()) {
        GasLockInCard {
            Text(
                text = "Unit Score Comparison",
                style = MaterialTheme.typography.titleLarge
            )
            summary.unitComparisons.forEachIndexed { idx, unitComp ->
                if (idx > 0) {
                    HorizontalDivider(color = MaterialTheme.gasLockInColors.cardBorder)
                }
                UnitComparisonRow(item = unitComp)
            }
        }
    }

    // 3. Expandable Question Review
    GasLockInCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Retake Question Review (${uiState.reviewItems.size})",
                    style = MaterialTheme.typography.titleLarge
                )
                Text(
                    text = "Inspect answers, feedback, and slide citations.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            TextButton(onClick = { showReviews = !showReviews }) {
                Text(if (showReviews) "Hide" else "Show")
                Icon(
                    imageVector = if (showReviews) {
                        Icons.Filled.KeyboardArrowUp
                    } else {
                        Icons.Filled.KeyboardArrowDown
                    },
                    contentDescription = if (showReviews) "Hide review" else "Show review"
                )
            }
        }

        if (showReviews) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                uiState.reviewItems.forEach { row ->
                    RetakeReviewItemCard(row = row)
                }
            }
        }
    }

    // 4. Firebase Sync Status
    if (uiState.syncedUid != null) {
        GasLockInStatusBanner(
            message = "Retake scores & updated Knowledge Map synced to Firebase (User ID: ${uiState.syncedUid.take(8)}...).",
            tone = GasLockInBannerTone.SUCCESS
        )
    } else if (uiState.syncError != null) {
        GasLockInStatusBanner(
            message = "Saved on this phone, but Firebase sync failed: ${uiState.syncError}",
            tone = GasLockInBannerTone.ERROR,
            action = {
                OutlinedButton(
                    onClick = onRetrySync,
                    enabled = !uiState.isRetryingSync,
                    shape = CircleShape
                ) {
                    Text(if (uiState.isRetryingSync) "Syncing..." else "Retry Sync to Firebase")
                }
            }
        )
    }

    GasLockInPrimaryButton(
        text = "Take Another New-Seed Retake",
        onClick = onTakeAnotherRetake,
        leadingIcon = Icons.Default.Refresh
    )

    GasLockInTonalButton(
        text = "Back to Course Setup (Step 1)",
        onClick = onBackToCourseSetup
    )
}

@Composable
private fun BeforeAfterHeroCard(summary: RetakeComparisonSummary, runId: String?) {
    val onHero = MaterialTheme.gasLockInColors.onHero
    GasLockInHeroCard {
        Text(
            text = "BEFORE VS. AFTER • STEP 10",
            style = MaterialTheme.typography.labelSmall,
            color = onHero.copy(alpha = 0.85f)
        )
        Text(
            text = "Before vs. After Score Change",
            style = MaterialTheme.typography.headlineSmall,
            color = onHero
        )

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            RetakeStatTile(
                label = "Before",
                value = summary.beforeScorePercent?.let { "$it%" } ?: "—",
                modifier = Modifier.weight(1f)
            )
            RetakeStatTile(
                label = "Retake",
                value = "${summary.afterScorePercent}%",
                modifier = Modifier.weight(1f)
            )
            RetakeStatTile(
                label = "Change",
                value = formatDeltaText(summary.deltaPercent),
                modifier = Modifier.weight(1f)
            )
        }

        val badgeText = when {
            summary.deltaPercent == null -> "Retake Baseline Recorded (${summary.afterScorePercent}%)"
            summary.deltaPercent > 0 -> "Improved by +${summary.deltaPercent} percentage points!"
            summary.deltaPercent == 0 -> "Held steady at ${summary.afterScorePercent}%"
            else -> "Dropped by ${summary.deltaPercent} pts — review missed units"
        }
        GasLockInHeroPill(text = badgeText)

        Text(
            text = "Average confidence: ${"%.1f".format(summary.averageConfidence)} / 5.0" +
                (runId?.let { " • Seed: ${it.take(18)}" }.orEmpty()),
            style = MaterialTheme.typography.labelMedium,
            color = onHero.copy(alpha = 0.88f)
        )
    }
}

@Composable
private fun RetakeStatTile(
    label: String,
    value: String,
    modifier: Modifier = Modifier
) {
    val onHero = MaterialTheme.gasLockInColors.onHero
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = onHero.copy(alpha = 0.14f)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = onHero.copy(alpha = 0.85f)
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = onHero
            )
        }
    }
}

@Composable
private fun UnitComparisonRow(item: RetakeUnitComparison) {
    val semantic = MaterialTheme.gasLockInColors
    val delta = item.deltaPercent
    val (badgeBg, badgeFg) = when {
        delta == null || delta == 0 -> semantic.activeContainer to semantic.onActiveContainer
        delta > 0 -> semantic.masteryContainer to semantic.onMasteryContainer
        else -> semantic.urgentContainer to semantic.onUrgentContainer
    }

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val title = listOf(item.unitCode, item.unitName)
            .filter { it.isNotBlank() }
            .joinToString(": ")
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            val beforeText = item.beforePercent?.let { "Before: $it% → " } ?: ""
            Text(
                text = "${beforeText}After: ${item.afterPercent}%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        GasLockInPillBadge(
            text = formatDeltaText(item.deltaPercent),
            containerColor = badgeBg,
            contentColor = badgeFg
        )
    }
}

@Composable
private fun RetakeReviewItemCard(row: RetakeReviewItem) {
    val semantic = MaterialTheme.gasLockInColors
    GasLockInTintedCard(contentPadding = 12.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Q${row.orderNumber} • ${row.unitCode} (${row.formatLabel})",
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            GasLockInPillBadge(
                text = if (row.isCorrect) "Correct (${row.scorePercent}%)" else "${row.scorePercent}%",
                containerColor = if (row.isCorrect) semantic.masteryContainer else semantic.urgentContainer,
                contentColor = if (row.isCorrect) semantic.onMasteryContainer else semantic.onUrgentContainer,
                leadingIcon = if (row.isCorrect) Icons.Default.CheckCircle else null
            )
        }
        Text(
            text = row.prompt,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Your answer: ${row.studentAnswerDisplay}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = "Expected: ${row.expectedAnswerDisplay}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface
        )
        val confText = row.confidence?.let { "Confidence: $it/5 • " }.orEmpty()
        Text(
            text = "$confText${row.elapsedSeconds}s • ${row.sourceReference}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (row.feedback.isNotBlank()) {
            Text(
                text = "Note: ${row.feedback}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private fun formatDeltaText(delta: Int?): String {
    return when {
        delta == null -> "New"
        delta > 0 -> "+$delta pts"
        else -> "$delta pts"
    }
}

private fun formatDisplayName(format: String): String {
    return when (format) {
        QuestionFormat.MULTIPLE_CHOICE -> "Multiple Choice"
        QuestionFormat.FILL_BLANK -> "Fill in the Blank"
        QuestionFormat.SHORT_ANSWER -> "Short Answer"
        else -> format
    }
}
