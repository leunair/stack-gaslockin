package com.jpkm.gaslockin.ui.theme

import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Shapes
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp

/**
 * Rounded squircle and pebble curvature tokens matching DESIGN.md:
 * 16dp enclosed inputs, 22-24dp study cards, and 28dp hero/timer containers.
 */
val GasLockInShapes = Shapes(
    extraSmall = RoundedCornerShape(10.dp),
    small = RoundedCornerShape(16.dp),
    medium = RoundedCornerShape(22.dp),
    large = RoundedCornerShape(24.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

/**
 * App-wide semantic colors for mastery status, pending reviews,
 * urgent exam deadlines / early exits, and active focus contracts.
 */
@Immutable
data class GasLockInSemanticColors(
    val masteryContainer: Color,
    val onMasteryContainer: Color,
    val masteryAccent: Color,
    val reviewContainer: Color,
    val onReviewContainer: Color,
    val reviewAccent: Color,
    val urgentContainer: Color,
    val onUrgentContainer: Color,
    val urgentAccent: Color,
    val activeContainer: Color,
    val onActiveContainer: Color,
    val cobaltAccent: Color,
    val heroGradientStart: Color,
    val heroGradientEnd: Color,
    val onHero: Color,
    val secondaryBadgeContainer: Color,
    val onSecondaryBadgeContainer: Color,
    val cardBorder: Color
)

val LightGasLockInSemanticColors = GasLockInSemanticColors(
    masteryContainer = LightMasteryContainer,
    onMasteryContainer = LightOnMasteryContainer,
    masteryAccent = MasteryAccent,
    reviewContainer = LightReviewContainer,
    onReviewContainer = LightOnReviewContainer,
    reviewAccent = ReviewAccent,
    urgentContainer = LightUrgentContainer,
    onUrgentContainer = LightOnUrgentContainer,
    urgentAccent = UrgentAccent,
    activeContainer = LightActiveContainer,
    onActiveContainer = LightOnActiveContainer,
    cobaltAccent = CobaltAccent,
    heroGradientStart = LightHeroGradientStart,
    heroGradientEnd = LightHeroGradientEnd,
    onHero = Color.White,
    secondaryBadgeContainer = LightSecondaryBadgeContainer,
    onSecondaryBadgeContainer = LightOnSecondaryBadgeContainer,
    cardBorder = LightCardBorder
)

val DarkGasLockInSemanticColors = GasLockInSemanticColors(
    masteryContainer = DarkMasteryContainer,
    onMasteryContainer = DarkOnMasteryContainer,
    masteryAccent = MasteryAccent,
    reviewContainer = DarkReviewContainer,
    onReviewContainer = DarkOnReviewContainer,
    reviewAccent = ReviewAccent,
    urgentContainer = DarkUrgentContainer,
    onUrgentContainer = DarkOnUrgentContainer,
    urgentAccent = UrgentAccent,
    activeContainer = DarkActiveContainer,
    onActiveContainer = DarkOnActiveContainer,
    cobaltAccent = DarkPrimary,
    heroGradientStart = DarkHeroGradientStart,
    heroGradientEnd = DarkHeroGradientEnd,
    onHero = Color.White,
    secondaryBadgeContainer = DarkSecondaryBadgeContainer,
    onSecondaryBadgeContainer = DarkOnSecondaryBadgeContainer,
    cardBorder = DarkCardBorder
)

val LocalGasLockInColors = staticCompositionLocalOf { LightGasLockInSemanticColors }
