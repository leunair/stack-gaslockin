package com.jpkm.gaslockin.ui.diagnostic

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
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.DiagnosticPreset
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.data.QuestionFormat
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
fun DiagnosticTestScreen(
    viewModel: DiagnosticTestViewModel,
    onBack: () -> Unit,
    onContinueToPrediction: () -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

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
                            text = "Step 3 • Timed Diagnostic",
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
                    if (uiState.phase != DiagnosticPhase.GRADING) {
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
                                    contentDescription = "Back to Units"
                                )
                            }
                        }
                    }
                },
                actions = {
                    if (uiState.phase == DiagnosticPhase.IN_PROGRESS) {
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
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            when (uiState.phase) {
                DiagnosticPhase.SETUP -> SetupContent(
                    uiState = uiState,
                    onSelectPreset = viewModel::selectPreset,
                    onStart = viewModel::startDiagnostic,
                    onContinueToPrediction = onContinueToPrediction
                )

                DiagnosticPhase.GENERATING -> GeneratingContent(
                    uiState = uiState,
                    onRetry = viewModel::startDiagnostic,
                    onBackToSettings = viewModel::returnToSetup
                )

                DiagnosticPhase.IN_PROGRESS -> InProgressContent(
                    uiState = uiState,
                    onAnswerDraftChange = viewModel::onAnswerDraftChange,
                    onConfidenceSelected = viewModel::onConfidenceSelected,
                    onSubmit = viewModel::submitCurrentAnswer,
                    onSkip = viewModel::skipCurrentQuestion
                )

                DiagnosticPhase.GRADING -> GradingContent()

                DiagnosticPhase.COMPLETED -> CompletedContent(
                    uiState = uiState,
                    onRetrySync = viewModel::retryGradeAndSync,
                    onContinueToPrediction = onContinueToPrediction,
                    onStartAnother = viewModel::startNewDiagnostic
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SetupContent(
    uiState: DiagnosticTestUiState,
    onSelectPreset: (DiagnosticPreset) -> Unit,
    onStart: () -> Unit,
    onContinueToPrediction: () -> Unit
) {
    GasLockInHeroCard {
        Text(
            text = "BASELINE CHECK • STEP 3",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f)
        )
        Text(
            text = "Timed Diagnostic Test",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White
        )
        Text(
            text = "Questions are drafted strictly from your uploaded slides and validated before the timer starts. Your score stays sealed until you predict it in Step 4.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.9f)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GasLockInHeroPill(text = "${uiState.confirmedUnitCount} confirmed units")
            GasLockInHeroPill(text = "${uiState.materialCount} file(s)")
            GasLockInHeroPill(text = "Results sealed until Step 4", leadingIcon = Icons.Default.Lock)
        }
    }

    uiState.previousCompletedCount?.let { completedCount ->
        val semantic = MaterialTheme.gasLockInColors
        GasLockInTintedCard(
            containerColor = semantic.masteryContainer,
            border = BorderStroke(1.dp, semantic.masteryAccent.copy(alpha = 0.4f)),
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
                    text = "Latest diagnostic saved ($completedCount questions)",
                    style = MaterialTheme.typography.titleSmall,
                    color = semantic.onMasteryContainer
                )
            }
            Text(
                text = "Your score and right/wrong answers remain hidden until Step 4.",
                style = MaterialTheme.typography.bodySmall,
                color = semantic.onMasteryContainer
            )
            GasLockInPrimaryButton(
                text = "Continue to Step 4: Score Prediction",
                onClick = onContinueToPrediction
            )
        }
    }

    GasLockInCard {
        Text(
            text = "Choose Diagnostic Length",
            style = MaterialTheme.typography.titleLarge
        )
        Text(
            text = "Mixes Multiple Choice, Fill in the Blank, and Short Answer.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        DiagnosticPreset.entries.forEach { preset ->
            val selected = preset == uiState.selectedPreset
            val effectiveCount = minOf(preset.targetQuestions, uiState.confirmedUnitCount.coerceAtLeast(1))
            val semantic = MaterialTheme.gasLockInColors

            Surface(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(MaterialTheme.shapes.medium)
                    .clickable { onSelectPreset(preset) },
                shape = MaterialTheme.shapes.medium,
                color = if (selected) {
                    semantic.activeContainer.copy(alpha = 0.55f)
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
                        .padding(14.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            if (preset == DiagnosticPreset.BALANCED) {
                                GasLockInPillBadge(
                                    text = "Recommended",
                                    containerColor = semantic.secondaryBadgeContainer,
                                    contentColor = semantic.onSecondaryBadgeContainer
                                )
                            }
                        }
                        Text(
                            text = "$effectiveCount questions • ${preset.durationMinutes} min",
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.primary
                        )
                        Text(
                            text = when (preset) {
                                DiagnosticPreset.QUICK -> "Fast check spread across your decks"
                                DiagnosticPreset.BALANCED -> "Balanced sample of topics and response formats"
                                DiagnosticPreset.EXTENDED -> "Wider coverage across more syllabus units"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    if (selected) {
                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.primaryContainer,
                            modifier = Modifier.size(30.dp)
                        ) {
                            Box(contentAlignment = Alignment.Center) {
                                Icon(
                                    imageVector = Icons.Default.Check,
                                    contentDescription = "Selected",
                                    tint = MaterialTheme.colorScheme.onPrimaryContainer,
                                    modifier = Modifier.size(16.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    GasLockInPrimaryButton(
        text = "Generate & Validate Diagnostic",
        onClick = onStart,
        enabled = uiState.confirmedUnitCount > 0 && uiState.materialCount > 0
    )
}

@Composable
private fun GeneratingContent(
    uiState: DiagnosticTestUiState,
    onRetry: () -> Unit,
    onBackToSettings: () -> Unit
) {
    if (uiState.errorMessage == null) {
        val semantic = MaterialTheme.gasLockInColors
        GasLockInTintedCard(
            containerColor = semantic.activeContainer,
            border = BorderStroke(1.dp, semantic.cobaltAccent.copy(alpha = 0.35f)),
            contentPadding = 18.dp
        ) {
            GasLockInPillBadge(
                text = "LIVE GEMINI • SOURCE VALIDATION",
                containerColor = MaterialTheme.colorScheme.primaryContainer,
                contentColor = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = uiState.progressText ?: "Preparing diagnostic questions...",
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
                text = "Each file is read once for drafting and checked again to confirm every question is directly answerable from your slides.",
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
                        onClick = onBackToSettings,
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
private fun InProgressContent(
    uiState: DiagnosticTestUiState,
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
                text = "Question ${uiState.currentIndex + 1} of $totalQuestions",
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
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GasLockInPillBadge(
                text = "${question.unitCode}: ${question.unitName}",
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentColor = MaterialTheme.colorScheme.onSurface
            )
            if (question.isValidated) {
                GasLockInPillBadge(
                    text = "Source-checked",
                    containerColor = semantic.masteryContainer,
                    contentColor = semantic.onMasteryContainer,
                    leadingIcon = Icons.Default.CheckCircle
                )
            }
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

    // Mandatory 1-5 confidence rating before submitting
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
            val chosen = uiState.confidenceSelected
            GasLockInPillBadge(
                text = if (chosen != null) "$chosen / 5" else "Required",
                containerColor = if (chosen != null) semantic.masteryContainer else semantic.reviewContainer,
                contentColor = if (chosen != null) semantic.onMasteryContainer else semantic.onReviewContainer
            )
        }
        Text(
            text = "1 = Pure guess   •   3 = Somewhat sure   •   5 = Very sure",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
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

    uiState.errorMessage?.let { error ->
        GasLockInStatusBanner(
            message = error,
            tone = GasLockInBannerTone.ERROR
        )
    }

    val isLastQuestion = uiState.currentIndex == uiState.questions.lastIndex
    GasLockInPrimaryButton(
        text = if (isLastQuestion) "Finish Diagnostic" else "Submit & Next",
        onClick = onSubmit,
        enabled = uiState.answerDraft.isNotBlank() && uiState.confidenceSelected != null
    )

    GasLockInTonalButton(
        text = "Skip / Don't Know",
        onClick = onSkip
    )
}

@Composable
private fun GradingContent() {
    val semantic = MaterialTheme.gasLockInColors
    GasLockInTintedCard(
        containerColor = semantic.activeContainer,
        border = BorderStroke(1.dp, semantic.cobaltAccent.copy(alpha = 0.35f)),
        contentPadding = 18.dp
    ) {
        GasLockInPillBadge(
            text = "RESULTS SEALED UNTIL STEP 4",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            leadingIcon = Icons.Default.Lock
        )
        Text(
            text = "Grading quietly & syncing to Firebase...",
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
            text = "Your score and right/wrong answers stay hidden so you can lock in your prediction in Step 4 first.",
            style = MaterialTheme.typography.bodySmall,
            color = semantic.onActiveContainer
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CompletedContent(
    uiState: DiagnosticTestUiState,
    onRetrySync: () -> Unit,
    onContinueToPrediction: () -> Unit,
    onStartAnother: () -> Unit
) {
    GasLockInHeroCard {
        Text(
            text = "DIAGNOSTIC COMPLETE",
            style = MaterialTheme.typography.labelSmall,
            color = Color.White.copy(alpha = 0.85f)
        )
        Text(
            text = "Diagnostic Saved!",
            style = MaterialTheme.typography.headlineMedium,
            color = Color.White
        )
        Text(
            text = "All responses are graded privately and locked behind Step 4's score prediction gate.",
            style = MaterialTheme.typography.bodySmall,
            color = Color.White.copy(alpha = 0.9f)
        )
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GasLockInHeroPill(text = "Answered ${uiState.answeredCount} / ${uiState.questions.size}")
            GasLockInHeroPill(text = "${uiState.validatedCount} source-checked", leadingIcon = Icons.Default.CheckCircle)
            GasLockInHeroPill(
                text = DiagnosticSelectionUtils.formatSecondsAsClock(uiState.totalElapsedSeconds)
            )
        }
    }

    GasLockInStatusBanner(
        message = "Your score and right/wrong answers stay hidden until you predict your score in Step 4.",
        tone = GasLockInBannerTone.INFO
    )

    if (uiState.syncedUid != null) {
        GasLockInStatusBanner(
            message = "Saved locally and synced to Firebase Firestore (User ID: ${uiState.syncedUid.take(8)}...).",
            tone = GasLockInBannerTone.SUCCESS
        )
    }

    uiState.errorMessage?.let { error ->
        GasLockInStatusBanner(
            message = error,
            tone = GasLockInBannerTone.ERROR,
            action = {
                Button(
                    onClick = onRetrySync,
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    )
                ) {
                    Text("Retry Grading & Sync")
                }
            }
        )
    }

    GasLockInPrimaryButton(
        text = "Continue to Step 4: Score Prediction",
        onClick = onContinueToPrediction,
        enabled = uiState.runId != null
    )

    GasLockInTonalButton(
        text = "Run Another Diagnostic",
        onClick = onStartAnother
    )
}

private fun formatDisplayName(format: String): String {
    return when (format) {
        QuestionFormat.MULTIPLE_CHOICE -> "Multiple Choice"
        QuestionFormat.FILL_BLANK -> "Fill in the Blank"
        QuestionFormat.SHORT_ANSWER -> "Short Answer"
        else -> format
    }
}
