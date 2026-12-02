package com.navifield.ui.theme

import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/**
 * 4.dp-grid spacing tokens defined by the Navifield Design System.
 */
@Immutable
data class NavifieldSpacing(
    val spaceXS: Dp,
    val spaceSM: Dp,
    val spaceMD: Dp,
    val spaceLG: Dp,
    val spaceXL: Dp,
    val minTouchTarget: Dp,
)

val NavifieldSpacingTokens =
    NavifieldSpacing(
        spaceXS = 4.dp,
        spaceSM = 8.dp,
        spaceMD = 12.dp,
        spaceLG = 16.dp,
        spaceXL = 24.dp,
        minTouchTarget = 48.dp,
    )
