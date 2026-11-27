package com.jpkm.gaslockin.ui.setup

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.jpkm.gaslockin.data.ExtractionStatus
import com.jpkm.gaslockin.data.MaterialEntity
import com.jpkm.gaslockin.data.MaterialKind
import com.jpkm.gaslockin.data.daysUntilExam
import com.jpkm.gaslockin.data.formatExamDate
import com.jpkm.gaslockin.data.formatFileSize
import com.jpkm.gaslockin.data.todayUtcMidnightMillis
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
fun CourseSetupScreen(
    viewModel: CourseSetupViewModel,
    onContinueToUnits: () -> Unit = {},
    onOpenDrawer: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showDatePicker by remember { mutableStateOf(false) }

    val slidePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.onFilesPicked(uris, MaterialKind.SLIDE)
    }

    val pastPaperPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        viewModel.onFilesPicked(uris, MaterialKind.PAST_PAPER)
    }

    val examDays = uiState.examDateUtcMillis?.let { daysUntilExam(it) }
    val slides = uiState.materials.filter { it.kind == MaterialKind.SLIDE }
    val pastPapers = uiState.materials.filter { it.kind != MaterialKind.SLIDE }
    val canSave = uiState.courseTitle.isNotBlank() &&
        examDays != null &&
        examDays >= 0 &&
        !uiState.isSaving &&
        !uiState.isImportingFiles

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
                            text = "Gas LockIn!",
                            style = MaterialTheme.typography.titleLarge
                        )
                        Text(
                            text = "Step 1 • Course Setup",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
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
            // Single-course hero card
            GasLockInHeroCard {
                Text(
                    text = "SINGLE COURSE • STEP 1",
                    style = MaterialTheme.typography.labelSmall,
                    color = Color.White.copy(alpha = 0.85f)
                )
                Text(
                    text = uiState.courseTitle.ifBlank { "Set up your course" },
                    style = MaterialTheme.typography.headlineMedium,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "Name your one exam course, set your target exam date, and add real slides and past papers.",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color.White.copy(alpha = 0.88f)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    val countdownBadge = when {
                        examDays == null -> "Pick exam date"
                        examDays > 0 -> "D-$examDays"
                        examDays == 0 -> "Exam Day"
                        else -> "Past Date"
                    }
                    GasLockInHeroPill(text = countdownBadge, leadingIcon = Icons.Default.DateRange)
                    GasLockInHeroPill(
                        text = "${slides.size} slides • ${pastPapers.size} past papers"
                    )
                    if (uiState.hasSavedCourse) {
                        GasLockInHeroPill(text = "Saved", leadingIcon = Icons.Default.CheckCircle)
                    }
                }
            }

            // 1. Course Details Card
            GasLockInCard {
                Text(
                    text = "Course Details",
                    style = MaterialTheme.typography.titleLarge
                )

                OutlinedTextField(
                    value = uiState.courseTitle,
                    onValueChange = viewModel::onTitleChange,
                    modifier = Modifier.fillMaxWidth(),
                    shape = MaterialTheme.shapes.small,
                    label = { Text("Course name (1 course only)") },
                    placeholder = { Text("e.g., Kimia Dasar or Statistika Dasar") },
                    singleLine = true
                )

                Surface(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(MaterialTheme.shapes.small)
                        .clickable { showDatePicker = true },
                    shape = MaterialTheme.shapes.small,
                    color = MaterialTheme.colorScheme.surfaceContainerLow,
                    border = BorderStroke(1.dp, MaterialTheme.gasLockInColors.cardBorder)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            modifier = Modifier.weight(1f),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Surface(
                                shape = CircleShape,
                                color = MaterialTheme.gasLockInColors.activeContainer,
                                modifier = Modifier.size(40.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.DateRange,
                                        contentDescription = "Exam date",
                                        tint = MaterialTheme.gasLockInColors.onActiveContainer,
                                        modifier = Modifier.size(20.dp)
                                    )
                                }
                            }
                            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(
                                    text = "Exam date",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Text(
                                    text = uiState.examDateUtcMillis?.let { formatExamDate(it) }
                                        ?: "Not selected yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }

                        Surface(
                            shape = CircleShape,
                            color = MaterialTheme.colorScheme.surfaceContainerLowest,
                            border = BorderStroke(1.dp, MaterialTheme.gasLockInColors.cardBorder)
                        ) {
                            Text(
                                text = if (uiState.examDateUtcMillis == null) "Pick Date" else "Change",
                                style = MaterialTheme.typography.labelMedium,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }

                if (examDays != null) {
                    val bannerTone = if (examDays < 0) {
                        GasLockInBannerTone.ERROR
                    } else {
                        GasLockInBannerTone.INFO
                    }
                    val countdownText = when {
                        examDays > 0 -> "$examDays study day(s) until exam — your study plan will count backward from this date."
                        examDays == 0 -> "Exam is today. Pick a future date if you are planning ahead."
                        else -> "This date is in the past. Pick today or a future exam date."
                    }
                    GasLockInStatusBanner(
                        message = countdownText,
                        tone = bannerTone
                    )
                }
            }

            // 2. Slides & Past Papers Card
            GasLockInCard {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Course Materials",
                        style = MaterialTheme.typography.titleLarge
                    )
                    if (uiState.materials.isNotEmpty()) {
                        GasLockInPillBadge(
                            text = "${uiState.materials.size} file(s)",
                            containerColor = MaterialTheme.gasLockInColors.activeContainer,
                            contentColor = MaterialTheme.gasLockInColors.onActiveContainer
                        )
                    }
                }

                Text(
                    text = "Synthetic or authorized files are copied locally on your phone so they stay available offline and across sessions.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = {
                            slidePickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "application/vnd.openxmlformats-officedocument.presentationml.presentation",
                                    "application/vnd.ms-powerpoint",
                                    "text/plain"
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = CircleShape,
                        enabled = !uiState.isImportingFiles,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.gasLockInColors.activeContainer,
                            contentColor = MaterialTheme.gasLockInColors.onActiveContainer
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Add Slides",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Button(
                        onClick = {
                            pastPaperPickerLauncher.launch(
                                arrayOf(
                                    "application/pdf",
                                    "image/*"
                                )
                            )
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp),
                        shape = CircleShape,
                        enabled = !uiState.isImportingFiles,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.16f),
                            contentColor = MaterialTheme.colorScheme.secondary
                        ),
                        elevation = ButtonDefaults.buttonElevation(defaultElevation = 0.dp),
                        contentPadding = PaddingValues(horizontal = 12.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Add,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Past Papers",
                            style = MaterialTheme.typography.labelLarge,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                if (uiState.isImportingFiles) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        LinearProgressIndicator(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape)
                        )
                        Text(
                            text = "Copying file(s) safely onto your phone...",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (uiState.materials.isEmpty()) {
                    GasLockInTintedCard(contentPadding = 16.dp) {
                        Text(
                            text = "No files added yet",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap Add Slides or Past Papers above to select real PDFs, PPTX decks, or exam paper scans from your phone.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    if (slides.isNotEmpty()) {
                        MaterialGroupSection(
                            sectionTitle = "LECTURE SLIDES (${slides.size})",
                            materials = slides,
                            onRemove = viewModel::onRemoveMaterial
                        )
                    }
                    if (pastPapers.isNotEmpty()) {
                        MaterialGroupSection(
                            sectionTitle = "PAST PAPERS (${pastPapers.size})",
                            materials = pastPapers,
                            onRemove = viewModel::onRemoveMaterial
                        )
                    }
                }
            }

            // 3. Feedback banners
            uiState.statusMessage?.let { message ->
                GasLockInStatusBanner(
                    message = message,
                    tone = GasLockInBannerTone.SUCCESS
                )
            }

            uiState.errorMessage?.let { error ->
                GasLockInStatusBanner(
                    message = error,
                    tone = GasLockInBannerTone.ERROR
                )
            }

            // 4. Primary Actions
            GasLockInPrimaryButton(
                text = if (uiState.isSaving) "Saving Course..." else "Save Course",
                onClick = viewModel::onSaveCourse,
                enabled = canSave
            )

            GasLockInTonalButton(
                text = "Continue to Step 2: Syllabus Units",
                onClick = onContinueToUnits,
                enabled = uiState.hasSavedCourse && uiState.materials.isNotEmpty()
            )

            Spacer(modifier = Modifier.height(12.dp))
        }
    }

    if (showDatePicker) {
        val datePickerState = rememberDatePickerState(
            initialSelectedDateMillis = uiState.examDateUtcMillis ?: todayUtcMidnightMillis()
        )
        DatePickerDialog(
            onDismissRequest = { showDatePicker = false },
            confirmButton = {
                TextButton(
                    onClick = {
                        datePickerState.selectedDateMillis?.let { selectedMillis ->
                            viewModel.onExamDateSelected(selectedMillis)
                        }
                        showDatePicker = false
                    }
                ) {
                    Text("OK")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDatePicker = false }) {
                    Text("Cancel")
                }
            }
        ) {
            DatePicker(state = datePickerState)
        }
    }
}

@Composable
private fun MaterialGroupSection(
    sectionTitle: String,
    materials: List<MaterialEntity>,
    onRemove: (MaterialEntity) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = sectionTitle,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(top = 4.dp)
        )
        materials.forEach { material ->
            MaterialItemRow(
                material = material,
                onRemove = { onRemove(material) }
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MaterialItemRow(
    material: MaterialEntity,
    onRemove: () -> Unit
) {
    val semantic = MaterialTheme.gasLockInColors
    val isSlide = material.kind == MaterialKind.SLIDE
    val kindLabel = if (isSlide) "Slide" else "Past paper"
    val kindBg = if (isSlide) semantic.activeContainer else MaterialTheme.colorScheme.secondaryContainer.copy(alpha = 0.2f)
    val kindFg = if (isSlide) semantic.onActiveContainer else MaterialTheme.colorScheme.secondary

    val (statusLabel, statusBg, statusFg) = when (material.extractionStatus) {
        ExtractionStatus.EXTRACTED -> Triple(
            "Extracted",
            semantic.masteryContainer,
            semantic.onMasteryContainer
        )
        ExtractionStatus.FAILED -> Triple(
            "Extraction failed",
            semantic.urgentContainer,
            semantic.onUrgentContainer
        )
        else -> Triple(
            "Saved on phone",
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.onSurfaceVariant
        )
    }

    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surfaceContainerLow,
        border = BorderStroke(1.dp, semantic.cardBorder)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 14.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = material.displayName,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    GasLockInPillBadge(
                        text = kindLabel,
                        containerColor = kindBg,
                        contentColor = kindFg
                    )
                    GasLockInPillBadge(
                        text = statusLabel,
                        containerColor = statusBg,
                        contentColor = statusFg
                    )
                    GasLockInPillBadge(
                        text = formatFileSize(material.sizeBytes),
                        containerColor = MaterialTheme.colorScheme.surfaceContainerLowest,
                        contentColor = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            IconButton(onClick = onRemove) {
                Icon(
                    imageVector = Icons.Default.Delete,
                    contentDescription = "Remove ${material.displayName}",
                    tint = MaterialTheme.colorScheme.error
                )
            }
        }
    }
}
