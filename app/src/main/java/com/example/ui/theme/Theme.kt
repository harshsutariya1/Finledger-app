package com.example.ui.theme

import android.app.Activity
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Shapes
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat

private val FinLedgerDarkColorScheme = darkColorScheme(
    primary = FinWhite,
    onPrimary = FinOnWhite,
    primaryContainer = FinSkyBlueDim,
    onPrimaryContainer = FinSkyBlue,
    secondary = FinSkyBlue,
    onSecondary = FinOnWhite,
    secondaryContainer = FinSurfaceMuted,
    onSecondaryContainer = FinTextPrimary,
    tertiary = FinViolet,
    onTertiary = FinOnWhite,
    tertiaryContainer = FinVioletBg,
    onTertiaryContainer = FinViolet,
    background = FinBg,
    onBackground = FinTextPrimary,
    surface = FinSurface,
    onSurface = FinTextPrimary,
    surfaceVariant = FinSurfaceElevated,
    onSurfaceVariant = FinTextSecondary,
    surfaceContainerLowest = FinBg,
    surfaceContainerLow = FinSurface,
    surfaceContainer = FinSurfaceElevated,
    surfaceContainerHigh = FinSurfaceMuted,
    surfaceContainerHighest = FinBorder,
    outline = FinBorder,
    outlineVariant = FinBorderSubtle,
    error = FinCoralRed,
    onError = FinOnWhite,
    errorContainer = FinCoralRedDim,
    onErrorContainer = FinCoralRed
)

val FinShapes = Shapes(
    small = RoundedCornerShape(10.dp),
    medium = RoundedCornerShape(16.dp),
    large = RoundedCornerShape(22.dp),
    extraLarge = RoundedCornerShape(28.dp)
)

@Composable
fun FinLedgerTheme(content: @Composable () -> Unit) {
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = (view.context as? Activity)?.window
            if (window != null) {
                WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = false
                WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = false
            }
        }
    }

    MaterialTheme(
        colorScheme = FinLedgerDarkColorScheme,
        typography = FinTypography,
        shapes = FinShapes,
        content = content
    )
}
