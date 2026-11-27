package com.jpkm.gaslockin.ui.theme

import android.app.Activity
import android.os.Build
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightColorScheme = lightColorScheme(
    primary = CobaltPrimary,
    onPrimary = OnCobaltPrimary,
    primaryContainer = CobaltPrimaryContainer,
    onPrimaryContainer = OnCobaltPrimaryContainer,
    inversePrimary = CobaltInversePrimary,
    secondary = IndigoSecondary,
    onSecondary = OnIndigoSecondary,
    secondaryContainer = IndigoSecondaryContainer,
    onSecondaryContainer = OnIndigoSecondaryContainer,
    tertiary = EmeraldTertiary,
    onTertiary = OnEmeraldTertiary,
    tertiaryContainer = EmeraldTertiaryContainer,
    onTertiaryContainer = OnEmeraldTertiaryContainer,
    background = IceSurface,
    onBackground = InkOnSurface,
    surface = IceSurface,
    onSurface = InkOnSurface,
    surfaceVariant = IceSurfaceVariant,
    onSurfaceVariant = InkOnSurfaceVariant,
    surfaceTint = CobaltSurfaceTint,
    inverseSurface = InkInverseSurface,
    inverseOnSurface = InkInverseOnSurface,
    error = CrimsonError,
    onError = OnCrimsonError,
    errorContainer = CrimsonErrorContainer,
    onErrorContainer = OnCrimsonErrorContainer,
    outline = InkOutline,
    outlineVariant = InkOutlineVariant,
    surfaceBright = IceSurfaceBright,
    surfaceDim = IceSurfaceDim,
    surfaceContainerLowest = IceSurfaceContainerLowest,
    surfaceContainerLow = IceSurfaceContainerLow,
    surfaceContainer = IceSurfaceContainer,
    surfaceContainerHigh = IceSurfaceContainerHigh,
    surfaceContainerHighest = IceSurfaceContainerHighest
)

private val DarkColorScheme = darkColorScheme(
    primary = DarkPrimary,
    onPrimary = DarkOnPrimary,
    primaryContainer = DarkPrimaryContainer,
    onPrimaryContainer = DarkOnPrimaryContainer,
    inversePrimary = DarkInversePrimary,
    secondary = DarkSecondary,
    onSecondary = DarkOnSecondary,
    secondaryContainer = DarkSecondaryContainer,
    onSecondaryContainer = DarkOnSecondaryContainer,
    tertiary = DarkTertiary,
    onTertiary = DarkOnTertiary,
    tertiaryContainer = DarkTertiaryContainer,
    onTertiaryContainer = DarkOnTertiaryContainer,
    background = NavySurface,
    onBackground = DarkOnSurface,
    surface = NavySurface,
    onSurface = DarkOnSurface,
    surfaceVariant = NavySurfaceVariant,
    onSurfaceVariant = DarkOnSurfaceVariant,
    surfaceTint = DarkPrimary,
    inverseSurface = DarkInverseSurface,
    inverseOnSurface = DarkInverseOnSurface,
    error = DarkError,
    onError = DarkOnError,
    errorContainer = DarkErrorContainer,
    onErrorContainer = DarkOnErrorContainer,
    outline = DarkOutline,
    outlineVariant = DarkOutlineVariant,
    surfaceBright = NavySurfaceBright,
    surfaceDim = NavySurfaceDim,
    surfaceContainerLowest = NavySurfaceContainerLowest,
    surfaceContainerLow = NavySurfaceContainerLow,
    surfaceContainer = NavySurfaceContainer,
    surfaceContainerHigh = NavySurfaceContainerHigh,
    surfaceContainerHighest = NavySurfaceContainerHighest
)

/**
 * Convenience accessor for Gas LockIn! semantic status and border tokens.
 */
val MaterialTheme.gasLockInColors: GasLockInSemanticColors
    @Composable
    @ReadOnlyComposable
    get() = LocalGasLockInColors.current

@Composable
fun GasLockInTheme(
    darkTheme: Boolean = isSystemInDarkTheme(),
    // Keep dynamicColor false by default so phone wallpaper never overrides brand tokens.
    dynamicColor: Boolean = false,
    content: @Composable () -> Unit
) {
    val colorScheme = when {
        dynamicColor && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            val context = LocalContext.current
            if (darkTheme) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context)
        }

        darkTheme -> DarkColorScheme
        else -> LightColorScheme
    }

    val semanticColors = if (darkTheme) {
        DarkGasLockInSemanticColors
    } else {
        LightGasLockInSemanticColors
    }

    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window ?: return@SideEffect
            val insetsController = WindowCompat.getInsetsController(window, view)
            insetsController.isAppearanceLightStatusBars = !darkTheme
            insetsController.isAppearanceLightNavigationBars = !darkTheme
        }
    }

    CompositionLocalProvider(LocalGasLockInColors provides semanticColors) {
        MaterialTheme(
            colorScheme = colorScheme,
            shapes = GasLockInShapes,
            typography = Typography,
            content = content
        )
    }
}
