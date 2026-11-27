package com.jpkm.gaslockin.ui.navigation

import androidx.compose.animation.AnimatedVisibility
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
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Create
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.jpkm.gaslockin.data.SessionContractEntity
import com.jpkm.gaslockin.data.SessionContractUtils
import com.jpkm.gaslockin.data.SessionStatus
import com.jpkm.gaslockin.ui.theme.ThemeMode
import com.jpkm.gaslockin.ui.theme.gasLockInColors

private data class DrawerRouteItem(
    val step: AppStep,
    val stepTag: String,
    val label: String,
    val icon: ImageVector
)

private val CoreDrawerRoutes = listOf(
    DrawerRouteItem(AppStep.COURSE_SETUP, "1", "Course Setup & Files", Icons.Default.Home),
    DrawerRouteItem(AppStep.UNIT_CONFIRMATION, "2", "Syllabus Units", Icons.AutoMirrored.Filled.List),
    DrawerRouteItem(AppStep.DIAGNOSTIC_TEST, "3", "Timed Diagnostic", Icons.Default.Create),
    DrawerRouteItem(AppStep.SCORE_PREDICTION, "4", "Score Prediction", Icons.Default.Build),
    DrawerRouteItem(AppStep.SCORECARD, "5", "Scorecard & Map", Icons.Default.Star),
    DrawerRouteItem(AppStep.STUDY_PLAN, "6", "Backward Study Plan", Icons.Default.DateRange),
    DrawerRouteItem(AppStep.TEACHING_SESSION, "7", "Teaching Session", Icons.Default.PlayArrow),
    DrawerRouteItem(AppStep.FORCE_MODE_CONTRACT, "8", "Force Mode Contract", Icons.Default.Lock),
    DrawerRouteItem(AppStep.RETAKE_RESULT, "10", "New-Seed Retake", Icons.Default.Refresh)
)

/**
 * Single-course Session Picker Drawer (aligned with D3 & D7).
 * Allows quick hub jumping across Steps 1-10 and saved Force Mode session contracts.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SessionPickerDrawerContent(
    uiState: SessionPickerUiState,
    currentStep: AppStep,
    activeSessionId: Long?,
    onSelectStep: (AppStep) -> Unit,
    onOpenSession: (Long) -> Unit,
    onRefresh: () -> Unit,
    modifier: Modifier = Modifier,
    themeMode: ThemeMode = ThemeMode.SYSTEM,
    onThemeModeChange: (ThemeMode) -> Unit = {}
) {
    var showNewSessionTray by rememberSaveable { mutableStateOf(false) }
    var blockedPlannedNotice by rememberSaveable { mutableStateOf<String?>(null) }

    ModalDrawerSheet(
        modifier = modifier.widthIn(max = 332.dp),
        drawerContainerColor = MaterialTheme.colorScheme.surface,
        drawerContentColor = MaterialTheme.colorScheme.onSurface,
        drawerTonalElevation = 0.dp
    ) {
        Column(
            modifier = Modifier
                .fillMaxHeight()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            CourseHeaderCard(uiState = uiState)

            // At most one ACTIVE Force Mode focus lock may run at a time.
            val activeSession = uiState.activeSession
            if (activeSession != null) {
                ActiveFocusLockBanner(
                    session = activeSession,
                    onResume = {
                        blockedPlannedNotice = null
                        onOpenSession(activeSession.id)
                    }
                )
            }

            // Primary "+ New Study Session" CTA with 2-option launch tray.
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = { showNewSessionTray = !showNewSessionTray },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp),
                    shape = CircleShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primaryContainer,
                        contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                    ),
                    contentPadding = PaddingValues(horizontal = 18.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "New Study Session",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                AnimatedVisibility(visible = showNewSessionTray) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(MaterialTheme.shapes.medium)
                            .background(MaterialTheme.colorScheme.surfaceContainerLow)
                            .padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        QuickLaunchChoiceCard(
                            title = "Guided Teaching Session",
                            subtitle = "Step 7 • Worked example + adaptive task",
                            icon = Icons.Default.PlayArrow,
                            onClick = {
                                showNewSessionTray = false
                                onSelectStep(AppStep.TEACHING_SESSION)
                            }
                        )
                        QuickLaunchChoiceCard(
                            title = "Force Mode Focus Contract",
                            subtitle = if (activeSession != null) {
                                "Finish or exit your active lock before starting another"
                            } else {
                                "Step 8 • Timed lock with exam-point stake"
                            },
                            icon = Icons.Default.Lock,
                            onClick = {
                                showNewSessionTray = false
                                onSelectStep(AppStep.FORCE_MODE_CONTRACT)
                            }
                        )
                    }
                }
            }

            // Core Course Views
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "CORE COURSE VIEWS",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                )
                CoreDrawerRoutes.forEach { item ->
                    val selected = currentStep == item.step
                    NavigationDrawerItem(
                        label = {
                            Text(
                                text = item.label,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        selected = selected,
                        onClick = {
                            blockedPlannedNotice = null
                            onSelectStep(item.step)
                        },
                        icon = {
                            Icon(
                                imageVector = item.icon,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        badge = {
                            Surface(
                                shape = CircleShape,
                                color = if (selected) {
                                    MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.16f)
                                } else {
                                    MaterialTheme.colorScheme.surfaceContainer
                                }
                            ) {
                                Text(
                                    text = item.stepTag,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (selected) {
                                        MaterialTheme.gasLockInColors.onActiveContainer
                                    } else {
                                        MaterialTheme.colorScheme.onSurfaceVariant
                                    },
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                                )
                            }
                        },
                        shape = CircleShape,
                        colors = NavigationDrawerItemDefaults.colors(
                            selectedContainerColor = MaterialTheme.gasLockInColors.activeContainer,
                            selectedIconColor = MaterialTheme.gasLockInColors.onActiveContainer,
                            selectedTextColor = MaterialTheme.gasLockInColors.onActiveContainer,
                            unselectedContainerColor = Color.Transparent,
                            unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                            unselectedTextColor = MaterialTheme.colorScheme.onSurface
                        ),
                        modifier = Modifier.height(48.dp)
                    )
                }
            }

            HorizontalDivider(color = MaterialTheme.gasLockInColors.cardBorder)

            // Saved Sessions & Focus Contracts
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "SAVED SESSIONS",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    IconButton(
                        onClick = onRefresh,
                        modifier = Modifier.size(32.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Refresh saved sessions",
                            modifier = Modifier.size(16.dp),
                            tint = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                if (blockedPlannedNotice != null) {
                    Surface(
                        shape = MaterialTheme.shapes.small,
                        color = MaterialTheme.gasLockInColors.reviewContainer,
                        border = BorderStroke(
                            1.dp,
                            MaterialTheme.gasLockInColors.reviewAccent.copy(alpha = 0.4f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = MaterialTheme.gasLockInColors.onReviewContainer,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = blockedPlannedNotice.orEmpty(),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.gasLockInColors.onReviewContainer
                            )
                        }
                    }
                }

                val recentSessions = uiState.recentSessions.take(10)
                if (recentSessions.isEmpty()) {
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = MaterialTheme.shapes.medium,
                        color = MaterialTheme.colorScheme.surfaceContainerLow,
                        border = BorderStroke(1.dp, MaterialTheme.gasLockInColors.cardBorder)
                    ) {
                        Text(
                            text = "No focus contracts yet. Create one in Force Mode Contract (Step 8).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                } else {
                    recentSessions.forEach { session ->
                        val isCurrentlySelected =
                            currentStep == AppStep.IN_APP_SESSION && activeSessionId == session.id
                        SavedSessionCard(
                            session = session,
                            isSelected = isCurrentlySelected,
                            onClick = {
                                if (
                                    session.status == SessionStatus.PLANNED &&
                                    activeSession != null &&
                                    activeSession.id != session.id
                                ) {
                                    blockedPlannedNotice =
                                        "Resume or exit your active session before starting a planned contract."
                                } else {
                                    blockedPlannedNotice = null
                                    onOpenSession(session.id)
                                }
                            }
                        )
                    }
                }
            }

            HorizontalDivider(color = MaterialTheme.gasLockInColors.cardBorder)

            // In-app Light / Dark / System switcher
            ThemeModeSelector(
                selectedMode = themeMode,
                onSelectMode = onThemeModeChange
            )

            HorizontalDivider(color = MaterialTheme.gasLockInColors.cardBorder)

            // Mandatory honesty disclosure footer
            Text(
                text = "In-app session lock only — Back is disabled while active; Home & other apps stay available. AI assisted by Gemini via Firebase.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 6.dp, vertical = 4.dp)
            )
        }
    }
}

@Composable
private fun ThemeModeSelector(
    selectedMode: ThemeMode,
    onSelectMode: (ThemeMode) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = "APPEARANCE",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 6.dp)
        )
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CircleShape,
            color = MaterialTheme.colorScheme.surfaceContainerLow,
            border = BorderStroke(1.dp, MaterialTheme.gasLockInColors.cardBorder)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(4.dp),
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                ThemeMode.entries.forEach { mode ->
                    val isSelected = mode == selectedMode
                    Surface(
                        modifier = Modifier
                            .weight(1f)
                            .height(40.dp)
                            .clip(CircleShape)
                            .clickable { onSelectMode(mode) },
                        shape = CircleShape,
                        color = if (isSelected) {
                            MaterialTheme.colorScheme.primaryContainer
                        } else {
                            Color.Transparent
                        }
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Text(
                                text = mode.label,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                                color = if (isSelected) {
                                    MaterialTheme.colorScheme.onPrimaryContainer
                                } else {
                                    MaterialTheme.colorScheme.onSurfaceVariant
                                }
                            )
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun CourseHeaderCard(uiState: SessionPickerUiState) {
    val semantic = MaterialTheme.gasLockInColors
    val headerBrush = Brush.linearGradient(
        colors = listOf(
            semantic.heroGradientStart,
            semantic.heroGradientEnd
        )
    )
    val countdownLabel = when (val days = uiState.daysUntilExam) {
        null -> "No exam date"
        0 -> "Exam Day"
        in 1..Int.MAX_VALUE -> "D-$days"
        else -> "Exam Passed"
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(headerBrush)
            .padding(18.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "GAS LOCKIN! • SINGLE COURSE",
                style = MaterialTheme.typography.labelSmall,
                color = Color.White.copy(alpha = 0.84f)
            )
            Text(
                text = uiState.courseTitle.ifBlank { "Set up your course" },
                style = MaterialTheme.typography.headlineSmall,
                color = Color.White,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeaderBadgePill(text = countdownLabel)
                if (uiState.confirmedUnitsCount > 0) {
                    HeaderBadgePill(text = "${uiState.confirmedUnitsCount} units")
                }
                if (uiState.totalScheduledPlanDays > 0) {
                    HeaderBadgePill(
                        text = "${uiState.completedPlanDays}/${uiState.totalScheduledPlanDays} plan done"
                    )
                }
            }
        }
    }
}

@Composable
private fun HeaderBadgePill(text: String) {
    Surface(
        shape = CircleShape,
        color = Color.White.copy(alpha = 0.18f)
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = Color.White,
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun ActiveFocusLockBanner(
    session: SessionContractEntity,
    onResume: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.gasLockInColors.activeContainer,
        border = BorderStroke(1.5.dp, MaterialTheme.gasLockInColors.cobaltAccent)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Surface(
                    shape = CircleShape,
                    color = MaterialTheme.colorScheme.primaryContainer
                ) {
                    Text(
                        text = "ACTIVE LOCK",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
                Text(
                    text = "${session.durationMinutes} min",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.gasLockInColors.onActiveContainer
                )
            }
            Text(
                text = "${session.unitCode.ifBlank { "Unit" }} • ${session.unitName}",
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.gasLockInColors.onActiveContainer,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Button(
                onClick = onResume,
                modifier = Modifier
                    .fillMaxWidth()
                    .height(42.dp),
                shape = CircleShape,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primaryContainer,
                    contentColor = MaterialTheme.colorScheme.onPrimaryContainer
                )
            ) {
                Icon(
                    imageVector = Icons.Default.Lock,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = "Resume Focus Lock",
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun QuickLaunchChoiceCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.small)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.small,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = BorderStroke(1.dp, MaterialTheme.gasLockInColors.cardBorder)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Surface(
                shape = CircleShape,
                color = MaterialTheme.gasLockInColors.activeContainer,
                modifier = Modifier.size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = MaterialTheme.gasLockInColors.onActiveContainer,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun SavedSessionCard(
    session: SessionContractEntity,
    isSelected: Boolean,
    onClick: () -> Unit
) {
    val semantic = MaterialTheme.gasLockInColors
    val (statusLabel, badgeBg, badgeFg, statusIcon) = when (session.status) {
        SessionStatus.ACTIVE -> Quadruple(
            "Active",
            semantic.activeContainer,
            semantic.onActiveContainer,
            Icons.Default.Lock
        )
        SessionStatus.PLANNED -> Quadruple(
            "Planned",
            semantic.reviewContainer,
            semantic.onReviewContainer,
            Icons.Default.PlayArrow
        )
        SessionStatus.COMPLETED -> Quadruple(
            "Done",
            semantic.masteryContainer,
            semantic.onMasteryContainer,
            Icons.Default.CheckCircle
        )
        SessionStatus.EXITED_EARLY -> Quadruple(
            "Exited Early",
            semantic.urgentContainer,
            semantic.onUrgentContainer,
            Icons.Default.Warning
        )
        else -> Quadruple(
            session.status,
            MaterialTheme.colorScheme.surfaceContainer,
            MaterialTheme.colorScheme.onSurfaceVariant,
            Icons.Default.PlayArrow
        )
    }

    val borderStroke = if (isSelected) {
        BorderStroke(1.5.dp, semantic.cobaltAccent)
    } else {
        BorderStroke(1.dp, semantic.cardBorder)
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = if (isSelected) {
            MaterialTheme.colorScheme.surfaceContainerLow
        } else {
            MaterialTheme.colorScheme.surfaceContainerLowest
        },
        border = borderStroke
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
                    text = session.unitCode.ifBlank { "UNIT" },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Bold
                )
                Surface(
                    shape = CircleShape,
                    color = badgeBg
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = statusIcon,
                            contentDescription = null,
                            tint = badgeFg,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = statusLabel,
                            style = MaterialTheme.typography.labelSmall,
                            color = badgeFg
                        )
                    }
                }
            }
            Text(
                text = session.unitName,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val metaParts = buildList {
                add("${session.durationMinutes} min")
                if (session.isForceMode) {
                    add("${session.examPointCost} pts stake")
                }
                add(SessionContractUtils.formatClockTime(session.createdAtMillis))
            }
            Text(
                text = metaParts.joinToString(" • "),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

private data class Quadruple<A, B, C, D>(
    val first: A,
    val second: B,
    val third: C,
    val fourth: D
)
