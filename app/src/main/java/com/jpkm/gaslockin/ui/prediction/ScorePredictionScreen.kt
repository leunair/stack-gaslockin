package com.jpkm.gaslockin.ui.prediction

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.CalibrationUtils
import com.jpkm.gaslockin.data.DiagnosticSelectionUtils
import com.jpkm.gaslockin.ui.components.GasLockInBannerTone
import com.jpkm.gaslockin.ui.components.GasLockInCard
import com.jpkm.gaslockin.ui.components.GasLockInHeroCard
import com.jpkm.gaslockin.ui.components.GasLockInHeroPill
import com.jpkm.gaslockin.ui.components.GasLockInPillBadge
import com.jpkm.gaslockin.ui.components.GasLockInPrimaryButton
import com.jpkm.gaslockin.ui.components.GasLockInStatusBanner
import com.jpkm.gaslockin.ui.theme.gasLockInColors
import kotlin.math.roundToInt

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ScorePredictionScreen(
    viewModel: ScorePredictionViewModel,
    onBack: () -> Unit,
    onContinueToScorecard: () -> Unit,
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
                            text = "Step 4 • Score Prediction",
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
                                contentDescription = "Back to Diagnostic"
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

            if (uiState.runId == null || uiState.totalQuestions == 0) {
                GasLockInCard {
                    Text(
                        text = "No completed diagnostic test yet",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Finish Step 3's timed diagnostic test first so we can record your prediction before revealing results.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GasLockInPrimaryButton(
                        text = "Back to Step 3: Timed Diagnostic",
                        onClick = onBack
                    )
                }
                return@Column
            }

            // Non-spoiler diagnostic summary card
            val semantic = MaterialTheme.gasLockInColors
            GasLockInCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Diagnostic Snapshot",
                        style = MaterialTheme.typography.titleLarge
                    )
                    GasLockInPillBadge(
                        text = "Results Sealed",
                        containerColor = semantic.activeContainer,
                        contentColor = semantic.onActiveContainer,
                        leadingIcon = Icons.Default.Lock
                    )
                }

                Text(
                    text = "Before seeing your scorecard, predict your score out of 100. Step 5 will reveal your actual score and calibration gap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SnapshotStatTile(
                        label = "Answered",
                        value = "${uiState.answeredCount}/${uiState.totalQuestions}",
                        sublabel = if (uiState.skippedCount > 0) "${uiState.skippedCount} skipped" else null,
                        modifier = Modifier.weight(1f)
                    )
                    SnapshotStatTile(
                        label = "Time",
                        value = DiagnosticSelectionUtils.formatSecondsAsClock(uiState.totalElapsedSeconds),
                        sublabel = null,
                        modifier = Modifier.weight(1f)
                    )
                    SnapshotStatTile(
                        label = "Avg Conf.",
                        value = "${"%.1f".format(uiState.averageConfidence)}/5",
                        sublabel = null,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            val lockedScore = uiState.lockedPredictedScore
            if (lockedScore == null) {
                val parsedTextScore = CalibrationUtils.parseScoreInput(uiState.predictedScoreText)
                GasLockInCard(shape = MaterialTheme.shapes.extraLarge) {
                    Text(
                        text = "PRE-RESULT COMMITMENT GATE",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Text(
                        text = "Predict your overall score (0–100)",
                        style = MaterialTheme.typography.titleLarge
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "${uiState.predictedScore}",
                                style = MaterialTheme.typography.displaySmall,
                                color = MaterialTheme.colorScheme.primary
                            )
                            Text(
                                text = "out of 100",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        OutlinedTextField(
                            value = uiState.predictedScoreText,
                            onValueChange = viewModel::onScoreTextChange,
                            shape = MaterialTheme.shapes.small,
                            label = { Text("Score (0-100)") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            singleLine = true,
                            isError = parsedTextScore == null,
                            modifier = Modifier.fillMaxWidth(0.52f)
                        )
                    }

                    Slider(
                        value = uiState.predictedScore.toFloat(),
                        onValueChange = { viewModel.onSliderChange(it.roundToInt().toFloat()) },
                        valueRange = 0f..100f,
                        enabled = !uiState.isSubmitting
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("0", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("50", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("100", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Text(
                        text = "Once locked, your prediction cannot be changed.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                uiState.errorMessage?.let { error ->
                    GasLockInStatusBanner(
                        message = error,
                        tone = GasLockInBannerTone.ERROR
                    )
                }

                GasLockInPrimaryButton(
                    text = if (uiState.isSubmitting) {
                        "Locking & Syncing..."
                    } else {
                        "Lock In Prediction & Sync to Firebase"
                    },
                    onClick = viewModel::lockPredictionAndSync,
                    enabled = !uiState.isSubmitting && parsedTextScore != null,
                    leadingIcon = Icons.Default.Lock
                )
            } else {
                GasLockInHeroCard {
                    GasLockInHeroPill(
                        text = "PREDICTION LOCKED",
                        leadingIcon = Icons.Default.Lock
                    )
                    Text(
                        text = "$lockedScore / 100",
                        style = MaterialTheme.typography.displaySmall,
                        color = Color.White
                    )
                    Text(
                        text = "Your prediction is locked and cannot be edited. Your actual score and calibration gap are now ready in Step 5.",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.9f)
                    )
                }

                uiState.syncedUid?.let { uid ->
                    GasLockInStatusBanner(
                        message = "Saved locally and synced to Firebase Firestore (User ID: ${uid.take(8)}...).",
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
                                enabled = !uiState.isSubmitting,
                                shape = CircleShape
                            ) {
                                Text("Retry Sync to Firebase")
                            }
                        }
                    )
                }

                GasLockInPrimaryButton(
                    text = "Continue to Step 5: Scorecard & Calibration Gap",
                    onClick = onContinueToScorecard
                )
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun SnapshotStatTile(
    label: String,
    value: String,
    sublabel: String?,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, MaterialTheme.gasLockInColors.cardBorder)
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = value,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            if (sublabel != null) {
                Text(
                    text = sublabel,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}
