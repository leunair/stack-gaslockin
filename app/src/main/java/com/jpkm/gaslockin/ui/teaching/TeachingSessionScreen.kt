package com.jpkm.gaslockin.ui.teaching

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.AlertDialog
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
import com.jpkm.gaslockin.data.ActiveTeachingSession
import com.jpkm.gaslockin.data.AttemptEntity
import com.jpkm.gaslockin.data.DiagnosticParser
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.data.MasteryStatus
import com.jpkm.gaslockin.data.QuestionFormat
import com.jpkm.gaslockin.data.ScorecardUtils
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
        containerColor = MaterialTheme.colorScheme.background,
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text(
                            text = "Step 7 • Teaching Session",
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
                        val semantic = MaterialTheme.gasLockInColors
                        Surface(
                            modifier = Modifier.padding(end = 16.dp),
                            color = semantic.activeContainer,
                            shape = CircleShape,
                            border = BorderStroke(1.dp, semantic.cobaltAccent.copy(alpha = 0.35f))
                        ) {
                            Text(
                                text = DiagnosticSelectionUtils.formatSecondsAsClock(uiState.elapsedSeconds),
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = semantic.onActiveContainer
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

            if (!uiState.hasUnitsAndMaterials || uiState.selectedUnitOption == null) {
                GasLockInCard {
                    Text(
                        text = "Course files and confirmed units needed",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Please finish Step 1 (upload slides) and Step 2 (confirm units) before starting a teaching session.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GasLockInPrimaryButton(
                        text = "Back to Step 6",
                        onClick = onBack
                    )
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

            Spacer(modifier = Modifier.height(12.dp))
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SelectedUnitHeaderCard(
    option: TeachingUnitOption,
    canSwitchUnit: Boolean,
    onSwitchUnitClick: () -> Unit
) {
    val unitTitle = listOf(option.unit.code, option.unit.name)
        .filter { it.isNotBlank() }
        .joinToString(": ")

    GasLockInCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            FlowRow(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                TeachingMasteryBadge(status = option.masteryStatus)
                if (option.isCompleted) {
                    DonePillBadge()
                }
            }
            OutlinedButton(
                onClick = onSwitchUnitClick,
                enabled = canSwitchUnit,
                shape = CircleShape,
                contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
            ) {
                Text("Switch Unit", style = MaterialTheme.typography.labelMedium)
            }
        }

        Text(
            text = unitTitle,
            style = MaterialTheme.typography.titleLarge,
            color = MaterialTheme.colorScheme.onSurface
        )

        Text(
            text = "Matched file: ${option.matchedFileName}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        option.planDay?.let { day ->
            if (day.reason.isNotBlank() || day.completionTask.isNotBlank()) {
                GasLockInTintedCard(contentPadding = 12.dp) {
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
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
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
    GasLockInTintedCard(contentPadding = 16.dp) {
        Text(
            text = "How this session works",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Text(
            text = "You'll get one concise worked example (under 200 words) from your matched slide file, followed by one source-checked adaptive practice task.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    errorMessage?.let { error ->
        GasLockInStatusBanner(
            message = error,
            tone = GasLockInBannerTone.ERROR
        )
    }

    GasLockInPrimaryButton(
        text = "Start Teaching Session",
        onClick = onStartSession,
        leadingIcon = Icons.Default.PlayArrow
    )

    GasLockInTonalButton(
        text = "Continue to Step 8: Force Mode Contract",
        onClick = onContinueToForceMode
    )
}

@Composable
private fun GeneratingPhaseContent(statusMessage: String?) {
    val semantic = MaterialTheme.gasLockInColors
    GasLockInTintedCard(
        containerColor = semantic.activeContainer,
        border = BorderStroke(1.dp, semantic.cobaltAccent.copy(alpha = 0.35f)),
        contentPadding = 18.dp
    ) {
        GasLockInPillBadge(
            text = "LIVE GEMINI • WORKED EXAMPLE",
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
        )
        Text(
            text = statusMessage ?: "Preparing worked example and practice task...",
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
            text = "Reading your matched slide file to build a brief worked example and verify the practice task against your slides.",
            style = MaterialTheme.typography.bodySmall,
            color = semantic.onActiveContainer
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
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
    val semantic = MaterialTheme.gasLockInColors

    // Part 1: Worked Example Card
    GasLockInCard {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (attemptNumber > 1) {
                    "Part 1 • Fresh Analogy (#$attemptNumber)"
                } else {
                    "Part 1 • Worked Example"
                },
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp)
            )
            GasLockInPillBadge(
                text = "From your slides",
                containerColor = semantic.secondaryBadgeContainer,
                contentColor = semantic.onSecondaryBadgeContainer
            )
        }

        Text(
            text = lesson.conceptSummary,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        HorizontalDivider(color = semantic.cardBorder)

        Text(
            text = lesson.workedExampleTitle,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.primary
        )

        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            lesson.workedExampleSteps.forEachIndexed { idx, stepText ->
                val display = if (stepText.startsWith("Step", ignoreCase = true) ||
                    stepText.firstOrNull()?.isDigit() == true
                ) {
                    stepText
                } else {
                    "${idx + 1}. $stepText"
                }
                GasLockInTintedCard(contentPadding = 12.dp) {
                    Text(
                        text = display,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }

        if (lesson.commonMistakeTip.isNotBlank()) {
            GasLockInStatusBanner(
                message = "Watch out for: ${lesson.commonMistakeTip}",
                tone = GasLockInBannerTone.WARNING
            )
        }

        Text(
            text = "Source: ${lesson.sourceReference}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    // Part 2: Adaptive Practice Task Card
    GasLockInCard {
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            GasLockInPillBadge(
                text = "Part 2 • ${formatDisplayName(attempt.format)}",
                containerColor = semantic.activeContainer,
                contentColor = semantic.onActiveContainer
            )
            GasLockInPillBadge(
                text = "Source-checked",
                containerColor = semantic.masteryContainer,
                contentColor = semantic.onMasteryContainer,
                leadingIcon = Icons.Default.CheckCircle
            )
        }

        Text(
            text = attempt.prompt,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )

        if (attempt.format == QuestionFormat.MULTIPLE_CHOICE && options.size == 4) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                options.forEachIndexed { idx, optionText ->
                    val letter = ('A' + idx).toString()
                    val isSelected = answerDraft.equals(letter, ignoreCase = true)
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .clickable { onAnswerDraftChange(letter) },
                        shape = MaterialTheme.shapes.medium,
                        color = if (isSelected) {
                            semantic.activeContainer.copy(alpha = 0.65f)
                        } else {
                            MaterialTheme.colorScheme.surfaceContainerLow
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
                                    MaterialTheme.colorScheme.surfaceContainerLowest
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
                value = answerDraft,
                onValueChange = onAnswerDraftChange,
                modifier = Modifier.fillMaxWidth(),
                shape = MaterialTheme.shapes.small,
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

    // Part 3: Required Confidence 1-5 Selector
    GasLockInCard(contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Confidence Before Submitting",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            GasLockInPillBadge(
                text = if (selectedConfidence != null) "$selectedConfidence / 5" else "Required",
                containerColor = if (selectedConfidence != null) semantic.masteryContainer else semantic.reviewContainer,
                contentColor = if (selectedConfidence != null) semantic.onMasteryContainer else semantic.onReviewContainer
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
    }

    errorMessage?.let { error ->
        GasLockInStatusBanner(
            message = error,
            tone = GasLockInBannerTone.ERROR
        )
    }

    GasLockInPrimaryButton(
        text = "Submit Answer",
        onClick = onSubmit,
        enabled = answerDraft.isNotBlank() && selectedConfidence != null
    )
}

@Composable
private fun GradingPhaseContent() {
    val semantic = MaterialTheme.gasLockInColors
    GasLockInTintedCard(
        containerColor = semantic.activeContainer,
        border = BorderStroke(1.dp, semantic.cobaltAccent.copy(alpha = 0.35f)),
        contentPadding = 18.dp
    ) {
        Text(
            text = "Grading your answer and updating your study map...",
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
    val semantic = MaterialTheme.gasLockInColors
    val cardBg = if (outcome.passed) semantic.masteryContainer else semantic.urgentContainer
    val cardFg = if (outcome.passed) semantic.onMasteryContainer else semantic.onUrgentContainer
    val borderAccent = if (outcome.passed) semantic.masteryAccent else semantic.urgentAccent

    // 1. Result Card
    GasLockInTintedCard(
        containerColor = cardBg,
        border = BorderStroke(1.5.dp, borderAccent.copy(alpha = 0.5f)),
        contentPadding = 18.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (outcome.passed) "Passed!" else "Not Quite Yet",
                style = MaterialTheme.typography.headlineSmall,
                color = cardFg
            )
            Surface(
                shape = CircleShape,
                color = MaterialTheme.colorScheme.surfaceContainerLowest
            ) {
                Text(
                    text = "$scorePercent%",
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 5.dp),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        if (!attempt.graderFeedback.isNullOrBlank()) {
            Text(
                text = attempt.graderFeedback,
                style = MaterialTheme.typography.bodyMedium,
                color = cardFg
            )
        }

        HorizontalDivider(color = cardFg.copy(alpha = 0.2f))

        Text(
            text = "Your answer: ${formatStudentAnswerDisplay(attempt)}",
            style = MaterialTheme.typography.bodySmall,
            color = cardFg
        )
        Text(
            text = "Expected answer: ${formatExpectedAnswerDisplay(attempt)}",
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.SemiBold,
            color = cardFg
        )
        if (attempt.rubric.isNotBlank()) {
            Text(
                text = "Explanation: ${attempt.rubric}",
                style = MaterialTheme.typography.bodySmall,
                color = cardFg
            )
        }
        Text(
            text = "Source: ${attempt.sourceReference}",
            style = MaterialTheme.typography.labelSmall,
            color = cardFg.copy(alpha = 0.85f)
        )
    }

    // 2. Progress Update Card
    GasLockInCard(contentPadding = 16.dp) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Updated Unit Mastery",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            TeachingMasteryBadge(status = outcome.updatedKnowledgeEntry.masteryStatus)
        }

        if (outcome.markedPlanDone) {
            GasLockInStatusBanner(
                message = "Step 6 Study Plan updated: this unit's task is now marked Done.",
                tone = GasLockInBannerTone.SUCCESS
            )
        }

        if (outcome.syncedUid != null) {
            Text(
                text = "Saved locally and synced to Firebase (User ID: ${outcome.syncedUid.take(8)}...).",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        } else if (outcome.syncError != null) {
            GasLockInStatusBanner(
                message = "Saved on this phone, but Firebase sync failed: ${outcome.syncError}",
                tone = GasLockInBannerTone.ERROR,
                action = {
                    OutlinedButton(
                        onClick = onRetrySync,
                        enabled = !isRetryingSync,
                        shape = CircleShape
                    ) {
                        Text(if (isRetryingSync) "Syncing..." else "Retry Sync to Firebase")
                    }
                }
            )
        }
    }

    errorMessage?.let { error ->
        GasLockInStatusBanner(
            message = error,
            tone = GasLockInBannerTone.ERROR
        )
    }

    // 3. Action Buttons
    if (!outcome.passed) {
        GasLockInPrimaryButton(
            text = "Try Again with a Different Analogy",
            onClick = onRetryAnalogy
        )
        GasLockInTonalButton(
            text = "Switch Unit",
            onClick = onSwitchUnit
        )
    } else {
        if (hasNextIncompleteUnit) {
            GasLockInPrimaryButton(
                text = "Study Next Unit",
                onClick = onStudyNextUnit
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            OutlinedButton(
                onClick = onRetryAnalogy,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = CircleShape
            ) {
                Text("Practice Again")
            }
            OutlinedButton(
                onClick = onSwitchUnit,
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp),
                shape = CircleShape
            ) {
                Text("Switch Unit")
            }
        }
    }

    GasLockInTonalButton(
        text = "Continue to Step 8: Force Mode Contract",
        onClick = onContinueToForceMode
    )
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitPickerDialog(
    options: List<TeachingUnitOption>,
    selectedUnitId: Long?,
    onSelectUnit: (Long) -> Unit,
    onDismiss: () -> Unit
) {
    val semantic = MaterialTheme.gasLockInColors
    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        title = {
            Text(
                text = "Choose a Syllabus Unit",
                style = MaterialTheme.typography.titleLarge
            )
        },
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
                        Surface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(MaterialTheme.shapes.medium)
                                .clickable { onSelectUnit(option.unit.id) },
                            shape = MaterialTheme.shapes.medium,
                            color = if (isSelected) {
                                semantic.activeContainer.copy(alpha = 0.55f)
                            } else {
                                MaterialTheme.colorScheme.surfaceContainerLow
                            },
                            border = if (isSelected) {
                                BorderStroke(2.dp, semantic.cobaltAccent)
                            } else {
                                BorderStroke(1.dp, semantic.cardBorder)
                            }
                        ) {
                            Column(
                                modifier = Modifier.padding(12.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = "$rankPrefix$codePrefix${option.unit.name}",
                                        modifier = Modifier
                                            .weight(1f)
                                            .padding(end = 8.dp),
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    if (isSelected) {
                                        Icon(
                                            imageVector = Icons.Filled.Check,
                                            contentDescription = "Selected",
                                            tint = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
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
    val semantic = MaterialTheme.gasLockInColors
    val (bg, fg) = when (status) {
        MasteryStatus.SOLID -> semantic.masteryContainer to semantic.onMasteryContainer
        MasteryStatus.NONE -> semantic.urgentContainer to semantic.onUrgentContainer
        MasteryStatus.SHAKY -> semantic.reviewContainer to semantic.onReviewContainer
        else -> MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.onSurfaceVariant
    }
    GasLockInPillBadge(
        text = ScorecardUtils.masteryLabel(status),
        containerColor = bg,
        contentColor = fg
    )
}

@Composable
private fun DonePillBadge() {
    val semantic = MaterialTheme.gasLockInColors
    GasLockInPillBadge(
        text = "Done",
        containerColor = semantic.masteryContainer,
        contentColor = semantic.onMasteryContainer,
        leadingIcon = Icons.Default.CheckCircle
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
