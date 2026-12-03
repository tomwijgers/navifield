package com.navifield.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Typography
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.ReadOnlyComposable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import com.navifield.domain.model.ThemeMode

private val LocalNavifieldColors = staticCompositionLocalOf { DarkNavifieldColors }
private val LocalNavifieldSpacing = staticCompositionLocalOf { NavifieldSpacingTokens }
private val LocalNavifieldShapes = staticCompositionLocalOf { NavifieldShapeTokens }
private val LocalNavifieldTypography = staticCompositionLocalOf { DefaultNavifieldTypography }

/**
 * Accessor for Navifield design tokens inside Compose UI trees.
 */
object NavifieldTheme {
    val colors: NavifieldColors
        @Composable
        @ReadOnlyComposable
        get() = LocalNavifieldColors.current

    val spacing: NavifieldSpacing
        @Composable
        @ReadOnlyComposable
        get() = LocalNavifieldSpacing.current

    val shapes: NavifieldShapes
        @Composable
        @ReadOnlyComposable
        get() = LocalNavifieldShapes.current

    val typography: NavifieldTypography
        @Composable
        @ReadOnlyComposable
        get() = LocalNavifieldTypography.current
}

/**
 * Applies [NavifieldTheme] tokens and bridges them to Material 3 defaults.
 */
@Composable
fun NavifieldTheme(
    themeMode: ThemeMode = ThemeMode.DARK,
    content: @Composable () -> Unit,
) {
    val useDarkTheme =
        when (themeMode) {
            ThemeMode.DARK -> true
            ThemeMode.LIGHT -> false
            ThemeMode.SYSTEM -> isSystemInDarkTheme()
        }
    val colors = if (useDarkTheme) DarkNavifieldColors else LightNavifieldColors
    val spacing = NavifieldSpacingTokens
    val shapes = NavifieldShapeTokens
    val typography = DefaultNavifieldTypography

    CompositionLocalProvider(
        LocalNavifieldColors provides colors,
        LocalNavifieldSpacing provides spacing,
        LocalNavifieldShapes provides shapes,
        LocalNavifieldTypography provides typography,
    ) {
        MaterialTheme(
            colorScheme = colors.toMaterialColorScheme(),
            typography = typography.toMaterialTypography(),
            shapes =
                MaterialTheme.shapes.copy(
                    small = shapes.coverArt,
                    medium = shapes.miniPlayer,
                    large = shapes.heroCoverArt,
                ),
            content = content,
        )
    }
}

internal fun NavifieldColors.toMaterialColorScheme(): ColorScheme =
    if (isDark) {
        darkColorScheme(
            primary = accentPrimary,
            onPrimary = surfacePrimary,
            secondary = accentSecondary,
            onSecondary = surfacePrimary,
            background = surfacePrimary,
            onBackground = textPrimary,
            surface = surfacePrimary,
            onSurface = textPrimary,
            surfaceVariant = surfaceElevated,
            onSurfaceVariant = textSecondary,
            surfaceContainerLowest = surfacePrimary,
            surfaceContainerLow = surfaceElevated,
            surfaceContainer = surfaceElevated,
            surfaceContainerHigh = surfaceInteractive,
            surfaceContainerHighest = surfaceInteractive,
            outline = textSecondary,
            outlineVariant = surfaceInteractive,
            error = statusError,
            onError = surfacePrimary,
        )
    } else {
        lightColorScheme(
            primary = accentPrimary,
            onPrimary = surfacePrimary,
            secondary = accentSecondary,
            onSecondary = surfacePrimary,
            background = surfacePrimary,
            onBackground = textPrimary,
            surface = surfacePrimary,
            onSurface = textPrimary,
            surfaceVariant = surfaceElevated,
            onSurfaceVariant = textSecondary,
            surfaceContainerLowest = surfacePrimary,
            surfaceContainerLow = surfaceElevated,
            surfaceContainer = surfaceElevated,
            surfaceContainerHigh = surfaceInteractive,
            surfaceContainerHighest = surfaceInteractive,
            outline = textSecondary,
            outlineVariant = surfaceInteractive,
            error = statusError,
            onError = surfacePrimary,
        )
    }

internal fun NavifieldTypography.toMaterialTypography(): Typography {
    val defaults = Typography()
    return Typography(
        displayLarge = defaults.displayLarge.copy(fontFamily = FontFamily.SansSerif, color = Color.Unspecified),
        displayMedium = defaults.displayMedium.copy(fontFamily = FontFamily.SansSerif, color = Color.Unspecified),
        displaySmall = defaults.displaySmall.copy(fontFamily = FontFamily.SansSerif, color = Color.Unspecified),
        headlineLarge = defaults.headlineLarge.copy(fontFamily = FontFamily.SansSerif, color = Color.Unspecified),
        headlineMedium = displayHeader.copy(color = Color.Unspecified),
        headlineSmall = defaults.headlineSmall.copy(fontFamily = FontFamily.SansSerif, color = Color.Unspecified),
        titleLarge = titleSection.copy(color = Color.Unspecified),
        titleMedium = titleTrack.copy(color = Color.Unspecified),
        titleSmall = defaults.titleSmall.copy(fontFamily = FontFamily.SansSerif, color = Color.Unspecified),
        bodyLarge = defaults.bodyLarge.copy(fontFamily = FontFamily.SansSerif, color = Color.Unspecified),
        bodyMedium = bodySubtitle.copy(color = Color.Unspecified),
        bodySmall = defaults.bodySmall.copy(fontFamily = FontFamily.SansSerif, color = Color.Unspecified),
        labelLarge = defaults.labelLarge.copy(fontFamily = FontFamily.SansSerif, color = Color.Unspecified),
        labelMedium = labelMono.copy(color = Color.Unspecified, fontFeatureSettings = null),
        labelSmall = defaults.labelSmall.copy(fontFamily = FontFamily.SansSerif, color = Color.Unspecified),
    )
}
