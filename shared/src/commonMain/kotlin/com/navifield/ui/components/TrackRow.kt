package com.navifield.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextOverflow
import com.navifield.domain.model.Track
import com.navifield.ui.navigation.VerificationBadgeState
import com.navifield.ui.theme.NavifieldTheme
import com.navifield.ui.theme.titleTrackMaxLines

private const val OFFLINE_UNAVAILABLE_ALPHA = 0.45f

/**
 * Reusable accessible track row supporting tabular duration, verification badge, favorite/overflow slots,
 * active accent styling, 200% font scale wrapping, and offline-unavailable visual/semantic dimming.
 */
@Composable
fun TrackRow(
    track: Track,
    trackNumberLabel: String? = null,
    isActive: Boolean = false,
    isOffline: Boolean = false,
    isLocallyAvailable: Boolean = false,
    verificationState: VerificationBadgeState = VerificationBadgeState.NONE,
    onClick: (() -> Unit)? = null,
    onToggleFavorite: (() -> Unit)? = null,
    onOverflowClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    val fontScale = LocalDensity.current.fontScale
    val unavailableOffline = isOffline && !isLocallyAvailable

    val rowSemantics =
        Modifier.semantics(mergeDescendants = onClick == null) {
            if (unavailableOffline) {
                stateDescription = "Unavailable offline"
            }
        }

    val clickableModifier =
        if (onClick != null) {
            Modifier.clickable(enabled = !unavailableOffline, onClick = onClick)
        } else {
            Modifier
        }

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .sizeIn(minHeight = spacing.minTouchTarget)
                .then(clickableModifier)
                .then(rowSemantics)
                .testTag("track_row_${track.id}")
                .padding(horizontal = spacing.spaceLG, vertical = spacing.spaceSM),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
    ) {
        if (!trackNumberLabel.isNullOrBlank()) {
            Text(
                text = trackNumberLabel,
                style = typography.labelMono,
                color = if (isActive) colors.accentPrimary else colors.textSecondary,
                modifier =
                    Modifier
                        .sizeIn(minWidth = spacing.spaceXL)
                        .alpha(if (unavailableOffline) OFFLINE_UNAVAILABLE_ALPHA else 1f),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
        ) {
            Text(
                text = track.title,
                style = typography.titleTrack,
                color = if (isActive) colors.accentPrimary else colors.textPrimary,
                maxLines = titleTrackMaxLines(fontScale),
                overflow = TextOverflow.Ellipsis,
                modifier =
                    Modifier
                        .testTag("track_title_${track.id}")
                        .alpha(if (unavailableOffline) OFFLINE_UNAVAILABLE_ALPHA else 1f),
            )
            Text(
                text = track.artistName,
                style = typography.bodySubtitle,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(if (unavailableOffline) OFFLINE_UNAVAILABLE_ALPHA else 1f),
            )
            if (unavailableOffline) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.spaceXS),
                    modifier =
                        Modifier
                            .testTag("track_offline_cue_${track.id}")
                            .clearAndSetSemantics {},
                ) {
                    Icon(
                        imageVector = Icons.Filled.CloudOff,
                        contentDescription = null,
                        tint = colors.textSecondary,
                        modifier = Modifier.size(spacing.spaceMD),
                    )
                    Text(
                        text = "Unavailable offline",
                        style = typography.labelMono,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }

        VerificationBadge(state = verificationState)

        Text(
            text = formatDurationSec(track.durationSec),
            style = typography.labelMono,
            color = colors.textSecondary,
            maxLines = 1,
            modifier = Modifier.alpha(if (unavailableOffline) OFFLINE_UNAVAILABLE_ALPHA else 1f),
        )

        IconButton(
            onClick = { onToggleFavorite?.invoke() },
            enabled = onToggleFavorite != null,
            modifier =
                Modifier.sizeIn(
                    minWidth = spacing.minTouchTarget,
                    minHeight = spacing.minTouchTarget,
                ),
        ) {
            Icon(
                imageVector = if (track.isStarred) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                contentDescription = if (track.isStarred) "Remove from favorites" else "Add to favorites",
                tint =
                    if (track.isStarred) {
                        colors.accentPrimary.copy(alpha = if (onToggleFavorite != null) 1f else OFFLINE_UNAVAILABLE_ALPHA)
                    } else {
                        colors.textSecondary.copy(alpha = if (onToggleFavorite != null) 1f else OFFLINE_UNAVAILABLE_ALPHA)
                    },
            )
        }

        IconButton(
            onClick = { onOverflowClick?.invoke() },
            enabled = onOverflowClick != null,
            modifier =
                Modifier
                    .sizeIn(
                        minWidth = spacing.minTouchTarget,
                        minHeight = spacing.minTouchTarget,
                    )
                    .testTag("track_overflow_btn_${track.id}"),
        ) {
            Icon(
                imageVector = Icons.Filled.MoreVert,
                contentDescription = "Track options",
                tint = colors.textSecondary.copy(alpha = if (onOverflowClick != null) 1f else OFFLINE_UNAVAILABLE_ALPHA),
            )
        }
    }
}
