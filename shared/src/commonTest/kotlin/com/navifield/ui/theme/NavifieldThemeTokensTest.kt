package com.navifield.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals

class NavifieldThemeTokensTest {
    @Test
    fun darkColorSchemeMatchesDesignSystemHexValues() {
        assertEquals(Color(0xFF121212), DarkNavifieldColors.surfacePrimary)
        assertEquals(Color(0xFF1E1E1E), DarkNavifieldColors.surfaceElevated)
        assertEquals(Color(0xFF282828), DarkNavifieldColors.surfaceInteractive)
        assertEquals(Color(0xFFFFFFFF), DarkNavifieldColors.textPrimary)
        assertEquals(Color(0xFFB3B3B3), DarkNavifieldColors.textSecondary)
        assertEquals(Color(0xFF1DB954), DarkNavifieldColors.accentPrimary)
        assertEquals(Color(0xFF38BDF8), DarkNavifieldColors.accentSecondary)
        assertEquals(Color(0xFFF87171), DarkNavifieldColors.statusError)

        assertEquals(
            VerificationColorPair(fill = Color(0xFF1DB954), foreground = Color(0xFF121212)),
            DarkNavifieldColors.statusOfflineVerified,
        )
        assertEquals(
            VerificationColorPair(fill = Color(0xFF38BDF8), foreground = Color(0xFF121212)),
            DarkNavifieldColors.statusLookaheadCached,
        )
        assertEquals(
            VerificationColorPair(fill = Color(0xFFFBBF24), foreground = Color(0xFF121212)),
            DarkNavifieldColors.statusDownloading,
        )
        assertEquals(
            VerificationColorPair(fill = Color(0xFFF87171), foreground = Color(0xFF121212)),
            DarkNavifieldColors.statusVerificationFailed,
        )
    }

    @Test
    fun lightColorSchemeMatchesDesignSystemHexValues() {
        assertEquals(Color(0xFFFFFFFF), LightNavifieldColors.surfacePrimary)
        assertEquals(Color(0xFFF4F4F5), LightNavifieldColors.surfaceElevated)
        assertEquals(Color(0xFFE4E4E7), LightNavifieldColors.surfaceInteractive)
        assertEquals(Color(0xFF111827), LightNavifieldColors.textPrimary)
        assertEquals(Color(0xFF4B5563), LightNavifieldColors.textSecondary)
        assertEquals(Color(0xFF15803D), LightNavifieldColors.accentPrimary)
        assertEquals(Color(0xFF0284C7), LightNavifieldColors.accentSecondary)
        assertEquals(Color(0xFFDC2626), LightNavifieldColors.statusError)

        assertEquals(
            VerificationColorPair(fill = Color(0xFF15803D), foreground = Color(0xFFFFFFFF)),
            LightNavifieldColors.statusOfflineVerified,
        )
        assertEquals(
            VerificationColorPair(fill = Color(0xFF0284C7), foreground = Color(0xFFFFFFFF)),
            LightNavifieldColors.statusLookaheadCached,
        )
        assertEquals(
            VerificationColorPair(fill = Color(0xFFB45309), foreground = Color(0xFFFFFFFF)),
            LightNavifieldColors.statusDownloading,
        )
        assertEquals(
            VerificationColorPair(fill = Color(0xFFDC2626), foreground = Color(0xFFFFFFFF)),
            LightNavifieldColors.statusVerificationFailed,
        )
    }

    @Test
    fun spacingAndShapesMatchDesignSystemScale() {
        val spacing = NavifieldSpacingTokens
        assertEquals(4.dp, spacing.spaceXS)
        assertEquals(8.dp, spacing.spaceSM)
        assertEquals(12.dp, spacing.spaceMD)
        assertEquals(16.dp, spacing.spaceLG)
        assertEquals(24.dp, spacing.spaceXL)

        val shapes = NavifieldShapeTokens
        assertEquals(RoundedCornerShape(8.dp), shapes.coverArt)
        assertEquals(RoundedCornerShape(12.dp), shapes.heroCoverArt)
        assertEquals(RoundedCornerShape(8.dp), shapes.miniPlayer)
        assertEquals(CircleShape, shapes.pill)
    }

    @Test
    fun typographyEnforcesTabularNumeralsAndAdaptiveTrackClamping() {
        val typography = DefaultNavifieldTypography

        assertEquals(FontFamily.SansSerif, typography.displayHeader.fontFamily)
        assertEquals(FontWeight.Bold, typography.displayHeader.fontWeight)
        assertEquals(26.sp, typography.displayHeader.fontSize)

        assertEquals(FontFamily.SansSerif, typography.titleSection.fontFamily)
        assertEquals(FontWeight.Bold, typography.titleSection.fontWeight)
        assertEquals(18.sp, typography.titleSection.fontSize)

        assertEquals(FontFamily.SansSerif, typography.titleTrack.fontFamily)
        assertEquals(FontWeight.Medium, typography.titleTrack.fontWeight)
        assertEquals(15.sp, typography.titleTrack.fontSize)

        assertEquals(FontFamily.SansSerif, typography.bodySubtitle.fontFamily)
        assertEquals(FontWeight.Normal, typography.bodySubtitle.fontWeight)
        assertEquals(13.sp, typography.bodySubtitle.fontSize)

        assertEquals(FontFamily.SansSerif, typography.labelMono.fontFamily)
        assertEquals(FontWeight.Medium, typography.labelMono.fontWeight)
        assertEquals(12.sp, typography.labelMono.fontSize)
        assertEquals("tnum", typography.labelMono.fontFeatureSettings)

        assertEquals(1, titleTrackMaxLines(1.0f))
        assertEquals(1, titleTrackMaxLines(1.3f))
        assertEquals(2, titleTrackMaxLines(1.31f))
        assertEquals(2, titleTrackMaxLines(2.0f))
    }

    @Test
    fun materialTypographyPreservesLocalContentColorAndUsesSansSerifAcrossAllSlots() {
        val m3 = DefaultNavifieldTypography.toMaterialTypography()
        val allStyles =
            listOf(
                m3.displayLarge,
                m3.displayMedium,
                m3.displaySmall,
                m3.headlineLarge,
                m3.headlineMedium,
                m3.headlineSmall,
                m3.titleLarge,
                m3.titleMedium,
                m3.titleSmall,
                m3.bodyLarge,
                m3.bodyMedium,
                m3.bodySmall,
                m3.labelLarge,
                m3.labelMedium,
                m3.labelSmall,
            )

        allStyles.forEach { style ->
            assertEquals(Color.Unspecified, style.color)
            assertEquals(FontFamily.SansSerif, style.fontFamily)
        }
        assertNotEquals("tnum", m3.labelMedium.fontFeatureSettings)

        val darkM3 = DarkNavifieldColors.toMaterialColorScheme()
        assertEquals(DarkNavifieldColors.surfacePrimary, darkM3.surfaceContainerLowest)
        assertEquals(DarkNavifieldColors.surfaceElevated, darkM3.surfaceContainer)
        assertEquals(DarkNavifieldColors.surfaceInteractive, darkM3.surfaceContainerHighest)
        assertEquals(DarkNavifieldColors.textSecondary, darkM3.outline)
    }
}
