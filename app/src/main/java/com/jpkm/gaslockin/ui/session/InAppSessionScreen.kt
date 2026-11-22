package com.jpkm.gaslockin.ui.session

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import com.jpkm.gaslockin.data.DiagnosticParser
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.data.QuestionFormat
import com.jpkm.gaslockin.data.ScorecardUtils
import com.jpkm.gaslockin.data.SessionContractEntity
import com.jpkm.gaslockin.data.SessionContractUtils
import com.jpkm.gaslockin.data.SessionStatus
import com.jpkm.gaslockin.data.TeachingTaskOutcome
import kotlin.math.roundToInt

@Composable
fun InAppSessionScreen(
    viewModel: InAppSessionViewModel,
    sessionId: Long?,
    onBackToContract: () -> Unit,
    onContinueToRetake: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showExitDialog by rememberSaveable { mutableStateOf(false) }
    var exitReasonDraft by rememberSaveable { mutableStateOf("") }

    LaunchedEffect(sessionId) {
        viewModel.load(sessionId)
    }

    // Strict D7 in-app lock: disable Back only while session is ACTIVE.
    BackHandler(enabled = uiState.isSessionActive) {
        // Deliberate no-op; student must complete target or use deliberate Exit button.
    }

    Scaffold(modifier = modifier.fillMaxSize()) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (uiState.isLoading) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Starting your focus session...",
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }

            val session = uiState.session
            if (session == null) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = uiState.errorMessage ?: "Session contract unavailable",
                            style = MaterialTheme.typography.bodyLarge
                        )
                        Button(onClick = onBackToContract) {
                            Text("Back to Step 8: Force Mode Contract")
                        }
                    }
                }
                return@Column
            }

            if (session.status == SessionStatus.ACTIVE) {
                ActiveSessionContent(
                    uiState = uiState,
                    session = session,
                    onStartGuidedTask = viewModel::startGuidedTask,
                    onRetryAnalogy = viewModel::retryGuidedTaskAnalogy,
                    onAnswerChange = viewModel::onEmbeddedAnswerChange,
                    onConfidenceSelected = viewModel::onEmbeddedConfidenceSelected,
                    onSubmitTask = viewModel::submitGuidedTaskAnswer,
                    onCompleteTarget = viewModel::completeTargetNow,
                    onRequestExit = {
                        exitReasonDraft = ""
                        showExitDialog = true
                    }
                )
            } else {
                SessionSummaryContent(
                    uiState = uiState,
                    session = session,
                    onRetrySync = viewModel::retrySyncSession,
                    onBackToContract = onBackToContract,
                    onContinueToRetake = onContinueToRetake
                )
            }
        }
    }

    if (showExitDialog && uiState.session != null) {
        val currentSession = uiState.session!!
        EarlyExitDialog(
            session = currentSession,
            reasonDraft = exitReasonDraft,
            onReasonChange = { exitReasonDraft = it.take(300) },
            onConfirmExit = {
                showExitDialog = false
                viewModel.confirmEarlyExit(exitReasonDraft)
            },
            onDismiss = { showExitDialog = false }
        )
    }
}

@Composable
private fun ActiveSessionContent(
    uiState: InAppSessionUiState,
    session: SessionContractEntity,
    onStartGuidedTask: () -> Unit,
    onRetryAnalogy: () -> Unit,
    onAnswerChange: (String) -> Unit,
    onConfidenceSelected: (Int) -> Unit,
    onSubmitTask: () -> Unit,
    onCompleteTarget: () -> Unit,
    onRequestExit: () -> Unit
) {
    val totalSeconds = (session.durationMinutes * 60).coerceAtLeast(1)
    val progressFraction = (1f - (uiState.remainingSeconds.toFloat() / totalSeconds.toFloat())).coerceIn(0f, 1f)

    // 1. Full-screen Timer Hero Card
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Step 9: Focus Session Active",
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Surface(
                    color = if (session.isForceMode) {
                        MaterialTheme.colorScheme.errorContainer
                    } else {
                        MaterialTheme.colorScheme.secondaryContainer
                    },
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = if (session.isForceMode) {
                            "${session.examPointCost} exam pts at stake"
                        } else {
                            "Standard Focus"
                        },
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        color = if (session.isForceMode) {
                            MaterialTheme.colorScheme.onErrorContainer
                        } else {
                            MaterialTheme.colorScheme.onSecondaryContainer
                        }
                    )
                }
            }

            Text(
                text = DiagnosticSelectionUtils.formatSecondsAsClock(uiState.remainingSeconds),
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )

            LinearProgressIndicator(
                progress = { progressFraction },
                modifier = Modifier.fillMaxWidth()
            )

            val timeHint = if (uiState.remainingSeconds == 0) {
                "Target time reached — complete your task or tap Exit Session"
            } else {
                "Ends at ${SessionContractUtils.formatClockTime(session.plannedEndMillis)} • ${session.durationMinutes} min contract"
            }
            Text(
                text = timeHint,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }

    // 2. Target Unit & Completion Goal
    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val unitTitle = listOf(session.unitCode, session.unitName)
                .filter { it.isNotBlank() }
                .joinToString(": ")
            Text(
                text = unitTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Target: ${session.targetSummary}",
                style = MaterialTheme.typography.bodyMedium
            )
            if (uiState.matchedFileName.isNotBlank()) {
                Text(
                    text = "Source file: ${uiState.matchedFileName} • Mastery: ${ScorecardUtils.masteryLabel(uiState.masteryStatus)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    uiState.errorMessage?.let { err ->
        SessionErrorCard(message = err)
    }

    // 3. Embedded Guided Study Task (or prompt to load it)
    when (uiState.embeddedPhase) {
        EmbeddedTaskPhase.IDLE -> {
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Study inside this focus session",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = "Load a worked example and 1 source-checked task from your slide PDF right here. Passing automatically completes your contract!",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    uiState.embeddedError?.let { err ->
                        Text(
                            text = err,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                    OutlinedButton(
                        onClick = onStartGuidedTask,
                        modifier = Modifier.fillMaxWidth(),
                        enabled = !uiState.isActionBusy
                    ) {
                        Text("Load Guided Worked Example & Practice Task")
                    }
                }
            }
        }

        EmbeddedTaskPhase.GENERATING -> {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = uiState.embeddedStatusMessage ?: "Preparing worked example...",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        EmbeddedTaskPhase.STUDYING -> {
            val active = uiState.embeddedSession
            if (active != null) {
                EmbeddedStudyingCard(
                    session = active,
                    answerDraft = uiState.embeddedAnswerDraft,
                    selectedConfidence = uiState.embeddedConfidence,
                    error = uiState.embeddedError,
                    onAnswerChange = onAnswerChange,
                    onConfidenceSelected = onConfidenceSelected,
                    onSubmit = onSubmitTask
                )
            }
        }

        EmbeddedTaskPhase.GRADING -> {
            Card(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Grading your answer...",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold
                    )
                    LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                }
            }
        }

        EmbeddedTaskPhase.REVIEW -> {
            val outcome = uiState.embeddedOutcome
            if (outcome != null) {
                EmbeddedMissedReviewCard(
                    outcome = outcome,
                    error = uiState.embeddedError,
                    onRetryAnalogy = onRetryAnalogy
                )
            }
        }
    }

    // 4. Complete Target Task + One Deliberate Exit Control
    Button(
        onClick = onCompleteTarget,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = !uiState.isActionBusy
    ) {
        Text(if (uiState.isActionBusy) "Saving..." else "Complete Target Task")
    }

    OutlinedButton(
        onClick = onRequestExit,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        enabled = !uiState.isActionBusy,
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
    ) {
        Text("Exit Session")
    }

    Text(
        text = "In-app session lock only • Back is disabled here; Home and other apps remain available.",
        style = MaterialTheme.typography.labelSmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

@Composable
private fun EmbeddedStudyingCard(
    session: ActiveTeachingSession,
    answerDraft: String,
    selectedConfidence: Int?,
    error: String?,
    onAnswerChange: (String) -> Unit,
    onConfidenceSelected: (Int) -> Unit,
    onSubmit: () -> Unit
) {
    val lesson = session.lesson
    val attempt = session.attempt
    val options = DiagnosticParser.parseOptionsJson(attempt.optionsJson)

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = lesson.workedExampleTitle,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
            )
            Text(
                text = lesson.conceptSummary,
                style = MaterialTheme.typography.bodySmall
            )
            lesson.workedExampleSteps.forEachIndexed { idx, step ->
                val text = if (step.startsWith("Step", ignoreCase = true) || step.firstOrNull()?.isDigit() == true) {
                    step
                } else {
                    "${idx + 1}. $step"
                }
                Text(text = text, style = MaterialTheme.typography.bodySmall)
            }
            Text(
                text = "Source: ${lesson.sourceReference}",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            HorizontalDivider()

            Text(
                text = "Practice Task (${formatQuestionKind(attempt.format)})",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = attempt.prompt,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )

            if (attempt.format == QuestionFormat.MULTIPLE_CHOICE && options.size == 4) {
                options.forEachIndexed { idx, optionText ->
                    val letter = ('A' + idx).toString()
                    val selected = answerDraft.equals(letter, ignoreCase = true)
                    OutlinedCard(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onAnswerChange(letter) },
                        border = if (selected) {
                            BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
                        } else {
                            CardDefaults.outlinedCardBorder()
                        }
                    ) {
                        Text(
                            text = "$letter. $optionText",
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            } else {
                OutlinedTextField(
                    value = answerDraft,
                    onValueChange = onAnswerChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Your answer") },
                    minLines = if (attempt.format == QuestionFormat.SHORT_ANSWER) 2 else 1,
                    maxLines = 4
                )
            }

            Text(
                text = "Confidence before submitting (1–5)",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold
            )
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                (1..5).forEach { level ->
                    val chosen = selectedConfidence == level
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

            error?.let { err ->
                Text(text = err, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error)
            }

            Button(
                onClick = onSubmit,
                modifier = Modifier.fillMaxWidth(),
                enabled = answerDraft.isNotBlank() && selectedConfidence != null
            ) {
                Text("Check Practice Answer")
            }
        }
    }
}

@Composable
private fun EmbeddedMissedReviewCard(
    outcome: TeachingTaskOutcome,
    error: String?,
    onRetryAnalogy: () -> Unit
) {
    val attempt = outcome.gradedAttempt
    val scorePercent = (ScorecardUtils.effectiveScore(attempt) * 100.0).roundToInt()
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Text(
                text = "Not Quite Yet ($scorePercent%) — Keep going!",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (!attempt.graderFeedback.isNullOrBlank()) {
                Text(
                    text = attempt.graderFeedback,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Text(
                text = "Expected: ${attempt.correctAnswer}",
                style = MaterialTheme.typography.bodySmall,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            error?.let { err ->
                Text(
                    text = err,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Button(onClick = onRetryAnalogy, modifier = Modifier.fillMaxWidth()) {
                Text("Try Again with a Different Analogy")
            }
        }
    }
}

@Composable
private fun SessionSummaryContent(
    uiState: InAppSessionUiState,
    session: SessionContractEntity,
    onRetrySync: () -> Unit,
    onBackToContract: () -> Unit,
    onContinueToRetake: () -> Unit
) {
    val completed = session.status == SessionStatus.COMPLETED
    val heroBg = if (completed) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.errorContainer
    }
    val heroFg = if (completed) {
        MaterialTheme.colorScheme.onPrimaryContainer
    } else {
        MaterialTheme.colorScheme.onErrorContainer
    }

    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = heroBg)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = if (completed) "Session Completed!" else "Exited Session Early",
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = heroFg
            )

            val unitTitle = listOf(session.unitCode, session.unitName)
                .filter { it.isNotBlank() }
                .joinToString(": ")
            Text(
                text = unitTitle,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                color = heroFg
            )

            Text(
                text = "Elapsed time: ${DiagnosticSelectionUtils.formatSecondsAsClock(uiState.elapsedSeconds)} • Target: ${session.targetSummary}",
                style = MaterialTheme.typography.bodySmall,
                color = heroFg
            )

            val stakeText = when {
                !session.isForceMode -> "Standard session (0 exam points at stake)."
                completed -> "Exam points protected: ${session.examPointCost} pts kept safe!"
                else -> "Early-exit price recorded: ${session.examPointCost} exam points forfeited."
            }
            Text(
                text = stakeText,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = heroFg
            )

            if (!session.exitReason.isNullOrBlank()) {
                Text(
                    text = "Logged exit reason: ${session.exitReason}",
                    style = MaterialTheme.typography.bodySmall,
                    color = heroFg
                )
            }

            if (uiState.markedPlanDone) {
                Text(
                    text = "Step 6 Study Plan updated: this task is marked Done.",
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = heroFg
                )
            }
        }
    }

    uiState.embeddedOutcome?.let { outcome ->
        if (outcome.passed) {
            val scorePct = (ScorecardUtils.effectiveScore(outcome.gradedAttempt) * 100.0).roundToInt()
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = "Guided Practice Task Passed ($scorePct%)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    if (!outcome.gradedAttempt.graderFeedback.isNullOrBlank()) {
                        Text(
                            text = outcome.gradedAttempt.graderFeedback,
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                    Text(
                        text = "Updated mastery: ${ScorecardUtils.masteryLabel(outcome.updatedKnowledgeEntry.masteryStatus)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                }
            }
        }
    }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (uiState.syncedUid != null) {
                Text(
                    text = "Session record saved locally and synced to Firebase! (User ID: ${uiState.syncedUid.take(8)}...)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else if (uiState.syncError != null) {
                Text(
                    text = "Saved locally, but Firebase sync failed: ${uiState.syncError}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error
                )
                OutlinedButton(
                    onClick = onRetrySync,
                    enabled = !uiState.isActionBusy
                ) {
                    Text("Retry Sync to Firebase")
                }
            } else {
                Text(
                    text = "Session saved locally on this device.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    OutlinedButton(
        onClick = onBackToContract,
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp)
    ) {
        Text("Back to Step 8: Force Mode Contract")
    }

    Button(
        onClick = onContinueToRetake,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
    ) {
        Text("Continue to Step 10: Retake Result")
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun EarlyExitDialog(
    session: SessionContractEntity,
    reasonDraft: String,
    onReasonChange: (String) -> Unit,
    onConfirmExit: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Confirm Early Exit?") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                val costText = if (session.isForceMode) {
                    "Leaving early costs ${session.examPointCost} exam points under your Force Mode contract."
                } else {
                    "You are ending this focus session before marking your target task complete."
                }
                Text(
                    text = costText,
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (session.isForceMode) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Pick or type a brief reason (logged to your record):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    SessionContractUtils.QUICK_EXIT_REASONS.forEach { preset ->
                        FilterChip(
                            selected = reasonDraft == preset,
                            onClick = { onReasonChange(preset) },
                            label = { Text(preset) }
                        )
                    }
                }

                OutlinedTextField(
                    value = reasonDraft,
                    onValueChange = onReasonChange,
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("Exit reason (min 3 characters)") },
                    minLines = 2,
                    maxLines = 3
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onConfirmExit,
                enabled = SessionContractUtils.isValidExitReason(reasonDraft),
                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
            ) {
                Text("Confirm Early Exit")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Stay in Session")
            }
        }
    )
}

@Composable
private fun SessionErrorCard(message: String) {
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

private fun formatQuestionKind(format: String): String {
    return when (format) {
        QuestionFormat.MULTIPLE_CHOICE -> "Multiple Choice"
        QuestionFormat.FILL_BLANK -> "Fill in the Blank"
        QuestionFormat.SHORT_ANSWER -> "Short Answer"
        else -> format
    }
}
