package com.jpkm.gaslockin.ui.retake

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.data.QuestionFormat
import com.jpkm.gaslockin.data.RetakeComparisonSummary
import com.jpkm.gaslockin.data.RetakeUnitComparison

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
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text("Step 10: Retake Result")
                        Text(
                            text = uiState.courseTitle.ifBlank { "Course" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                        Surface(
                            modifier = Modifier.padding(end = 12.dp),
                            color = if (isLowTime) {
                                MaterialTheme.colorScheme.errorContainer
                            } else {
                                MaterialTheme.colorScheme.secondaryContainer
                            },
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = DiagnosticSelectionUtils.formatSecondsAsClock(uiState.remainingSeconds),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = if (isLowTime) {
                                    MaterialTheme.colorScheme.onErrorContainer
                                } else {
                                    MaterialTheme.colorScheme.onSecondaryContainer
                                }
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
        }
    }
}

@Composable
private fun RetakeSetupContent(
    uiState: RetakeUiState,
    onStartRetake: () -> Unit,
    onViewLatestResults: () -> Unit,
    onBack: () -> Unit
) {
    if (!uiState.hasUnitsAndMaterials) {
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Course files and units needed",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Text(
                    text = "Please upload slides in Step 1 and confirm your units in Step 2 first.",
                    style = MaterialTheme.typography.bodyMedium
                )
                Button(onClick = onBack) {
                    Text("Go Back")
                }
            }
        }
        return
    }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "New-Seed Retention Check",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Tests the same syllabus concepts at the same exam difficulty using fresh numbers and wording, validated against your uploaded slides.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            val baselineText = uiState.diagnosticBaselinePercent?.let {
                "Diagnostic baseline (Before): $it%"
            } ?: "No earlier diagnostic score found — this retake will set your new baseline."
            Text(
                text = baselineText,
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
        }
    }

    if (uiState.plannedUnitLabels.isNotEmpty()) {
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "Concepts to re-test (${uiState.plannedUnitLabels.size} units)",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                uiState.plannedUnitLabels.forEach { label ->
                    Text(
                        text = "• $label",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }

    uiState.previousRetakePercent?.let { prevPct ->
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Latest completed retake score: $prevPct%",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                OutlinedButton(
                    onClick = onViewLatestResults,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("View Latest Retake Results")
                }
            }
        }
    }

    uiState.errorMessage?.let { err ->
        RetakeErrorCard(message = err)
    }

    Button(
        onClick = onStartRetake,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Text("Generate New-Seed Retake")
    }
}

@Composable
private fun RetakeGeneratingContent(
    uiState: RetakeUiState,
    onRetry: () -> Unit,
    onBackToSetup: () -> Unit
) {
    if (uiState.errorMessage == null) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = uiState.progressText ?: "Generating fresh retake questions...",
                    style = MaterialTheme.typography.bodyLarge
                )
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Each new-seed question uses fresh numbers/scenarios at exam difficulty and is verified against your uploaded files.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    } else {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
        ) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = uiState.errorMessage,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(onClick = onRetry) {
                        Text("Retry")
                    }
                    OutlinedButton(onClick = onBackToSetup) {
                        Text("Back to Setup")
                    }
                }
            }
        }
    }
}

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

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Retake Question ${uiState.currentIndex + 1} of $totalQuestions",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = formatDisplayName(question.format),
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.primary
            )
        }
        LinearProgressIndicator(
            progress = { progress },
            modifier = Modifier.fillMaxWidth()
        )
    }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Surface(
                color = MaterialTheme.colorScheme.primaryContainer,
                shape = MaterialTheme.shapes.small
            ) {
                val unitTitle = listOf(question.unitCode, question.unitName)
                    .filter { it.isNotBlank() }
                    .joinToString(": ")
                Text(
                    text = unitTitle,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = "New Seed • Source-checked • ${question.sourceReference}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            Text(
                text = question.prompt,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
        }
    }

    if (question.format == QuestionFormat.MULTIPLE_CHOICE && question.options.size == 4) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            question.options.forEachIndexed { idx, optionText ->
                val letter = ('A' + idx).toString()
                val isSelected = uiState.answerDraft.equals(letter, ignoreCase = true)
                OutlinedCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onAnswerDraftChange(letter) },
                    border = if (isSelected) {
                        BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                    } else {
                        CardDefaults.outlinedCardBorder()
                    },
                    colors = if (isSelected) {
                        CardDefaults.outlinedCardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f)
                        )
                    } else {
                        CardDefaults.outlinedCardColors()
                    }
                ) {
                    Text(
                        text = "$letter. $optionText",
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Normal
                    )
                }
            }
        }
    } else {
        OutlinedTextField(
            value = uiState.answerDraft,
            onValueChange = onAnswerDraftChange,
            modifier = Modifier.fillMaxWidth(),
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

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Confidence before answering (required)",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..5).forEach { level ->
                    val chosen = uiState.confidenceSelected == level
                    if (chosen) {
                        Button(onClick = { onConfidenceSelected(level) }, modifier = Modifier.weight(1f)) {
                            Text("$level")
                        }
                    } else {
                        OutlinedButton(onClick = { onConfidenceSelected(level) }, modifier = Modifier.weight(1f)) {
                            Text("$level")
                        }
                    }
                }
            }
        }
    }

    uiState.errorMessage?.let { err ->
        RetakeErrorCard(message = err)
    }

    val isLast = uiState.currentIndex == uiState.questions.lastIndex
    Button(
        onClick = onSubmit,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = uiState.answerDraft.isNotBlank() && uiState.confidenceSelected != null
    ) {
        Text(if (isLast) "Finish & Compare Scores" else "Submit & Next")
    }

    OutlinedButton(
        onClick = onSkip,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Skip / Don't Know")
    }
}

@Composable
private fun RetakeGradingContent() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Grading your retake & computing score change...",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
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
        OutlinedCard(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Unit Score Comparison",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                summary.unitComparisons.forEachIndexed { idx, unitComp ->
                    if (idx > 0) HorizontalDivider()
                    UnitComparisonRow(item = unitComp)
                }
            }
        }
    }

    // 3. Expandable Question Review
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Retake Question Review (${uiState.reviewItems.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.SemiBold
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
                Spacer(modifier = Modifier.height(8.dp))
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    uiState.reviewItems.forEachIndexed { idx, row ->
                        if (idx > 0) HorizontalDivider()
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Q${row.orderNumber} • ${row.unitCode} (${row.formatLabel})",
                                    style = MaterialTheme.typography.labelLarge,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    text = if (row.isCorrect) "Correct (${row.scorePercent}%)" else "${row.scorePercent}%",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = if (row.isCorrect) {
                                        MaterialTheme.colorScheme.primary
                                    } else {
                                        MaterialTheme.colorScheme.error
                                    }
                                )
                            }
                            Text(text = row.prompt, style = MaterialTheme.typography.bodyMedium)
                            Text(text = "Your answer: ${row.studentAnswerDisplay}", style = MaterialTheme.typography.bodySmall)
                            Text(
                                text = "Expected: ${row.expectedAnswerDisplay}",
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Medium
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
                }
            }
        }
    }

    // 4. Firebase Sync Status Card
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            if (uiState.syncedUid != null) {
                Text(
                    text = "Retake scores & updated Knowledge Map synced to Firebase! (User ID: ${uiState.syncedUid.take(8)}...)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (uiState.syncError != null) {
                Text(
                    text = "Saved on this phone, but Firebase sync failed: ${uiState.syncError}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                OutlinedButton(
                    onClick = onRetrySync,
                    enabled = !uiState.isRetryingSync
                ) {
                    Text(if (uiState.isRetryingSync) "Syncing..." else "Retry Sync to Firebase")
                }
            }
        }
    }

    Button(
        onClick = onTakeAnotherRetake,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Text("Take Another New-Seed Retake")
    }

    OutlinedButton(
        onClick = onBackToCourseSetup,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Text("Back to Course Setup (Step 1)")
    }
}

@Composable
private fun BeforeAfterHeroCard(summary: RetakeComparisonSummary, runId: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Before vs. After Score Change",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                RetakeStatCol(
                    label = "Before",
                    value = summary.beforeScorePercent?.let { "$it%" } ?: "—"
                )
                RetakeStatCol(
                    label = "Retake",
                    value = "${summary.afterScorePercent}%"
                )
                RetakeStatCol(
                    label = "Change",
                    value = formatDeltaText(summary.deltaPercent)
                )
            }

            val badgeText = when {
                summary.deltaPercent == null -> "Retake Baseline Recorded (${summary.afterScorePercent}%)"
                summary.deltaPercent > 0 -> "Improved by +${summary.deltaPercent} percentage points!"
                summary.deltaPercent == 0 -> "Held steady at ${summary.afterScorePercent}%"
                else -> "Dropped by ${summary.deltaPercent} pts — review missed units"
            }
            Surface(
                color = MaterialTheme.colorScheme.surface,
                shape = MaterialTheme.shapes.small
            ) {
                Text(
                    text = badgeText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold
                )
            }

            Text(
                text = "Average confidence: ${"%.1f".format(summary.averageConfidence)} / 5.0" +
                    (runId?.let { " • Seed: ${it.take(18)}" }.orEmpty()),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun RetakeStatCol(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Text(
            text = value,
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onPrimaryContainer
        )
    }
}

@Composable
private fun UnitComparisonRow(item: RetakeUnitComparison) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val title = listOf(item.unitCode, item.unitName)
            .filter { it.isNotBlank() }
            .joinToString(": ")
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            val beforeText = item.beforePercent?.let { "Before: $it% -> " } ?: ""
            Text(
                text = "${beforeText}After: ${item.afterPercent}%",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Surface(
            color = MaterialTheme.colorScheme.secondaryContainer,
            shape = MaterialTheme.shapes.small
        ) {
            Text(
                text = formatDeltaText(item.deltaPercent),
                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSecondaryContainer
            )
        }
    }
}

@Composable
private fun RetakeErrorCard(message: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Text(
            text = message,
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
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
