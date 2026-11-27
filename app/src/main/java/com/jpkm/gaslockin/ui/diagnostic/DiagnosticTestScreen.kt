package com.jpkm.gaslockin.ui.diagnostic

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
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.DiagnosticPreset
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.data.QuestionFormat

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
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text("Step 3: Timed Diagnostic")
                        Text(
                            text = uiState.courseTitle.ifBlank { "Course" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
        }
    }
}

@Composable
private fun SetupContent(
    uiState: DiagnosticTestUiState,
    onSelectPreset: (DiagnosticPreset) -> Unit,
    onStart: () -> Unit,
    onContinueToPrediction: () -> Unit
) {
    Text(
        text = "Test what you already know before studying. Questions come strictly from your uploaded slides and are source-checked before the timer starts.",
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "Syllabus ready: ${uiState.confirmedUnitCount} confirmed unit(s) from ${uiState.materialCount} file(s)",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold
            )
            Text(
                text = "Mixes Multiple Choice, Fill in the Blank, and Short Answer. Results stay hidden until you predict your score in Step 4.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }

    uiState.previousCompletedCount?.let { completedCount ->
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.secondaryContainer
            )
        ) {
            Column(
                modifier = Modifier.padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Text(
                    text = "Latest diagnostic completed ($completedCount questions saved; score remains hidden until Step 4).",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSecondaryContainer
                )
                Button(
                    onClick = onContinueToPrediction,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Continue to Step 4: Score Prediction")
                }
            }
        }
    }

    Text(
        text = "Choose diagnostic length",
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold
    )

    DiagnosticPreset.entries.forEach { preset ->
        val selected = preset == uiState.selectedPreset
        val effectiveCount = minOf(preset.targetQuestions, uiState.confirmedUnitCount.coerceAtLeast(1))
        OutlinedCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectPreset(preset) },
            border = if (selected) {
                BorderStroke(2.dp, MaterialTheme.colorScheme.primary)
            } else {
                CardDefaults.outlinedCardBorder()
            },
            colors = if (selected) {
                CardDefaults.outlinedCardColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                )
            } else {
                CardDefaults.outlinedCardColors()
            }
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(14.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${preset.label}: $effectiveCount questions • ${preset.durationMinutes} min",
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.SemiBold
                    )
                    Text(
                        text = when (preset) {
                            DiagnosticPreset.QUICK -> "Fast check spread across your decks"
                            DiagnosticPreset.BALANCED -> "Recommended balance of topics and formats"
                            DiagnosticPreset.EXTENDED -> "Wider sample across more syllabus units"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                if (selected) {
                    Surface(
                        color = MaterialTheme.colorScheme.primary,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "Selected",
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onPrimary
                        )
                    }
                }
            }
        }
    }

    Spacer(modifier = Modifier.height(4.dp))

    Button(
        onClick = onStart,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = uiState.confirmedUnitCount > 0 && uiState.materialCount > 0
    ) {
        Text("Generate & Validate Diagnostic")
    }
}

@Composable
private fun GeneratingContent(
    uiState: DiagnosticTestUiState,
    onRetry: () -> Unit,
    onBackToSettings: () -> Unit
) {
    if (uiState.errorMessage == null) {
        Card(modifier = Modifier.fillMaxWidth()) {
            Column(
                modifier = Modifier.padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = uiState.progressText ?: "Preparing diagnostic questions...",
                    style = MaterialTheme.typography.bodyLarge
                )
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                Text(
                    text = "Each file is read once for drafting and checked again to confirm every question is answerable from your slides.",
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
                    OutlinedButton(onClick = onBackToSettings) {
                        Text("Back to Setup")
                    }
                }
            }
        }
    }
}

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

    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Question ${uiState.currentIndex + 1} of $totalQuestions",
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
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Surface(
                    color = MaterialTheme.colorScheme.primaryContainer,
                    shape = MaterialTheme.shapes.small
                ) {
                    Text(
                        text = "${question.unitCode}: ${question.unitName}",
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }

            if (question.isValidated) {
                Text(
                    text = "Validated • ${question.sourceReference}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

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
                    val chosen = uiState.confidenceSelected == level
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

    uiState.errorMessage?.let { error ->
        Text(
            text = error,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.error
        )
    }

    val isLastQuestion = uiState.currentIndex == uiState.questions.lastIndex
    Button(
        onClick = onSubmit,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = uiState.answerDraft.isNotBlank() && uiState.confidenceSelected != null
    ) {
        Text(if (isLastQuestion) "Finish Diagnostic" else "Submit & Next")
    }

    OutlinedButton(
        onClick = onSkip,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Skip / Don't Know")
    }
}

@Composable
private fun GradingContent() {
    Card(modifier = Modifier.fillMaxWidth()) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Text(
                text = "Grading quietly & syncing to Firebase...",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold
            )
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            Text(
                text = "Your score and answers stay hidden so you can predict your score in Step 4 first.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun CompletedContent(
    uiState: DiagnosticTestUiState,
    onRetrySync: () -> Unit,
    onContinueToPrediction: () -> Unit,
    onStartAnother: () -> Unit
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(
                text = "Diagnostic Complete!",
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "Answered ${uiState.answeredCount} of ${uiState.questions.size} question(s) • All ${uiState.validatedCount} validated against your files.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
            Text(
                text = "Time recorded: ${DiagnosticSelectionUtils.formatSecondsAsClock(uiState.totalElapsedSeconds)}",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }

    OutlinedCard(modifier = Modifier.fillMaxWidth()) {
        Text(
            text = "Your score and right/wrong answers are saved privately and hidden until Step 4 (Score Prediction).",
            modifier = Modifier.padding(14.dp),
            style = MaterialTheme.typography.bodyMedium
        )
    }

    if (uiState.syncedUid != null) {
        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
        ) {
            Text(
                text = "Saved locally and synced to Firebase Firestore! (User ID: ${uiState.syncedUid.take(8)}...)",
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
                Button(onClick = onRetrySync) {
                    Text("Retry Grading & Sync")
                }
            }
        }
    }

    Button(
        onClick = onContinueToPrediction,
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp),
        enabled = uiState.runId != null
    ) {
        Text("Continue to Step 4: Score Prediction")
    }

    OutlinedButton(
        onClick = onStartAnother,
        modifier = Modifier.fillMaxWidth()
    ) {
        Text("Run Another Diagnostic")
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
