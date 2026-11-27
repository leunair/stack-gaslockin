package com.jpkm.gaslockin.ui.session

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.ActiveTeachingSession
import com.jpkm.gaslockin.data.DiagnosticParser
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.data.MasteryStatus
import com.jpkm.gaslockin.data.QuestionFormat
import com.jpkm.gaslockin.data.ScorecardUtils
import com.jpkm.gaslockin.data.SessionContractEntity
import com.jpkm.gaslockin.data.SessionContractUtils
import com.jpkm.gaslockin.data.SessionStatus
import com.jpkm.gaslockin.data.TeachingTaskOutcome
import com.jpkm.gaslockin.ui.components.GasLockInBannerTone
import com.jpkm.gaslockin.ui.components.GasLockInCard
import com.jpkm.gaslockin.ui.components.GasLockInPillBadge
import com.jpkm.gaslockin.ui.components.GasLockInPrimaryButton
import com.jpkm.gaslockin.ui.components.GasLockInStatusBanner
import com.jpkm.gaslockin.ui.components.GasLockInTintedCard
import com.jpkm.gaslockin.ui.components.GasLockInTonalButton
import com.jpkm.gaslockin.ui.theme.gasLockInColors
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

    Scaffold(
        modifier = modifier.fillMaxSize(),
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (uiState.isLoading) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
                Text(
                    text = "Starting your focus session...",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                return@Column
            }

            val session = uiState.session
            if (session == null) {
                GasLockInCard {
                    Text(
                        text = uiState.errorMessage ?: "Session contract unavailable",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    GasLockInPrimaryButton(
                        text = "Back to Step 8: Force Mode Contract",
                        onClick = onBackToContract
                    )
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

            Spacer(modifier = Modifier.height(12.dp))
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

@OptIn(ExperimentalLayoutApi::class)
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
    val semantic = MaterialTheme.gasLockInColors

    // 1. Signature Lock-In Timer Ring Card (28dp rounded surface)
    GasLockInCard(
        shape = MaterialTheme.shapes.extraLarge,
        contentPadding = 20.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            GasLockInPillBadge(
                text = "IN-APP FOCUS LOCK",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                leadingIcon = Icons.Default.Lock
            )
            GasLockInPillBadge(
                text = if (session.isForceMode) {
                    "${session.examPointCost} pts at stake"
                } else {
                    "Standard Focus"
                },
                containerColor = if (session.isForceMode) {
                    semantic.urgentContainer
                } else {
                    semantic.activeContainer
                },
                contentColor = if (session.isForceMode) {
                    semantic.onUrgentContainer
                } else {
                    semantic.onActiveContainer
                }
            )
        }

        // Centered 196dp circular countdown timer ring
        val trackColor = MaterialTheme.colorScheme.surfaceContainerHigh
        val arcColor = if (uiState.remainingSeconds == 0) {
            semantic.masteryAccent
        } else {
            MaterialTheme.colorScheme.primaryContainer
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .padding(vertical = 8.dp),
            contentAlignment = Alignment.Center
        ) {
            Box(
                modifier = Modifier.size(196.dp),
                contentAlignment = Alignment.Center
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val strokePx = 10.dp.toPx()
                    val inset = strokePx / 2f
                    val arcSize = Size(size.width - strokePx, size.height - strokePx)

                    drawCircle(
                        color = trackColor,
                        radius = (size.minDimension - strokePx) / 2f,
                        style = Stroke(width = strokePx)
                    )
                    drawArc(
                        color = arcColor,
                        startAngle = -90f,
                        sweepAngle = 360f * progressFraction,
                        useCenter = false,
                        topLeft = Offset(inset, inset),
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                }

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Text(
                        text = DiagnosticSelectionUtils.formatSecondsAsClock(uiState.remainingSeconds),
                        style = MaterialTheme.typography.displaySmall,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = if (uiState.remainingSeconds == 0) "TIME REACHED" else "REMAINING",
                        style = MaterialTheme.typography.labelSmall,
                        color = if (uiState.remainingSeconds == 0) {
                            semantic.masteryAccent
                        } else {
                            MaterialTheme.colorScheme.onSurfaceVariant
                        }
                    )
                }
            }
        }

        val timeHint = if (uiState.remainingSeconds == 0) {
            "Target time reached — complete your task or tap Exit Session"
        } else {
            "Ends at ${SessionContractUtils.formatClockTime(session.plannedEndMillis)} • ${session.durationMinutes} min contract"
        }
        Text(
            text = timeHint,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth()
        )
    }

    // 2. Target Unit & Completion Goal
    GasLockInCard(contentPadding = 16.dp) {
        val unitTitle = listOf(session.unitCode, session.unitName)
            .filter { it.isNotBlank() }
            .joinToString(": ")
        Text(
            text = unitTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "Target: ${session.targetSummary}",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            val (masteryBg, masteryFg) = when (uiState.masteryStatus) {
                MasteryStatus.SOLID -> semantic.masteryContainer to semantic.onMasteryContainer
                MasteryStatus.NONE -> semantic.urgentContainer to semantic.onUrgentContainer
                MasteryStatus.SHAKY -> semantic.reviewContainer to semantic.onReviewContainer
                else -> MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.onSurfaceVariant
            }
            GasLockInPillBadge(
                text = ScorecardUtils.masteryLabel(uiState.masteryStatus),
                containerColor = masteryBg,
                contentColor = masteryFg
            )
            if (uiState.matchedFileName.isNotBlank()) {
                GasLockInPillBadge(
                    text = uiState.matchedFileName,
                    containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                    contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }

    uiState.errorMessage?.let { err ->
        GasLockInStatusBanner(
            message = err,
            tone = GasLockInBannerTone.ERROR
        )
    }

    // 3. Embedded Guided Study Task
    when (uiState.embeddedPhase) {
        EmbeddedTaskPhase.IDLE -> {
            GasLockInCard(contentPadding = 16.dp) {
                Text(
                    text = "Study inside this focus session",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "Load a worked example and 1 source-checked task from your slide PDF right here. Passing automatically completes your contract!",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                uiState.embeddedError?.let { err ->
                    GasLockInStatusBanner(
                        message = err,
                        tone = GasLockInBannerTone.ERROR
                    )
                }
                GasLockInTonalButton(
                    text = "Load Guided Worked Example & Practice Task",
                    onClick = onStartGuidedTask,
                    enabled = !uiState.isActionBusy,
                    leadingIcon = Icons.Default.PlayArrow
                )
            }
        }

        EmbeddedTaskPhase.GENERATING -> {
            GasLockInTintedCard(
                containerColor = semantic.activeContainer,
                border = BorderStroke(1.dp, semantic.cobaltAccent.copy(alpha = 0.35f)),
                contentPadding = 16.dp
            ) {
                GasLockInPillBadge(
                    text = "LIVE GEMINI • WORKED EXAMPLE",
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
                Text(
                    text = uiState.embeddedStatusMessage ?: "Preparing worked example...",
                    style = MaterialTheme.typography.titleSmall,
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
            GasLockInTintedCard(
                containerColor = semantic.activeContainer,
                border = BorderStroke(1.dp, semantic.cobaltAccent.copy(alpha = 0.35f)),
                contentPadding = 16.dp
            ) {
                Text(
                    text = "Grading your answer...",
                    style = MaterialTheme.typography.titleSmall,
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
    GasLockInPrimaryButton(
        text = if (uiState.isActionBusy) "Saving..." else "Complete Target Task",
        onClick = onCompleteTarget,
        enabled = !uiState.isActionBusy,
        leadingIcon = Icons.Default.CheckCircle
    )

    OutlinedButton(
        onClick = onRequestExit,
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp),
        shape = CircleShape,
        enabled = !uiState.isActionBusy,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.error),
        colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error)
    ) {
        Text("Exit Session", style = MaterialTheme.typography.labelLarge)
    }

    Text(
        text = "In-app session lock only — Back is disabled here; Home, Recents, and other apps remain available.",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier.fillMaxWidth()
    )
}

@OptIn(ExperimentalLayoutApi::class)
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
    val semantic = MaterialTheme.gasLockInColors

    GasLockInCard(contentPadding = 16.dp) {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GasLockInPillBadge(
                text = "Worked Example",
                containerColor = semantic.secondaryBadgeContainer,
                contentColor = semantic.onSecondaryBadgeContainer
            )
            GasLockInPillBadge(
                text = "Source-checked",
                containerColor = semantic.masteryContainer,
                contentColor = semantic.onMasteryContainer,
                leadingIcon = Icons.Default.CheckCircle
            )
        }

        Text(
            text = lesson.workedExampleTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = lesson.conceptSummary,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface
        )
        lesson.workedExampleSteps.forEachIndexed { idx, step ->
            val text = if (step.startsWith("Step", ignoreCase = true) || step.firstOrNull()?.isDigit() == true) {
                step
            } else {
                "${idx + 1}. $step"
            }
            GasLockInTintedCard(contentPadding = 10.dp) {
                Text(
                    text = text,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Text(
            text = "Source: ${lesson.sourceReference}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        HorizontalDivider(color = semantic.cardBorder)

        Text(
            text = "Practice Task (${formatQuestionKind(attempt.format)})",
            style = MaterialTheme.typography.titleSmall,
            color = MaterialTheme.colorScheme.primary
        )
        Text(
            text = attempt.prompt,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (attempt.format == QuestionFormat.MULTIPLE_CHOICE && options.size == 4) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                options.forEachIndexed { idx, optionText ->
                    val letter = ('A' + idx).toString()
                    val selected = answerDraft.equals(letter, ignoreCase = true)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onAnswerChange(letter) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (selected) {
                            semantic.activeContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
                        },
                        border = if (selected) {
                            BorderStroke(2.dp, semantic.cobaltAccent)
                        } else {
                            BorderStroke(1.dp, semantic.cardBorder)
                        }
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainerLowest
                                },
                                modifier = Modifier.size(30.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Text(
                                        text = letter,
                                        style = MaterialTheme.typography.labelMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = if (selected) {
                                            MaterialTheme.colorScheme.onPrimaryContainer
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        }
                                    )
                                }
                            }
                            Text(
                                text = optionText,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }
        } else {
            OutlinedTextField(
                value = answerDraft,
                onValueChange = onAnswerChange,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
                label = { Text("Your answer") },
                minLines = if (attempt.format == QuestionFormat.SHORT_ANSWER) 2 else 1,
                maxLines = 4
            )
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Confidence before submitting",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            GasLockInPillBadge(
                text = if (selectedConfidence != null) "$selectedConfidence / 5" else "Required",
                containerColor = if (selectedConfidence != null) semantic.masteryContainer else semantic.reviewContainer,
                contentColor = if (selectedConfidence != null) semantic.onMasteryContainer else semantic.onReviewContainer
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            (1..5).forEach { level ->
                val chosen = selectedConfidence == level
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

        error?.let { err ->
            GasLockInStatusBanner(
                message = err,
                tone = GasLockInBannerTone.ERROR
            )
        }

        GasLockInPrimaryButton(
            text = "Check Practice Answer",
            onClick = onSubmit,
            enabled = answerDraft.isNotBlank() && selectedConfidence != null
        )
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
    val semantic = MaterialTheme.gasLockInColors
    GasLockInTintedCard(
        containerColor = semantic.urgentContainer,
        border = BorderStroke(1.5.dp, semantic.urgentAccent.copy(alpha = 0.45f)),
        contentPadding = 16.dp
    ) {
        Text(
            text = "Not Quite Yet ($scorePercent%) — Keep going!",
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.Bold,
            color = semantic.onUrgentContainer
        )
        if (!attempt.graderFeedback.isNullOrBlank()) {
            Text(
                text = attempt.graderFeedback,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.onUrgentContainer
            )
        }
        Text(
            text = "Expected: ${attempt.correctAnswer}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = semantic.onUrgentContainer
        )
        error?.let { err ->
            Text(
                text = err,
                style = MaterialTheme.typography.bodySmall,
                color = semantic.onUrgentContainer
            )
        }
        GasLockInPrimaryButton(
            text = "Try Again with a Different Analogy",
            onClick = onRetryAnalogy
        )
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
    val semantic = MaterialTheme.gasLockInColors
    val heroBg = if (completed) semantic.masteryContainer else semantic.urgentContainer
    val heroFg = if (completed) semantic.onMasteryContainer else semantic.onUrgentContainer
    val borderAccent = if (completed) semantic.masteryAccent else semantic.urgentAccent

    GasLockInTintedCard(
        containerColor = heroBg,
        border = BorderStroke(1.5.dp, borderAccent.copy(alpha = 0.5f)),
        contentPadding = 18.dp
    ) {
        GasLockInPillBadge(
            text = if (completed) "COMPLETED" else "EXITED EARLY",
            containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
            contentColor = MaterialTheme.colorScheme.onSurface,
            leadingIcon = if (completed) Icons.Default.CheckCircle else Icons.Default.Warning
        )
        Text(
            text = if (completed) "Session Completed!" else "Exited Session Early",
            style = MaterialTheme.typography.headlineSmall,
            color = heroFg
        )

        val unitTitle = listOf(session.unitCode, session.unitName)
            .filter { it.isNotBlank() }
            .joinToString(": ")
        Text(
            text = unitTitle,
            style = MaterialTheme.typography.titleMedium,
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
                fontWeight = FontWeight.SemiBold,
                color = heroFg
            )
        }
    }

    uiState.embeddedOutcome?.let { outcome ->
        if (outcome.passed) {
            val scorePct = (ScorecardUtils.effectiveScore(outcome.gradedAttempt) * 100.0).roundToInt()
            GasLockInCard(contentPadding = 16.dp) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Guided Practice Task Passed",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    GasLockInPillBadge(
                        text = "$scorePct%",
                        containerColor = semantic.masteryContainer,
                        contentColor = semantic.onMasteryContainer,
                        leadingIcon = Icons.Default.CheckCircle
                    )
                }
                if (!outcome.gradedAttempt.graderFeedback.isNullOrBlank()) {
                    Text(
                        text = outcome.gradedAttempt.graderFeedback,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Text(
                    text = "Updated mastery: ${ScorecardUtils.masteryLabel(outcome.updatedKnowledgeEntry.masteryStatus)}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium
                )
            }
        }
    }

    if (uiState.syncedUid != null) {
        GasLockInStatusBanner(
            message = "Session record saved locally and synced to Firebase (User ID: ${uiState.syncedUid.take(8)}...).",
            tone = GasLockInBannerTone.SUCCESS
        )
    } else if (uiState.syncError != null) {
        GasLockInStatusBanner(
            message = "Saved locally, but Firebase sync failed: ${uiState.syncError}",
            tone = GasLockInBannerTone.ERROR,
            action = {
                OutlinedButton(
                    onClick = onRetrySync,
                    enabled = !uiState.isActionBusy,
                    shape = CircleShape
                ) {
                    Text("Retry Sync to Firebase")
                }
            }
        )
    } else {
        GasLockInStatusBanner(
            message = "Session saved locally on this device.",
            tone = GasLockInBannerTone.INFO
        )
    }

    GasLockInPrimaryButton(
        text = "Continue to Step 10: Retake Result",
        onClick = onContinueToRetake
    )

    GasLockInTonalButton(
        text = "Back to Step 8: Force Mode Contract",
        onClick = onBackToContract
    )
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
        shape = MaterialTheme.shapes.large,
        title = {
            Text(
                text = "Confirm Early Exit?",
                style = MaterialTheme.typography.titleLarge
            )
        },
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
                    color = if (session.isForceMode) {
                        MaterialTheme.colorScheme.error
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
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
                    shape = MaterialTheme.shapes.small,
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
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                )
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

private fun formatQuestionKind(format: String): String {
    return when (format) {
        QuestionFormat.MULTIPLE_CHOICE -> "Multiple Choice"
        QuestionFormat.FILL_BLANK -> "Fill in the Blank"
        QuestionFormat.SHORT_ANSWER -> "Short Answer"
        else -> format
    }
}
