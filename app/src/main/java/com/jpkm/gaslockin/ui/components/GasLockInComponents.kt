package com.jpkm.gaslockin.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.jpkm.gaslockin.ui.theme.gasLockInColors

enum class GasLockInBannerTone {
    INFO,
    SUCCESS,
    WARNING,
    ERROR
}

/**
 * Level-1 resting card aligned with DESIGN.md: solid lowest-elevation surface
 * separated by subtle hairline border rather than heavy drop shadows.
 */
@Composable
fun GasLockInCard(
    modifier: Modifier = Modifier,
    shape: Shape = MaterialTheme.shapes.large,
    contentPadding: Dp = 18.dp,
    border: BorderStroke = BorderStroke(1.dp, MaterialTheme.gasLockInColors.cardBorder),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = MaterialTheme.colorScheme.surfaceContainerLowest,
        border = border
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(12.dp),
            content = content
        )
    }
}

/**
 * Tonal container card for secondary notices, nested tiles, or grouped lists.
 */
@Composable
fun GasLockInTintedCard(
    modifier: Modifier = Modifier,
    containerColor: Color = MaterialTheme.colorScheme.surfaceContainerLow,
    shape: Shape = MaterialTheme.shapes.medium,
    contentPadding: Dp = 14.dp,
    border: BorderStroke? = BorderStroke(1.dp, MaterialTheme.gasLockInColors.cardBorder),
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = containerColor,
        border = border
    ) {
        Column(
            modifier = Modifier.padding(contentPadding),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content
        )
    }
}

/**
 * Cobalt-to-indigo gradient hero container (28dp corner radius) for key step headers.
 */
@Composable
fun GasLockInHeroCard(
    modifier: Modifier = Modifier,
    contentPadding: Dp = 20.dp,
    content: @Composable ColumnScope.() -> Unit
) {
    val semantic = MaterialTheme.gasLockInColors
    val brush = Brush.linearGradient(
        colors = listOf(
            semantic.heroGradientStart,
            semantic.heroGradientEnd
        )
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.extraLarge)
            .background(brush)
            .padding(contentPadding)
    ) {
        Column(
            verticalArrangement = Arrangement.spacedBy(10.dp),
            content = content
        )
    }
}

/**
 * Translucent pill badge for inside [GasLockInHeroCard].
 */
@Composable
fun GasLockInHeroPill(
    text: String,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    val onHero = MaterialTheme.gasLockInColors.onHero
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = onHero.copy(alpha = 0.18f)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = onHero,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                color = onHero
            )
        }
    }
}

/**
 * Full-pill semantic status badge.
 */
@Composable
fun GasLockInPillBadge(
    text: String,
    containerColor: Color,
    contentColor: Color,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null
) {
    Surface(
        modifier = modifier,
        shape = CircleShape,
        color = containerColor
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = contentColor,
                    modifier = Modifier.size(14.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelSmall,
                color = contentColor
            )
        }
    }
}

/**
 * Semantic feedback banner for live status, sync confirmation, warnings, and errors.
 */
@Composable
fun GasLockInStatusBanner(
    message: String,
    tone: GasLockInBannerTone,
    modifier: Modifier = Modifier,
    action: (@Composable () -> Unit)? = null
) {
    val semantic = MaterialTheme.gasLockInColors
    val (bg, fg, borderColor, icon) = when (tone) {
        GasLockInBannerTone.INFO -> BannerStyle(
            bg = semantic.activeContainer,
            fg = semantic.onActiveContainer,
            border = semantic.cobaltAccent.copy(alpha = 0.35f),
            icon = Icons.Default.Info
        )
        GasLockInBannerTone.SUCCESS -> BannerStyle(
            bg = semantic.masteryContainer,
            fg = semantic.onMasteryContainer,
            border = semantic.masteryAccent.copy(alpha = 0.4f),
            icon = Icons.Default.CheckCircle
        )
        GasLockInBannerTone.WARNING -> BannerStyle(
            bg = semantic.reviewContainer,
            fg = semantic.onReviewContainer,
            border = semantic.reviewAccent.copy(alpha = 0.4f),
            icon = Icons.Default.Warning
        )
        GasLockInBannerTone.ERROR -> BannerStyle(
            bg = semantic.urgentContainer,
            fg = semantic.onUrgentContainer,
            border = semantic.urgentAccent.copy(alpha = 0.45f),
            icon = Icons.Default.Warning
        )
    }

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = MaterialTheme.shapes.medium,
        color = bg,
        border = BorderStroke(1.dp, borderColor)
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                verticalAlignment = Alignment.Top,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = fg,
                    modifier = Modifier
                        .padding(top = 2.dp)
                        .size(18.dp)
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodyMedium,
                    color = fg,
                    modifier = Modifier.weight(1f)
                )
            }
            if (action != null) {
                action()
            }
        }
    }
}

private data class BannerStyle(
    val bg: Color,
    val fg: Color,
    val border: Color,
    val icon: ImageVector
)

/**
 * Full-pill 52dp primary CTA in Cobalt Blue matching DESIGN.md.
 */
@Composable
fun GasLockInPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.colorScheme.primaryContainer,
            contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}

/**
 * Full-pill 52dp secondary tonal CTA without harsh outer borders.
 */
@Composable
fun GasLockInTonalButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    leadingIcon: ImageVector? = null
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp),
        shape = CircleShape,
        colors = ButtonDefaults.buttonColors(
            containerColor = MaterialTheme.gasLockInColors.activeContainer,
            contentColor = MaterialTheme.gasLockInColors.onActiveContainer,
            disabledContainerColor = MaterialTheme.colorScheme.surfaceContainer,
            disabledContentColor = MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
        ),
        elevation = ButtonDefaults.buttonElevation(
            defaultElevation = 0.dp,
            pressedElevation = 0.dp,
            disabledElevation = 0.dp
        ),
        contentPadding = PaddingValues(horizontal = 20.dp)
    ) {
        if (leadingIcon != null) {
            Icon(
                imageVector = leadingIcon,
                contentDescription = null,
                modifier = Modifier.size(18.dp)
            )
            Spacer(modifier = Modifier.width(8.dp))
        }
        Text(
            text = text,
            style = MaterialTheme.typography.labelLarge
        )
    }
}
