package com.jpkm.gaslockin.ui.teaching

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.AlertDialog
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
import com.jpkm.gaslockin.data.ActiveTeachingSession
import com.jpkm.gaslockin.data.AttemptEntity
import com.jpkm.gaslockin.data.DiagnosticParser
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.data.MasteryStatus
import com.jpkm.gaslockin.data.QuestionFormat
import com.jpkm.gaslockin.data.ScorecardUtils
import com.jpkm.gaslockin.data.TeachingTaskOutcome
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TeachingSessionScreen(
    viewModel: TeachingSessionViewModel,
    onBack: () -> Unit,
    onContinueToForceMode: () -> Unit = {},
    onOpenDrawer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showUnitPicker by rememberSaveable { mutableStateOf(false) }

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
                        Text("Step 7: Teaching Session")
                        Text(
                            text = uiState.courseTitle.ifBlank { "Course" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                },
                navigationIcon = {
                    if (onOpenDrawer != null) {
                        IconButton(
                            onClick = onOpenDrawer,
                            enabled = uiState.phase != TeachingPhase.GRADING
                        ) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Open Session Picker"
                            )
                        }
                    } else {
                        IconButton(
                            onClick = onBack,
                            enabled = uiState.phase != TeachingPhase.GRADING
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Study Plan"
                            )
                        }
                    }
                },
                actions = {
                    if (uiState.phase == TeachingPhase.STUDYING) {
                        Surface(
                            modifier = Modifier.padding(end = 12.dp),
                            color = MaterialTheme.colorScheme.secondaryContainer,
                            shape = MaterialTheme.shapes.small
                        ) {
                            Text(
                                text = DiagnosticSelectionUtils.formatSecondsAsClock(uiState.elapsedSeconds),
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.SemiBold,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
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

            if (!uiState.hasUnitsAndMaterials || uiState.selectedUnitOption == null) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Course files and confirmed units needed",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Please finish Step 1 (upload slides) and Step 2 (confirm units) before starting a teaching session.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onBack) {
                            Text("Back to Step 6")
                        }
                    }
                }
                return@Column
            }

            val selectedOption = uiState.selectedUnitOption!!

            SelectedUnitHeaderCard(
                option = selectedOption,
                canSwitchUnit = uiState.phase != TeachingPhase.GENERATING && uiState.phase != TeachingPhase.GRADING,
                onSwitchUnitClick = { showUnitPicker = true }
            )

            when (uiState.phase) {
                TeachingPhase.READY -> ReadyPhaseContent(
                    errorMessage = uiState.errorMessage,
                    onStartSession = viewModel::startSession,
                    onContinueToForceMode = onContinueToForceMode
                )

                TeachingPhase.GENERATING -> GeneratingPhaseContent(
                    statusMessage = uiState.statusMessage
                )

                TeachingPhase.STUDYING -> {
                    val session = uiState.activeSession
                    if (session != null) {
                        StudyingPhaseContent(
                            session = session,
                            attemptNumber = uiState.attemptNumber,
                            answerDraft = uiState.answerDraft,
                            selectedConfidence = uiState.selectedConfidence,
                            errorMessage = uiState.errorMessage,
                            onAnswerDraftChange = viewModel::onAnswerDraftChange,
                            onConfidenceSelected = viewModel::onConfidenceSelected,
                            onSubmit = viewModel::submitTaskAnswer
                        )
                    }
                }

                TeachingPhase.GRADING -> GradingPhaseContent()

                TeachingPhase.REVIEW -> {
                    val outcome = uiState.lastOutcome
                    if (outcome != null) {
                        ReviewPhaseContent(
                            outcome = outcome,
                            hasNextIncompleteUnit = uiState.hasNextIncompleteUnit,
                            isRetryingSync = uiState.isRetryingSync,
                            errorMessage = uiState.errorMessage,
                            onRetrySync = viewModel::retryCloudSync,
                            onRetryAnalogy = viewModel::retryWithDifferentAnalogy,
                            onStudyNextUnit = viewModel::selectNextIncompleteUnit,
                            onSwitchUnit = { showUnitPicker = true },
                            onContinueToForceMode = onContinueToForceMode
                        )
                    }
                }
            }
        }
    }

    if (showUnitPicker) {
        UnitPickerDialog(
            options = uiState.unitOptions,
            selectedUnitId = uiState.selectedUnitId,
            onSelectUnit = { unitId ->
                showUnitPicker = false
                viewModel.selectUnit(unitId)
            },
            onDismiss = { showUnitPicker = false }
        )
    }
}

@Composable
private fun SelectedUnitHeaderCard(
    option: TeachingUnitOption,
    canSwitchUnit: Boolean,
    onSwitchUnitClick: () -> Unit
) {
    val unitTitle = listOf(option.unit.code, option.unit.name)
        .filter { it.isNotBlank() }
        .joinToString(": ")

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
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    TeachingMasteryBadge(status = option.masteryStatus)
                    if (option.isCompleted) {
                        DonePillBadge()
                    }
                }
                OutlinedButton(
                    onClick = onSwitchUnitClick,
                    enabled = canSwitchUnit
                ) {
                    Text("Switch Unit")
                }
            }

            Text(
                text = unitTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )

            Text(
                text = "Matched file: ${option.matchedFileName}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            option.planDay?.let { day ->
                if (day.reason.isNotBlank()) {
                    Text(
                        text = "Why: ${day.reason}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (day.completionTask.isNotBlank()) {
                    Text(
                        text = "Task: ${day.completionTask}",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }
        }
    }
}

@Composable
private fun ReadyPhaseContent(
    errorMessage: String?,
    onStartSession: () -> Unit,
    onContinueToForceMode: () -> Unit
) {
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "How this session works",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "You'll get one short worked example from your slide file, then one source-checked practice task.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    errorMessage?.let { error ->
        ErrorBannerCard(message = error)
    }

    Button(
        onClick = onStartSession,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Text("Start Teaching Session")
    }

    ContinueToForceModeButton(onClick = onContinueToForceMode)
}

@Composable
private fun GeneratingPhaseContent(statusMessage: String?) {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = statusMessage ?: "Preparing worked example and practice task...",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = "Reading your matched slide file to create a worked example and verify the practice question against the slides.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun StudyingPhaseContent(
    session: ActiveTeachingSession,
    attemptNumber: Int,
    answerDraft: String,
    selectedConfidence: Int?,
    errorMessage: String?,
    onAnswerDraftChange: (String) -> Unit,
    onConfidenceSelected: (Int) -> Unit,
    onSubmit: () -> Unit
) {
    val lesson = session.lesson
    val attempt = session.attempt
    val options = DiagnosticParser.parseOptionsJson(attempt.optionsJson)

    // 1. Worked Example Card
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (attemptNumber > 1) {
                        "Part 1: Fresh Analogy (Attempt #$attemptNumber)"
                    } else {
                        "Part 1: Worked Example"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    color = MaterialTheme.colorScheme.secondaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "From your slides",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSecondaryContainer
                    )
                }
            }

            Text(
                text = lesson.conceptSummary,
                style = MaterialTheme.typography.bodyMedium
            )

            HorizontalDivider()

            Text(
                text = lesson.workedExampleTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                lesson.workedExampleSteps.forEachIndexed { idx, stepText ->
                    val display = if (stepText.startsWith("Step", ignoreCase = true) ||
                        stepText.firstOrNull()?.isDigit() == true
                    ) {
                        stepText
                    } else {
                        "${idx + 1}. $stepText"
                    }
                    Text(
                        text = display,
                        style = MaterialTheme.typography.bodyMedium
                    )
                }
            }

            if (lesson.commonMistakeTip.isNotBlank()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                ) {
                    Text(
                        text = "Watch out for: ${lesson.commonMistakeTip}",
                        modifier = Modifier.padding(12.dp),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onTertiaryContainer
                    )
                }
            }

            Text(
                text = "Source: ${lesson.sourceReference}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    // 2. Adaptive Practice Task Card
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Part 2: Practice Task (${formatDisplayName(attempt.format)})",
                    modifier = Modifier.weight(1f).padding(end = 8.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "Source-checked",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                }
            }

            Text(
                text = attempt.prompt,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium
            )

            if (attempt.format == QuestionFormat.MULTIPLE_CHOICE && options.size == 4) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    options.forEachIndexed { idx, optionText ->
                        val letter = ('A' + idx).toString()
                        val isSelected = answerDraft.equals(letter, ignoreCase = true)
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
                    value = answerDraft,
                    onValueChange = onAnswerDraftChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = {
                        Text(
                            if (attempt.format == QuestionFormat.FILL_BLANK) {
                                "Type the missing word, formula, or value"
                            } else {
                                "Type your short answer"
                            }
                        )
                    },
                    minLines = if (attempt.format == QuestionFormat.SHORT_ANSWER) 3 else 1,
                    maxLines = 6
                )
            }
        }
    }

    // 3. Required Confidence 1-5 Selector
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Pick your confidence (1–5) before submitting",
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "1 = Pure guess   •   3 = Somewhat sure   •   5 = Very sure",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..5).forEach { level ->
                    val chosen = selectedConfidence == level
                    if (chosen) {
                        Button(
                            onClick = { onConfidenceSelected(level) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("$level")
                        }
                    } else {
                        OutlinedButton(
                            onClick = { onConfidenceSelected(level) },
                            modifier = Modifier.weight(1f)
                        ) {
                            Text("$level")
                        }
                    }
                }
            }
        }
    }

    errorMessage?.let { error ->
        ErrorBannerCard(message = error)
    }

    Button(
        onClick = onSubmit,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = answerDraft.isNotBlank() && selectedConfidence != null
    ) {
        Text("Submit Answer")
    }
}

@Composable
private fun GradingPhaseContent() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Grading your answer and updating your study map...",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
    }
}

@Composable
private fun ReviewPhaseContent(
    outcome: TeachingTaskOutcome,
    hasNextIncompleteUnit: Boolean,
    isRetryingSync: Boolean,
    errorMessage: String?,
    onRetrySync: () -> Unit,
    onRetryAnalogy: () -> Unit,
    onStudyNextUnit: () -> Unit,
    onSwitchUnit: () -> Unit,
    onContinueToForceMode: () -> Unit
) {
    val attempt = outcome.gradedAttempt
    val scorePercent = (ScorecardUtils.effectiveScore(attempt) * 100.0).roundToInt().coerceIn(0, 100)
    val heroContainer = if (outcome.passed) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val heroContent = if (outcome.passed) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    // 1. Result Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = heroContainer)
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
                    text = if (outcome.passed) "Passed!" else "Not Quite Yet",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    color = heroContent
                )
                Surface(
                    color = MaterialTheme.colorScheme.surface,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "$scorePercent%",
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                }
            }

            if (!attempt.graderFeedback.isNullOrBlank()) {
                Text(
                    text = attempt.graderFeedback,
                    style = MaterialTheme.typography.bodyMedium,
                    color = heroContent
                )
            }

            HorizontalDivider()

            Text(
                text = "Your answer: ${formatStudentAnswerDisplay(attempt)}",
                style = MaterialTheme.typography.bodySmall,
                color = heroContent
            )
            Text(
                text = "Expected answer: ${formatExpectedAnswerDisplay(attempt)}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = heroContent
            )
            if (attempt.rubric.isNotBlank()) {
                Text(
                    text = "Explanation: ${attempt.rubric}",
                    style = MaterialTheme.typography.bodySmall,
                    color = heroContent
                )
            }
            Text(
                text = "Source: ${attempt.sourceReference}",
                style = MaterialTheme.typography.labelSmall,
                color = heroContent
            )
        }
    }

    // 2. Progress Update Card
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
                    text = "Updated Unit Mastery",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold
                )
                TeachingMasteryBadge(status = outcome.updatedKnowledgeEntry.masteryStatus)
            }

            if (outcome.markedPlanDone) {
                Text(
                    text = "Step 6 Study Plan updated: this unit's task is now marked Done.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }

            if (outcome.syncedUid != null) {
                Text(
                    text = "Saved locally and synced to Firebase! (User ID: ${outcome.syncedUid.take(8)}...)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (outcome.syncError != null) {
                Text(
                    text = "Saved on this phone, but Firebase sync failed: ${outcome.syncError}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                OutlinedButton(
                    onClick = onRetrySync,
                    enabled = !isRetryingSync
                ) {
                    Text(if (isRetryingSync) "Syncing..." else "Retry Sync to Firebase")
                }
            }
        }
    }

    errorMessage?.let { error ->
        ErrorBannerCard(message = error)
    }

    // 3. Action Buttons
    if (!outcome.passed) {
        Button(
            onClick = onRetryAnalogy,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
        ) {
            Text("Try Again with a Different Analogy")
        }
        OutlinedButton(
            onClick = onSwitchUnit,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Switch Unit")
        }
    } else {
        if (hasNextIncompleteUnit) {
            Button(
                onClick = onStudyNextUnit,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            ) {
                Text("Study Next Unit")
            }
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onRetryAnalogy,
                modifier = Modifier.weight(1f)
            ) {
                Text("Practice Again")
            }
            OutlinedButton(
                onClick = onSwitchUnit,
                modifier = Modifier.weight(1f)
            ) {
                Text("Switch Unit")
            }
        }
    }

    ContinueToForceModeButton(onClick = onContinueToForceMode)
}

@Composable
private fun ContinueToForceModeButton(onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Text("Continue to Step 8: Force Mode Contract")
    }
}

@Composable
private fun ErrorBannerCard(message: String) {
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

@Composable
private fun UnitPickerDialog(
    options: List<TeachingUnitOption>,
    selectedUnitId: Long?,
    onSelectUnit: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Choose a Syllabus Unit") },
        text = {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = 380.dp)
            ) {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    itemsIndexed(options) { _, option ->
                        val isSelected = option.unit.id == selectedUnitId
                        val rankPrefix = option.planDay?.priorityRank?.takeIf { it > 0 }?.let { "#$it • " }.orEmpty()
                        val codePrefix = option.unit.code.takeIf { it.isNotBlank() }?.let { "$it: " }.orEmpty()
                        OutlinedCard(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectUnit(option.unit.id) },
                            border = if (isSelected) {
                                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                            } else {
                                CardDefaults.outlinedCardBorder()
                            }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(4.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$rankPrefix$codePrefix${option.unit.name}",
                                        modifier = Modifier.weight(1f).padding(end = 8.dp),
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    TeachingMasteryBadge(status = option.masteryStatus)
                                    if (option.isCompleted) {
                                        DonePillBadge()
                                    }
                                }
                                Text(
                                    text = option.matchedFileName,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Close")
            }
        }
    )
}

@Composable
private fun TeachingMasteryBadge(status: String) {
    val (bg, fg) = when (status) {
        MasteryStatus.SOLID ->
            MaterialTheme.colorScheme.secondaryContainer to MaterialTheme.colorScheme.onSecondaryContainer
        MasteryStatus.NONE ->
            MaterialTheme.colorScheme.errorContainer to MaterialTheme.colorScheme.onErrorContainer
        else ->
            MaterialTheme.colorScheme.tertiaryContainer to MaterialTheme.colorScheme.onTertiaryContainer
    }
    Surface(color = bg, shape = MaterialTheme.shapes.small) {
        Text(
            text = ScorecardUtils.masteryLabel(status),
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.SemiBold,
            color = fg
        )
    }
}

@Composable
private fun DonePillBadge() {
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

private fun formatDisplayName(format: String): String {
    return when (format) {
        QuestionFormat.MULTIPLE_CHOICE -> "Multiple Choice"
        QuestionFormat.FILL_BLANK -> "Fill in the Blank"
        QuestionFormat.SHORT_ANSWER -> "Short Answer"
        else -> format
    }
}

private fun formatStudentAnswerDisplay(attempt: AttemptEntity): String {
    val raw = attempt.studentAnswer?.trim().orEmpty()
    if (raw.isEmpty()) return "(Blank)"
    if (attempt.format != QuestionFormat.MULTIPLE_CHOICE) return raw
    val options = DiagnosticParser.parseOptionsJson(attempt.optionsJson)
    val idx = raw.uppercase().firstOrNull()?.minus('A') ?: -1
    val text = options.getOrNull(idx)
    return if (text != null) "$raw. $text" else raw
}

private fun formatExpectedAnswerDisplay(attempt: AttemptEntity): String {
    val raw = attempt.correctAnswer.trim()
    if (attempt.format != QuestionFormat.MULTIPLE_CHOICE) return raw
    val options = DiagnosticParser.parseOptionsJson(attempt.optionsJson)
    val idx = raw.uppercase().firstOrNull()?.minus('A') ?: -1
    val text = options.getOrNull(idx)
    return if (text != null) "$raw. $text" else raw
}
