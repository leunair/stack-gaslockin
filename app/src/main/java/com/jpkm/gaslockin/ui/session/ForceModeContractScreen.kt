package com.jpkm.gaslockin.ui.session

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Menu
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
import androidx.compose.material3.Switch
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
import com.jpkm.gaslockin.data.ScorecardUtils
import com.jpkm.gaslockin.data.SessionContractEntity
import com.jpkm.gaslockin.data.SessionContractUtils
import com.jpkm.gaslockin.data.SessionStatus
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ForceModeContractScreen(
    viewModel: ForceModeContractViewModel,
    onBack: () -> Unit,
    onStartInAppSession: (Long) -> Unit = {},
    onContinueToRetake: () -> Unit = {},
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
                            text = "Step 8 • Force Mode Contract",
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
                        IconButton(onClick = onOpenDrawer, enabled = !uiState.isSaving) {
                            Icon(
                                imageVector = Icons.Default.Menu,
                                contentDescription = "Open Session Picker"
                            )
                        }
                    } else {
                        IconButton(onClick = onBack, enabled = !uiState.isSaving) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                                contentDescription = "Back to Teaching Session"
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

            if (!uiState.hasConfirmedUnits || uiState.selectedOption == null) {
                GasLockInCard {
                    Text(
                        text = "Confirm syllabus units first",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Please confirm at least one syllabus unit in Step 2 before setting a study session contract.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    GasLockInPrimaryButton(
                        text = "Back to Step 7",
                        onClick = onBack
                    )
                }
                return@Column
            }

            val selected = uiState.selectedOption!!
            val endPreviewMillis = SessionContractUtils.computePlannedEndMillis(
                startMillis = uiState.previewStartMillis,
                durationMinutes = uiState.durationMinutes
            )
            val startText = SessionContractUtils.formatClockTime(uiState.previewStartMillis)
            val endText = SessionContractUtils.formatClockTime(endPreviewMillis)
            val cost = selected.costEstimate
            val semantic = MaterialTheme.gasLockInColors

            // 1. Contract Hero Card
            val onHero = semantic.onHero
            GasLockInHeroCard {
                Text(
                    text = "FOCUS CONTRACT • STEP 8",
                    style = MaterialTheme.typography.labelSmall,
                    color = onHero.copy(alpha = 0.85f)
                )
                Text(
                    text = "Force Mode Contract",
                    style = MaterialTheme.typography.headlineSmall,
                    color = onHero
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GasLockInHeroPill(
                        text = if (uiState.isForceMode) {
                            "Stake: ${cost.points} exam pts"
                        } else {
                            "Standard Focus • 0 pts"
                        },
                        leadingIcon = if (uiState.isForceMode) Icons.Default.Lock else null
                    )
                    GasLockInHeroPill(
                        text = "${uiState.durationMinutes} min • $startText → $endText",
                        leadingIcon = Icons.Default.DateRange
                    )
                }
                if (uiState.isForceMode) {
                    Text(
                        text = cost.basis,
                        style = MaterialTheme.typography.bodySmall,
                        color = onHero.copy(alpha = 0.9f)
                    )
                }
            }

            // 2. Opt-in Force Mode Card (with honest D7 disclosure)
            GasLockInCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .padding(end = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text(
                            text = "Force Mode (Opt-In)",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Price leaving early in exam points during your focus session.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = uiState.isForceMode,
                        onCheckedChange = viewModel::onForceModeToggle,
                        enabled = !uiState.isSaving
                    )
                }

                GasLockInStatusBanner(
                    message = "In-app lock only: Keeps your study screen full-screen with Back disabled until you finish your target or confirm Exit. Home, Recents, and other apps remain available.",
                    tone = GasLockInBannerTone.INFO
                )
            }

            // 3. Target Unit & Completion Goal Card
            GasLockInCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Target Unit & Goal",
                        style = MaterialTheme.typography.titleLarge
                    )
                    OutlinedButton(
                        onClick = { showUnitPicker = true },
                        enabled = !uiState.isSaving,
                        shape = CircleShape,
                        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 6.dp)
                    ) {
                        Text("Switch Unit", style = MaterialTheme.typography.labelMedium)
                    }
                }

                val titleText = listOf(selected.unit.code, selected.unit.name)
                    .filter { it.isNotBlank() }
                    .joinToString(": ")
                Text(
                    text = titleText,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    ContractMasteryPill(status = selected.masteryStatus)
                    if (selected.isCompleted) {
                        GasLockInPillBadge(
                            text = "Plan task done",
                            containerColor = semantic.masteryContainer,
                            contentColor = semantic.onMasteryContainer,
                            leadingIcon = Icons.Default.CheckCircle
                        )
                    }
                }

                OutlinedTextField(
                    value = uiState.targetSummaryDraft,
                    onValueChange = viewModel::onTargetSummaryChange,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    label = { Text("What counts as finishing this session") },
                    minLines = 2,
                    maxLines = 4,
                    enabled = !uiState.isSaving
                )
            }

            // 4. Session Length & Schedule Card
            GasLockInCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Session Length",
                        style = MaterialTheme.typography.titleLarge
                    )
                    GasLockInPillBadge(
                        text = "$startText → $endText",
                        containerColor = semantic.activeContainer,
                        contentColor = semantic.onActiveContainer
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    SessionContractUtils.DURATION_PRESETS.forEach { mins ->
                        val chosen = uiState.durationMinutes == mins
                        Button(
                            onClick = { viewModel.onDurationSelected(mins) },
                            modifier = Modifier
                                .weight(1f)
                                .height(46.dp),
                            enabled = !uiState.isSaving,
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
                                text = "${mins}m",
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }

                Text(
                    text = "Planned duration: ${uiState.durationMinutes} min",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // 5. Early-Exit Price Summary Card
            GasLockInTintedCard(
                containerColor = if (uiState.isForceMode) {
                    semantic.reviewContainer
                } else {
                    MaterialTheme.colorScheme.surfaceContainerLow
                },
                border = BorderStroke(
                    1.dp,
                    if (uiState.isForceMode) {
                        semantic.reviewAccent.copy(alpha = 0.45f)
                    } else {
                        semantic.cardBorder
                    }
                ),
                contentPadding = 16.dp
            ) {
                val fg = if (uiState.isForceMode) {
                    semantic.onReviewContainer
                } else {
                    MaterialTheme.colorScheme.onSurface
                }
                Text(
                    text = if (uiState.isForceMode) {
                        "Early-Exit Stake: ${cost.points} exam points"
                    } else {
                        "Early-Exit Stake: 0 points (Force Mode off)"
                    },
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = fg
                )
                Text(
                    text = if (uiState.isForceMode) {
                        "${cost.basis}. Completing your target protects these points; exiting early logs your exit reason."
                    } else {
                        "Turn Force Mode on if you want an exam-point commitment attached to leaving early."
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (uiState.isForceMode) fg else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            if (uiState.isSaving) {
                LinearProgressIndicator(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape)
                )
            }

            uiState.errorMessage?.let { err ->
                GasLockInStatusBanner(
                    message = err,
                    tone = GasLockInBannerTone.ERROR
                )
            }

            // 6. Primary Launch + Save Contract Actions
            GasLockInPrimaryButton(
                text = "Start Step 9: In-App Focus Session",
                onClick = { viewModel.saveAndStartSession(onStartInAppSession) },
                enabled = !uiState.isSaving && uiState.targetSummaryDraft.isNotBlank(),
                leadingIcon = Icons.Default.Lock
            )

            GasLockInTonalButton(
                text = if (uiState.isSaving) "Saving Contract..." else "Commit & Save Contract Only",
                onClick = viewModel::saveContract,
                enabled = !uiState.isSaving && uiState.targetSummaryDraft.isNotBlank()
            )

            uiState.savedContract?.let { contract ->
                if (uiState.syncedUid != null) {
                    GasLockInStatusBanner(
                        message = "Contract #${contract.id} (${statusLabel(contract.status)}) • ${contract.durationMinutes} min saved and synced to Firebase (User ID: ${uiState.syncedUid!!.take(8)}...).",
                        tone = GasLockInBannerTone.SUCCESS
                    )
                } else if (uiState.syncError != null) {
                    GasLockInStatusBanner(
                        message = "Contract #${contract.id} saved locally, but sync failed: ${uiState.syncError}",
                        tone = GasLockInBannerTone.ERROR,
                        action = {
                            OutlinedButton(
                                onClick = viewModel::retrySyncContract,
                                enabled = !uiState.isSaving,
                                shape = CircleShape
                            ) {
                                Text("Retry Sync to Firebase")
                            }
                        }
                    )
                } else {
                    GasLockInStatusBanner(
                        message = "Contract #${contract.id} (${statusLabel(contract.status)}) • ${contract.durationMinutes} min saved locally.",
                        tone = GasLockInBannerTone.INFO
                    )
                }
            }

            // 7. Recent Session Contracts
            if (uiState.recentContracts.isNotEmpty()) {
                GasLockInCard {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Recent Session Contracts",
                            style = MaterialTheme.typography.titleLarge
                        )
                        GasLockInPillBadge(
                            text = "${uiState.recentContracts.size}",
                            containerColor = semantic.activeContainer,
                            contentColor = semantic.onActiveContainer
                        )
                    }
                    uiState.recentContracts.take(5).forEachIndexed { idx, item ->
                        if (idx > 0) {
                            HorizontalDivider(color = semantic.cardBorder)
                        }
                        RecentContractRow(item = item)
                    }
                }
            }

            OutlinedButton(
                onClick = onContinueToRetake,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                shape = CircleShape,
                enabled = !uiState.isSaving
            ) {
                Text("Skip to Step 10: Retake Result")
            }

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showUnitPicker) {
        val semantic = MaterialTheme.gasLockInColors
        AlertDialog(
            onDismissRequest = { showUnitPicker = false },
            shape = MaterialTheme.shapes.large,
            title = {
                Text(
                    text = "Choose Target Unit",
                    style = MaterialTheme.typography.titleLarge
                )
            },
            text = {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 360.dp)
                ) {
                    LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(uiState.unitOptions) { option ->
                            val isSelected = option.unit.id == uiState.selectedUnitId
                            val prefix = option.unit.code.takeIf { it.isNotBlank() }?.let { "$it: " }.orEmpty()
                            Surface(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(MaterialTheme.shapes.medium)
                                    .clickable {
                                        showUnitPicker = false
                                        viewModel.selectUnit(option.unit.id)
                                    },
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
                                            text = "$prefix${option.unit.name}",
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
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        ContractMasteryPill(status = option.masteryStatus)
                                        GasLockInPillBadge(
                                            text = "Stake: ${option.costEstimate.points} pts",
                                            containerColor = semantic.reviewContainer,
                                            contentColor = semantic.onReviewContainer
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showUnitPicker = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun ContractMasteryPill(status: String) {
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
private fun RecentContractRow(item: SessionContractEntity) {
    val semantic = MaterialTheme.gasLockInColors
    val (badgeBg, badgeFg) = when (item.status) {
        SessionStatus.ACTIVE -> semantic.activeContainer to semantic.onActiveContainer
        SessionStatus.PLANNED -> semantic.reviewContainer to semantic.onReviewContainer
        SessionStatus.COMPLETED -> semantic.masteryContainer to semantic.onMasteryContainer
        SessionStatus.EXITED_EARLY -> semantic.urgentContainer to semantic.onUrgentContainer
        else -> MaterialTheme.colorScheme.surfaceContainer to MaterialTheme.colorScheme.onSurfaceVariant
    }

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        val codePrefix = item.unitCode.takeIf { it.isNotBlank() }?.let { "$it: " }.orEmpty()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "$codePrefix${item.unitName}",
                modifier = Modifier
                    .weight(1f)
                    .padding(end = 8.dp),
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            GasLockInPillBadge(
                text = statusLabel(item.status),
                containerColor = badgeBg,
                contentColor = badgeFg
            )
        }
        val forceLabel = if (item.isForceMode) "Force Mode (${item.examPointCost} pts)" else "Standard"
        Text(
            text = "${item.durationMinutes}m • $forceLabel • ${SessionContractUtils.formatClockTime(item.createdAtMillis)}",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        if (!item.exitReason.isNullOrBlank()) {
            Text(
                text = "Exit reason: ${item.exitReason}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
    }
}

private fun statusLabel(status: String): String {
    return when (status) {
        SessionStatus.PLANNED -> "Planned"
        SessionStatus.ACTIVE -> "Active"
        SessionStatus.COMPLETED -> "Completed"
        SessionStatus.EXITED_EARLY -> "Exited Early"
        else -> status
    }
}
