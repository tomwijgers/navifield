package com.navifield.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.Color

/**
 * Paired fill and foreground color tokens for domain verification status indicators.
 */
@Immutable
data class VerificationColorPair(
    val fill: Color,
    val foreground: Color,
)

/**
 * Semantic color palette for Navifield across Dark (default) and Light modes.
 */
@Immutable
data class NavifieldColors(
    val isDark: Boolean,
    val surfacePrimary: Color,
    val surfaceElevated: Color,
    val surfaceInteractive: Color,
    val textPrimary: Color,
    val textSecondary: Color,
    val accentPrimary: Color,
    val accentSecondary: Color,
    val statusError: Color,
    val statusOfflineVerified: VerificationColorPair,
    val statusLookaheadCached: VerificationColorPair,
    val statusDownloading: VerificationColorPair,
    val statusVerificationFailed: VerificationColorPair,
)

val DarkNavifieldColors =
    NavifieldColors(
        isDark = true,
        surfacePrimary = Color(0xFF121212),
        surfaceElevated = Color(0xFF1E1E1E),
        surfaceInteractive = Color(0xFF282828),
        textPrimary = Color(0xFFFFFFFF),
        textSecondary = Color(0xFFB3B3B3),
        accentPrimary = Color(0xFF1DB954),
        accentSecondary = Color(0xFF38BDF8),
        statusError = Color(0xFFF87171),
        statusOfflineVerified = VerificationColorPair(fill = Color(0xFF1DB954), foreground = Color(0xFF121212)),
        statusLookaheadCached = VerificationColorPair(fill = Color(0xFF38BDF8), foreground = Color(0xFF121212)),
        statusDownloading = VerificationColorPair(fill = Color(0xFFFBBF24), foreground = Color(0xFF121212)),
        statusVerificationFailed = VerificationColorPair(fill = Color(0xFFF87171), foreground = Color(0xFF121212)),
    )

val LightNavifieldColors =
    NavifieldColors(
        isDark = false,
        surfacePrimary = Color(0xFFFFFFFF),
        surfaceElevated = Color(0xFFF4F4F5),
        surfaceInteractive = Color(0xFFE4E4E7),
        textPrimary = Color(0xFF111827),
        textSecondary = Color(0xFF4B5563),
        accentPrimary = Color(0xFF15803D),
        accentSecondary = Color(0xFF0284C7),
        statusError = Color(0xFFDC2626),
        statusOfflineVerified = VerificationColorPair(fill = Color(0xFF15803D), foreground = Color(0xFFFFFFFF)),
        statusLookaheadCached = VerificationColorPair(fill = Color(0xFF0284C7), foreground = Color(0xFFFFFFFF)),
        statusDownloading = VerificationColorPair(fill = Color(0xFFB45309), foreground = Color(0xFFFFFFFF)),
        statusVerificationFailed = VerificationColorPair(fill = Color(0xFFDC2626), foreground = Color(0xFFFFFFFF)),
    )
