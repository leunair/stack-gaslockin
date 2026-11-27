package com.jpkm.gaslockin.ui.scorecard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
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
import com.jpkm.gaslockin.data.MasteryStatus
import com.jpkm.gaslockin.ui.components.GasLockInBannerTone
import com.jpkm.gaslockin.ui.components.GasLockInCard
import com.jpkm.gaslockin.ui.components.GasLockInHeroCard
import com.jpkm.gaslockin.ui.components.GasLockInHeroPill
import com.jpkm.gaslockin.ui.components.GasLockInPillBadge
import com.jpkm.gaslockin.ui.components.GasLockInPrimaryButton
import com.jpkm.gaslockin.ui.components.GasLockInStatusBanner
import com.jpkm.gaslockin.ui.components.GasLockInTintedCard
import com.jpkm.gaslockin.ui.theme.gasLockInColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScorecardScreen(
    viewModel: ScorecardViewModel,
    onBack: () -> Unit,
    onContinueToStudyPlan: () -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showReviews by rememberSaveable { mutableStateOf(false) }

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
                            text = "Step 5 • Scorecard",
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
                                contentDescription = "Back to Prediction"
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

            if (!uiState.isUnlocked) {
                GasLockInCard {
                    GasLockInPillBadge(
                        text = "LOCKED",
                        containerColor = MaterialTheme.gasLockInColors.reviewContainer,
                        contentColor = MaterialTheme.gasLockInColors.onReviewContainer,
                        leadingIcon = Icons.Default.Lock
                    )
                    Text(
                        text = "Lock your prediction first",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Go back to Step 4 and lock in your 0–100 score prediction before unlocking your actual score and calibration gap.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GasLockInPrimaryButton(
                        text = "Back to Step 4: Score Prediction",
                        onClick = onBack
                    )
                }
                return@Column
            }

            // 1. Calibration Gap Hero Card
            val onHero = MaterialTheme.gasLockInColors.onHero
            GasLockInHeroCard {
                Text(
                    text = "CALIBRATION SCORECARD • STEP 5",
                    style = MaterialTheme.typography.labelSmall,
                    color = onHero.copy(alpha = 0.85f)
                )
                Text(
                    text = "Predicted vs. Actual Score",
                    style = MaterialTheme.typography.headlineSmall,
                    color = onHero
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroScoreTile(
                        label = "Predicted",
                        value = "${uiState.predictedScore}%",
                        modifier = Modifier.weight(1f)
                    )
                    HeroScoreTile(
                        label = "Actual",
                        value = "${uiState.actualScore}%",
                        modifier = Modifier.weight(1f)
                    )
                    val gapText = if (uiState.calibrationGap > 0) {
                        "+${uiState.calibrationGap}"
                    } else {
                        "${uiState.calibrationGap}"
                    }
                    HeroScoreTile(
                        label = "Gap",
                        value = gapText,
                        modifier = Modifier.weight(1f)
                    )
                }

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    uiState.interpretation?.let { interp ->
                        GasLockInHeroPill(text = interp.badge)
                    }
                    GasLockInHeroPill(
                        text = "Avg confidence: ${"%.1f".format(uiState.averageConfidence)} / 5.0"
                    )
                }

                uiState.interpretation?.let { interp ->
                    Text(
                        text = interp.summary,
                        style = MaterialTheme.typography.bodyMedium,
                        color = onHero.copy(alpha = 0.94f)
                    )
                }

                uiState.confidenceNote?.let { note ->
                    Text(
                        text = note,
                        style = MaterialTheme.typography.bodySmall,
                        color = onHero.copy(alpha = 0.86f)
                    )
                }
            }

            // 2. Accuracy by Question Format
            GasLockInCard {
                Text(
                    text = "Results by Question Format",
                    style = MaterialTheme.typography.titleLarge
                )
                uiState.formatBreakdowns.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.gasLockInColors.cardBorder)
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = item.label,
                                    style = MaterialTheme.typography.titleSmall,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                val subtitle = if (item.questionCount == 0) {
                                    "Not tested in this run"
                                } else {
                                    val confText = item.averageConfidence?.let {
                                        " • Avg conf ${"%.1f".format(it)}/5"
                                    }.orEmpty()
                                    "${item.questionCount} question(s)$confText • ~${item.averageElapsedSeconds}s avg"
                                }
                                Text(
                                    text = subtitle,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Text(
                                text = item.accuracyPercent?.let { "$it%" } ?: "—",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.primary
                            )
                        }
                        if (item.questionCount > 0) {
                            val fraction = ((item.accuracyPercent ?: 0) / 100f).coerceIn(0f, 1f)
                            LinearProgressIndicator(
                                progress = { fraction },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(7.dp)
                                    .clip(CircleShape),
                                trackColor = MaterialTheme.colorScheme.surfaceContainer
                            )
                        }
                    }
                }
            }

            // 3. Per-Unit Knowledge Map Breakdown
            GasLockInCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Topic Mastery",
                        style = MaterialTheme.typography.titleLarge
                    )
                    GasLockInPillBadge(
                        text = "${uiState.testedUnits.size} tested",
                        containerColor = MaterialTheme.gasLockInColors.activeContainer,
                        contentColor = MaterialTheme.gasLockInColors.onActiveContainer
                    )
                }
                Text(
                    text = "Ranked weakest first so your study plan targets what matters most.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                uiState.testedUnits.forEachIndexed { index, item ->
                    if (index > 0) {
                        HorizontalDivider(color = MaterialTheme.gasLockInColors.cardBorder)
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            val title = listOf(item.entry.unitCode, item.entry.unitName)
                                .filter { it.isNotBlank() }
                                .joinToString(" — ")
                            Text(
                                text = title,
                                style = MaterialTheme.typography.titleSmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            val weightNote = item.pastPaperWeight?.let { " • Past paper: $it pts" }.orEmpty()
                            Text(
                                text = "Score: ${item.accuracyPercent}%$weightNote",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        MasteryStatusBadge(
                            status = item.entry.masteryStatus,
                            label = item.masteryLabel
                        )
                    }
                }

                if (uiState.untestedUnitsCount > 0) {
                    GasLockInTintedCard(contentPadding = 12.dp) {
                        Text(
                            text = "${uiState.untestedUnitsCount} of ${uiState.totalUnitsCount} syllabus units remain marked Untested and are included in Step 6.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            // 4. Expandable Question-by-Question Review
            GasLockInCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Question Review (${uiState.questionReviews.size})",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Your answers, expected answers, and slide sources.",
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
                        uiState.questionReviews.forEach { row ->
                            QuestionReviewCard(row = row)
                        }
                    }
                }
            }

            // 5. Sync Status & CTA
            if (uiState.isSyncing) {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(CircleShape)
                    )
                    Text(
                        text = "Saving Knowledge Map to Firebase Firestore...",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            uiState.syncedUid?.let { uid ->
                GasLockInStatusBanner(
                    message = "Knowledge map (${uiState.totalUnitsCount} units) saved locally and synced to Firebase (User ID: ${uid.take(8)}...).",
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
                            enabled = !uiState.isSyncing,
                            shape = CircleShape
                        ) {
                            Text("Retry Sync to Firebase")
                        }
                    }
                )
            }

            GasLockInPrimaryButton(
                text = "Continue to Step 6: Study Plan",
                onClick = onContinueToStudyPlan
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun HeroScoreTile(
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
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 10.dp),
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
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = onHero
            )
        }
    }
}

@Composable
private fun QuestionReviewCard(row: QuestionReviewRow) {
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
        val validBadge = if (row.isValidated) "Source-checked" else "Review"
        Text(
            text = "$confText${row.elapsedSeconds}s • $validBadge: ${row.sourceReference}",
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

@Composable
private fun MasteryStatusBadge(status: String, label: String) {
    val semantic = MaterialTheme.gasLockInColors
    val (bg, fg) = when (status) {
        MasteryStatus.SOLID -> semantic.masteryContainer to semantic.onMasteryContainer
        MasteryStatus.NONE -> semantic.urgentContainer to semantic.onUrgentContainer
        MasteryStatus.SHAKY -> semantic.reviewContainer to semantic.onReviewContainer
        else -> MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.onSurfaceVariant
    }
    GasLockInPillBadge(
        text = label,
        containerColor = bg,
        contentColor = fg
    )
}
