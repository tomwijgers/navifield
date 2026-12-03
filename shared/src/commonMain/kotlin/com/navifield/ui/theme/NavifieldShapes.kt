package com.navifield.ui.theme

import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CornerBasedShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.runtime.Immutable
import androidx.compose.ui.unit.dp

/**
 * Corner radius and container shape tokens for Navifield media surfaces and controls.
 */
@Immutable
data class NavifieldShapes(
    val coverArt: CornerBasedShape,
    val heroCoverArt: CornerBasedShape,
    val miniPlayer: CornerBasedShape,
    val pill: CornerBasedShape,
)

val NavifieldShapeTokens =
    NavifieldShapes(
        coverArt = RoundedCornerShape(8.dp),
        heroCoverArt = RoundedCornerShape(12.dp),
        miniPlayer = RoundedCornerShape(8.dp),
        pill = CircleShape,
    )
