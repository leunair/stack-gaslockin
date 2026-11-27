package com.jpkm.gaslockin.ui.session

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.ScorecardUtils
import com.jpkm.gaslockin.data.SessionContractEntity
import com.jpkm.gaslockin.data.SessionContractUtils
import com.jpkm.gaslockin.data.SessionStatus

@OptIn(ExperimentalMaterial3Api::class)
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
        topBar = {
            TopAppBar(
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                ),
                title = {
                    Column {
                        Text("Step 8: Force Mode Contract")
                        Text(
                            text = uiState.courseTitle.ifBlank { "Course" },
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (!uiState.isLoaded) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                return@Column
            }

            if (!uiState.hasConfirmedUnits || uiState.selectedOption == null) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Confirm syllabus units first",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            text = "Please confirm at least one syllabus unit in Step 2 before setting a study session contract.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Button(onClick = onBack) {
                            Text("Back to Step 7")
                        }
                    }
                }
                return@Column
            }

            val selected = uiState.selectedOption!!
            val endPreviewMillis = SessionContractUtils.computePlannedEndMillis(
                startMillis = uiState.previewStartMillis,
                durationMinutes = uiState.durationMinutes
            )

            // 1. Opt-in Force Mode Card (with honest in-app D7 disclosure)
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
                        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                            Text(
                                text = "Force Mode (Opt-In)",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.SemiBold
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
                    Surface(
                        color = MaterialTheme.colorScheme.secondaryContainer,
                        shape = MaterialTheme.shapes.small
                    ) {
                        Text(
                            text = "In-app lock only: Keeps your study screen full-screen with Back disabled until you finish your target or confirm Exit. Home, Recents, and other apps remain available.",
                            modifier = Modifier.padding(10.dp),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }

            // 2. Target Unit & Task Card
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
                            text = "Target Unit & Completion Goal",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        OutlinedButton(
                            onClick = { showUnitPicker = true },
                            enabled = !uiState.isSaving
                        ) {
                            Text("Switch Unit")
                        }
                    }

                    val titleText = listOf(selected.unit.code, selected.unit.name)
                        .filter { it.isNotBlank() }
                        .joinToString(": ")
                    Text(
                        text = titleText,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium
                    )
                    Text(
                        text = "Current mastery: ${ScorecardUtils.masteryLabel(selected.masteryStatus)}" +
                            if (selected.isCompleted) " • Plan task done" else "",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    OutlinedTextField(
                        value = uiState.targetSummaryDraft,
                        onValueChange = viewModel::onTargetSummaryChange,
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("What counts as finishing this session") },
                        minLines = 2,
                        maxLines = 4,
                        enabled = !uiState.isSaving
                    )
                }
            }

            // 3. Session Length & Schedule Card
            OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = "Session Length",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        SessionContractUtils.DURATION_PRESETS.forEach { mins ->
                            val chosen = uiState.durationMinutes == mins
                            if (chosen) {
                                Button(
                                    onClick = { viewModel.onDurationSelected(mins) },
                                    modifier = Modifier.weight(1f),
                                    enabled = !uiState.isSaving
                                ) {
                                    Text("${mins}m")
                                }
                            } else {
                                OutlinedButton(
                                    onClick = { viewModel.onDurationSelected(mins) },
                                    modifier = Modifier.weight(1f),
                                    enabled = !uiState.isSaving
                                ) {
                                    Text("${mins}m")
                                }
                            }
                        }
                    }
                    Text(
                        text = "Planned window: ${SessionContractUtils.formatClockTime(uiState.previewStartMillis)} -> " +
                            "${SessionContractUtils.formatClockTime(endPreviewMillis)} (${uiState.durationMinutes} min)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            // 4. Early-Exit Price Card
            val cost = selected.costEstimate
            Card(
                modifier = Modifier.fillMaxWidth(),
                colors = CardDefaults.cardColors(
                    containerColor = if (uiState.isForceMode) {
                        MaterialTheme.colorScheme.tertiaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceVariant
                    }
                )
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Text(
                        text = if (uiState.isForceMode) {
                            "Early-Exit Stake: ${cost.points} exam points"
                        } else {
                            "Early-Exit Stake: 0 points (Force Mode off)"
                        },
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = if (uiState.isForceMode) {
                            "${cost.basis}. Completing your target protects these points; exiting early logs your exit reason."
                        } else {
                            "Turn Force Mode on if you want an exam-point commitment attached to leaving early."
                        },
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            }

            if (uiState.isSaving) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
            }

            uiState.errorMessage?.let { err ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)
                ) {
                    Text(
                        text = err,
                        modifier = Modifier.padding(14.dp),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onErrorContainer
                    )
                }
            }

            // 5. Commit & Save Contract Button
            Button(
                onClick = viewModel::saveContract,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                enabled = !uiState.isSaving && uiState.targetSummaryDraft.isNotBlank()
            ) {
                Text(if (uiState.isSaving) "Saving Contract..." else "Commit & Save Contract")
            }

            uiState.savedContract?.let { contract ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Contract #${contract.id} saved (${statusLabel(contract.status)}) • ${contract.durationMinutes} min",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                        if (uiState.syncedUid != null) {
                            Text(
                                text = "Synced to Firebase! (User ID: ${uiState.syncedUid!!.take(8)}...)",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSecondaryContainer
                            )
                        } else if (uiState.syncError != null) {
                            Text(
                                text = uiState.syncError!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.error
                            )
                            OutlinedButton(
                                onClick = viewModel::retrySyncContract,
                                enabled = !uiState.isSaving
                            ) {
                                Text("Retry Sync to Firebase")
                            }
                        }
                    }
                }
            }

            // 6. Recent Session Contracts
            if (uiState.recentContracts.isNotEmpty()) {
                OutlinedCard(modifier = Modifier.fillMaxWidth()) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = "Recent Session Contracts (${uiState.recentContracts.size})",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        uiState.recentContracts.take(5).forEachIndexed { idx, item ->
                            if (idx > 0) HorizontalDivider()
                            RecentContractRow(item = item)
                        }
                    }
                }
            }

            // Step 9: Launch In-App Focus Session
            Button(
                onClick = { viewModel.saveAndStartSession(onStartInAppSession) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp),
                enabled = !uiState.isSaving && uiState.targetSummaryDraft.isNotBlank()
            ) {
                Text("Start Step 9: In-App Focus Session")
            }

            OutlinedButton(
                onClick = onContinueToRetake,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(50.dp),
                enabled = !uiState.isSaving
            ) {
                Text("Skip to Step 10: Retake Result")
            }
        }
    }

    if (showUnitPicker) {
        AlertDialog(
            onDismissRequest = { showUnitPicker = false },
            title = { Text("Choose Target Unit") },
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
                            OutlinedCard(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        showUnitPicker = false
                                        viewModel.selectUnit(option.unit.id)
                                    },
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
                                            text = "$prefix${option.unit.name}",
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
                                    Text(
                                        text = "${ScorecardUtils.masteryLabel(option.masteryStatus)} • Stake: ${option.costEstimate.points} pts",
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
                TextButton(onClick = { showUnitPicker = false }) {
                    Text("Close")
                }
            }
        )
    }
}

@Composable
private fun RecentContractRow(item: SessionContractEntity) {
    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
        val codePrefix = item.unitCode.takeIf { it.isNotBlank() }?.let { "$it: " }.orEmpty()
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "$codePrefix${item.unitName}",
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = statusLabel(item.status),
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary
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
