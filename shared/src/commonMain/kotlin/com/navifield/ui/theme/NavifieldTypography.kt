package com.navifield.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp

private const val TRACK_FONT_SCALE_THRESHOLD = 1.3f

/**
 * Typography tokens using [FontFamily.SansSerif] with tabular figures enforced on [labelMono].
 */
@Immutable
data class NavifieldTypography(
    val displayHeader: TextStyle,
    val titleSection: TextStyle,
    val titleTrack: TextStyle,
    val bodySubtitle: TextStyle,
    val labelMono: TextStyle,
)

val DefaultNavifieldTypography =
    NavifieldTypography(
        displayHeader =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 26.sp,
                lineHeight = 32.sp,
            ),
        titleSection =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Bold,
                fontSize = 18.sp,
                lineHeight = 24.sp,
            ),
        titleTrack =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 15.sp,
                lineHeight = 20.sp,
            ),
        bodySubtitle =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Normal,
                fontSize = 13.sp,
                lineHeight = 18.sp,
            ),
        labelMono =
            TextStyle(
                fontFamily = FontFamily.SansSerif,
                fontWeight = FontWeight.Medium,
                fontSize = 12.sp,
                lineHeight = 16.sp,
                fontFeatureSettings = "tnum",
            ),
    )

/**
 * Returns max line clamp for [NavifieldTypography.titleTrack] to support up to 200% font scaling.
 */
fun titleTrackMaxLines(fontScale: Float): Int =
    if (fontScale <= TRACK_FONT_SCALE_THRESHOLD) 1 else 2
