package com.navifield.ui.player

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Favorite
import androidx.compose.material.icons.filled.FavoriteBorder
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.domain.model.PlaybackStatus
import com.navifield.ui.components.CoverArtImage
import com.navifield.ui.components.VerificationBadge
import com.navifield.ui.theme.NavifieldTheme
import com.navifield.ui.theme.titleTrackMaxLines

private val MiniPlayerArtSize = 40.dp
private val MiniPlayerProgressHeight = 2.dp
private const val DISABLED_SLOT_ALPHA = 0.45f

/**
 * Floating Spotify-inspired mini-player anchored above the bottom navigation bar.
 */
@Composable
fun MiniPlayerBar(
    state: PlayerUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onToggleFavorite: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val track = state.currentTrack ?: return
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    val fontScale = LocalDensity.current.fontScale
    val isPlaying = state.status is PlaybackStatus.Playing || state.status is PlaybackStatus.Buffering
    val progress =
        if (state.durationMs > 0L) {
            (state.positionMs.toFloat() / state.durationMs.toFloat()).coerceIn(0f, 1f)
        } else {
            0f
        }

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .testTag("mini_player_bar")
                .clickable(role = Role.Button, onClick = onExpand),
        shape = NavifieldTheme.shapes.miniPlayer,
        color = colors.surfaceInteractive,
        contentColor = colors.textPrimary,
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            LinearProgressIndicator(
                progress = { progress },
                color = colors.accentPrimary,
                trackColor = colors.surfaceElevated,
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .height(MiniPlayerProgressHeight)
                        .testTag("mini_player_progress"),
            )
            Row(
                modifier =
                    Modifier
                        .fillMaxWidth()
                        .padding(horizontal = spacing.spaceSM, vertical = spacing.spaceXS),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
            ) {
                CoverArtImage(
                    coverArtId = track.coverArtId,
                    sizeBucket = CoverArtSizeBucket.THUMB,
                    contentDescription = "${track.albumTitle} cover art",
                    modifier =
                        Modifier
                            .size(MiniPlayerArtSize)
                            .testTag("mini_player_art"),
                )
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
                ) {
                    Text(
                        text = track.title,
                        style = typography.titleTrack,
                        color = colors.textPrimary,
                        maxLines = titleTrackMaxLines(fontScale),
                        overflow = TextOverflow.Ellipsis,
                    )
                    Text(
                        text = track.artistName,
                        style = typography.bodySubtitle,
                        color = colors.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }

                VerificationBadge(state = state.verificationBadgeState)

                IconButton(
                    onClick = { onToggleFavorite?.invoke() },
                    enabled = onToggleFavorite != null,
                    modifier =
                        Modifier.sizeIn(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget,
                        ),
                ) {
                    val alpha = if (onToggleFavorite != null) 1f else DISABLED_SLOT_ALPHA
                    Icon(
                        imageVector = if (state.isFavorite) Icons.Filled.Favorite else Icons.Filled.FavoriteBorder,
                        contentDescription = if (state.isFavorite) "Remove from favorites" else "Add to favorites",
                        tint =
                            if (state.isFavorite) {
                                colors.accentPrimary.copy(alpha = alpha)
                            } else {
                                colors.textSecondary.copy(alpha = alpha)
                            },
                    )
                }

                IconButton(
                    onClick = onTogglePlayPause,
                    modifier =
                        Modifier.sizeIn(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget,
                        ),
                ) {
                    Icon(
                        imageVector = if (isPlaying) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                        contentDescription = if (isPlaying) "Pause" else "Play",
                        tint = colors.textPrimary,
                    )
                }
            }
        }
    }
}
