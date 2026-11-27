package com.jpkm.gaslockin.ui.units

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material.icons.filled.Refresh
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.UnitEntity
import com.jpkm.gaslockin.ui.components.GasLockInBannerTone
import com.jpkm.gaslockin.ui.components.GasLockInCard
import com.jpkm.gaslockin.ui.components.GasLockInPillBadge
import com.jpkm.gaslockin.ui.components.GasLockInPrimaryButton
import com.jpkm.gaslockin.ui.components.GasLockInStatusBanner
import com.jpkm.gaslockin.ui.components.GasLockInTintedCard
import com.jpkm.gaslockin.ui.theme.gasLockInColors

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun UnitConfirmationScreen(
    viewModel: UnitConfirmationViewModel,
    onBack: () -> Unit,
    onContinueToDiagnostic: () -> Unit,
    onOpenDrawer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var editingUnit by remember { mutableStateOf<UnitEntity?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val confirmedCount = uiState.units.count { it.isConfirmed }
    val allConfirmed = uiState.units.isNotEmpty() && confirmedCount == uiState.units.size
    val anyConfirmed = confirmedCount > 0
    val busy = uiState.isExtracting || uiState.isConfirming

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
                            text = "Step 2 • Syllabus Units",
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
                                contentDescription = "Back to Course Setup"
                            )
                        }
                    }
                }
            )
        },
        bottomBar = {
            Surface(
                color = MaterialTheme.colorScheme.surfaceContainerLowest,
                tonalElevation = 0.dp
            ) {
                Column(modifier = Modifier.navigationBarsPadding()) {
                    HorizontalDivider(color = MaterialTheme.gasLockInColors.cardBorder)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (allConfirmed) {
                            Button(
                                onClick = viewModel::confirmAndSyncUnits,
                                enabled = !busy,
                                modifier = Modifier.height(50.dp),
                                shape = CircleShape,
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = MaterialTheme.gasLockInColors.activeContainer,
                                    contentColor = MaterialTheme.gasLockInColors.onActiveContainer
                                ),
                                elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                contentPadding = PaddingValues(horizontal = 16.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Re-sync", style = MaterialTheme.typography.labelLarge)
                            }
                            GasLockInPrimaryButton(
                                text = "Continue to Step 3",
                                onClick = onContinueToDiagnostic,
                                enabled = !busy,
                                modifier = Modifier.weight(1f)
                            )
                        } else {
                            GasLockInPrimaryButton(
                                text = if (uiState.isConfirming) {
                                    "Confirming & Syncing..."
                                } else {
                                    "Confirm Units & Sync"
                                },
                                onClick = viewModel::confirmAndSyncUnits,
                                enabled = uiState.units.isNotEmpty() && !busy,
                                leadingIcon = Icons.Default.CheckCircle,
                                modifier = Modifier.weight(1f)
                            )
                            if (anyConfirmed) {
                                Button(
                                    onClick = onContinueToDiagnostic,
                                    enabled = !busy,
                                    modifier = Modifier.height(50.dp),
                                    shape = CircleShape,
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = MaterialTheme.gasLockInColors.activeContainer,
                                        contentColor = MaterialTheme.gasLockInColors.onActiveContainer
                                    ),
                                    elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                                    contentPadding = PaddingValues(horizontal = 16.dp)
                                ) {
                                    Text("Step 3", style = MaterialTheme.typography.labelLarge)
                                }
                            }
                        }
                    }
                }
            }
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item(key = "overview") {
                GasLockInCard {
                    Text(
                        text = "Review & Confirm Syllabus",
                        style = MaterialTheme.typography.titleLarge
                    )
                    Text(
                        text = "Let Gemini read your ${uiState.materialCount} uploaded file(s), then review, edit, or add units before confirming.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    FlowRow(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        GasLockInPillBadge(
                            text = "${uiState.materialCount} file(s)",
                            containerColor = MaterialTheme.colorScheme.surfaceContainer,
                            contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        if (uiState.units.isNotEmpty()) {
                            val semantic = MaterialTheme.gasLockInColors
                            GasLockInPillBadge(
                                text = "$confirmedCount / ${uiState.units.size} confirmed",
                                containerColor = if (allConfirmed) semantic.masteryContainer else semantic.reviewContainer,
                                contentColor = if (allConfirmed) semantic.onMasteryContainer else semantic.onReviewContainer,
                                leadingIcon = if (allConfirmed) Icons.Default.CheckCircle else null
                            )
                        }
                        if (uiState.hasPastPapers || uiState.units.any { it.pastPaperWeight != null }) {
                            GasLockInPillBadge(
                                text = "Past-paper weights",
                                containerColor = MaterialTheme.gasLockInColors.secondaryBadgeContainer,
                                contentColor = MaterialTheme.gasLockInColors.onSecondaryBadgeContainer
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Button(
                            onClick = viewModel::extractUnits,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp),
                            shape = CircleShape,
                            enabled = !busy && uiState.materialCount > 0,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.primaryContainer,
                                contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
                                disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
                                disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
                            )
                        ) {
                            Text(
                                text = if (uiState.units.isEmpty()) "Extract from Files" else "Re-extract",
                                style = MaterialTheme.typography.labelLarge
                            )
                        }

                        Button(
                            onClick = { showAddDialog = true },
                            modifier = Modifier.height(48.dp),
                            shape = CircleShape,
                            enabled = !busy,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.gasLockInColors.activeContainer,
                                contentColor = MaterialTheme.gasLockInColors.onActiveContainer
                            ),
                            elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Add,
                                contentDescription = null,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Add Unit", style = MaterialTheme.typography.labelLarge)
                        }
                    }
                }
            }

            if (uiState.isExtracting) {
                item(key = "extracting") {
                    GasLockInTintedCard(
                        containerColor = MaterialTheme.gasLockInColors.activeContainer,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.gasLockInColors.cobaltAccent.copy(alpha = 0.35f)
                        ),
                        contentPadding = 16.dp
                    ) {
                        GasLockInPillBadge(
                            text = "LIVE GEMINI EXTRACTION",
                            containerColor = MaterialTheme.colorScheme.primaryContainer,
                            contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                        Text(
                            text = uiState.extractionProgressText
                                ?: "Reading your files one by one with Gemini...",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.gasLockInColors.onActiveContainer
                        )
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                    }
                }
            }

            uiState.statusMessage?.let { message ->
                item(key = "status") {
                    GasLockInStatusBanner(
                        message = message,
                        tone = GasLockInBannerTone.SUCCESS
                    )
                }
            }

            uiState.errorMessage?.let { error ->
                item(key = "error") {
                    GasLockInStatusBanner(
                        message = error,
                        tone = GasLockInBannerTone.ERROR,
                        action = {
                            OutlinedButton(
                                onClick = viewModel::extractUnits,
                                shape = CircleShape
                            ) {
                                Text("Retry Extraction")
                            }
                        }
                    )
                }
            }

            if (uiState.units.isEmpty() && !uiState.isExtracting) {
                item(key = "empty") {
                    GasLockInTintedCard(contentPadding = 18.dp) {
                        Text(
                            text = "No syllabus units yet",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap 'Extract from Files' above to scan your uploaded slides and past papers, or add units manually.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                items(
                    items = uiState.units,
                    key = { unit -> unit.id.takeIf { it != 0L } ?: unit.code.hashCode().toLong() }
                ) { unit ->
                    UnitCardRow(
                        unit = unit,
                        onEdit = { editingUnit = unit },
                        onDelete = { viewModel.deleteUnit(unit) }
                    )
                }
            }

            item(key = "bottom_spacer") {
                Spacer(modifier = Modifier.height(8.dp))
            }
        }
    }

    editingUnit?.let { target ->
        UnitEditorDialog(
            title = "Edit Unit (${target.code})",
            initialName = target.name,
            initialSource = target.sourceReference,
            initialWeight = target.pastPaperWeight?.toString().orEmpty(),
            onDismiss = { editingUnit = null },
            onSave = { name, source, weight ->
                viewModel.updateUnit(target, name, source, weight)
                editingUnit = null
            }
        )
    }

    if (showAddDialog) {
        UnitEditorDialog(
            title = "Add Missing Unit",
            initialName = "",
            initialSource = "",
            initialWeight = "",
            onDismiss = { showAddDialog = false },
            onSave = { name, source, weight ->
                viewModel.addUnit(name, source, weight)
                showAddDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun UnitCardRow(
    unit: UnitEntity,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val semantic = MaterialTheme.gasLockInColors
    GasLockInCard(
        shape = MaterialTheme.shapes.medium,
        contentPadding = 14.dp
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GasLockInPillBadge(
                        text = if (unit.isConfirmed) "${unit.code} • Confirmed" else unit.code,
                        containerColor = if (unit.isConfirmed) {
                            semantic.masteryContainer
                        } else {
                            semantic.reviewContainer
                        },
                        contentColor = if (unit.isConfirmed) {
                            semantic.onMasteryContainer
                        } else {
                            semantic.onReviewContainer
                        },
                        leadingIcon = if (unit.isConfirmed) Icons.Default.CheckCircle else null
                    )

                    unit.pastPaperWeight?.let { weight ->
                        GasLockInPillBadge(
                            text = "Past paper: $weight pts",
                            containerColor = semantic.secondaryBadgeContainer,
                            contentColor = semantic.onSecondaryBadgeContainer
                        )
                    }
                }

                Text(
                    text = unit.name,
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = "Source: ${unit.sourceReference}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                unit.weightBasis?.let { basis ->
                    Text(
                        text = "Weight basis: $basis",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            Row {
                IconButton(onClick = onEdit) {
                    Icon(
                        imageVector = Icons.Default.Edit,
                        contentDescription = "Edit ${unit.name}",
                        tint = MaterialTheme.colorScheme.primary
                    )
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.Delete,
                        contentDescription = "Delete ${unit.name}",
                        tint = MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

@Composable
private fun UnitEditorDialog(
    title: String,
    initialName: String,
    initialSource: String,
    initialWeight: String,
    onDismiss: () -> Unit,
    onSave: (String, String, Int?) -> Unit
) {
    var name by remember { mutableStateOf(initialName) }
    var source by remember { mutableStateOf(initialSource) }
    var weightText by remember { mutableStateOf(initialWeight) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = MaterialTheme.shapes.large,
        title = {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    shape = MaterialTheme.shapes.small,
                    label = { Text("Unit / Topic name") },
                    singleLine = false,
                    maxLines = 3
                )
                OutlinedTextField(
                    value = source,
                    onValueChange = { source = it },
                    shape = MaterialTheme.shapes.small,
                    label = { Text("Source (file & slides)") },
                    singleLine = true
                )
                OutlinedTextField(
                    value = weightText,
                    onValueChange = { input ->
                        weightText = input.filter { it.isDigit() }
                    },
                    shape = MaterialTheme.shapes.small,
                    label = { Text("Past-paper points (optional)") },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(name, source, weightText.toIntOrNull()) },
                enabled = name.isNotBlank(),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Text("Save", fontWeight = FontWeight.SemiBold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel")
            }
        }
    )
}
