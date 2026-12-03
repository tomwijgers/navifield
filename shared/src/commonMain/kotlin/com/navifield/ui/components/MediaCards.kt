package com.navifield.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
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
import com.navifield.domain.model.Album
import com.navifield.domain.model.Artist
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.domain.model.QuickResumeItem
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.Track
import com.navifield.ui.theme.NavifieldTheme
import com.navifield.ui.theme.titleTrackMaxLines

@Composable
fun AlbumCard(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    val cardWidth = spacing.spaceXL * 6

    Column(
        modifier =
            modifier
                .width(cardWidth)
                .sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                .clickable(onClick = onClick)
                .padding(spacing.spaceXS),
        verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
    ) {
        CoverArtImage(
            coverArtId = album.coverArtId,
            sizeBucket = CoverArtSizeBucket.CARD,
            contentDescription = "${album.title} cover art",
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
        )
        Text(
            text = album.title,
            style = typography.titleTrack,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            text = album.artistName,
            style = typography.bodySubtitle,
            color = colors.textSecondary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
fun PlaylistCard(
    playlist: ServerPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    val cardWidth = spacing.spaceXL * 6

    Column(
        modifier =
            modifier
                .width(cardWidth)
                .sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                .clickable(onClick = onClick)
                .padding(spacing.spaceXS),
        verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
    ) {
        CoverArtImage(
            coverArtId = playlist.coverArtId,
            sizeBucket = CoverArtSizeBucket.CARD,
            contentDescription = "${playlist.name} playlist cover art",
            modifier =
                Modifier
                    .fillMaxWidth()
                    .aspectRatio(1f),
        )
        Text(
            text = playlist.name,
            style = typography.titleTrack,
            color = colors.textPrimary,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Row(
            horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            OriginPill(origin = playlist.origin)
            Text(
                text = "${playlist.songCount} tracks",
                style = typography.labelMono,
                color = colors.textSecondary,
                maxLines = 1,
            )
        }
    }
}

@Composable
fun AlbumListRow(
    album: Album,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .sizeIn(minHeight = spacing.minTouchTarget)
                .clickable(onClick = onClick)
                .padding(vertical = spacing.spaceSM),
        horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArtImage(
            coverArtId = album.coverArtId,
            sizeBucket = CoverArtSizeBucket.THUMB,
            contentDescription = "${album.title} cover art",
            modifier = Modifier.size(spacing.minTouchTarget),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = album.title,
                style = typography.titleTrack,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = album.artistName,
                style = typography.bodySubtitle,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        album.year?.let { year ->
            Text(
                text = year.toString(),
                style = typography.labelMono,
                color = colors.textSecondary,
            )
        }
    }
}

@Composable
fun PlaylistListRow(
    playlist: ServerPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .sizeIn(minHeight = spacing.minTouchTarget)
                .clickable(onClick = onClick)
                .padding(vertical = spacing.spaceSM),
        horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArtImage(
            coverArtId = playlist.coverArtId,
            sizeBucket = CoverArtSizeBucket.THUMB,
            contentDescription = "${playlist.name} playlist cover art",
            modifier = Modifier.size(spacing.minTouchTarget),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = playlist.name,
                style = typography.titleTrack,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${playlist.songCount} tracks",
                style = typography.labelMono,
                color = colors.textSecondary,
            )
        }
        OriginPill(origin = playlist.origin)
    }
}

@Composable
fun ArtistRow(
    artist: Artist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    Row(
        modifier =
            modifier
                .fillMaxWidth()
                .sizeIn(minHeight = spacing.minTouchTarget)
                .clickable(onClick = onClick)
                .padding(vertical = spacing.spaceSM),
        horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArtImage(
            coverArtId = artist.coverArtId,
            sizeBucket = CoverArtSizeBucket.THUMB,
            contentDescription = "${artist.name} artwork",
            shape = NavifieldTheme.shapes.pill,
            modifier = Modifier.size(spacing.minTouchTarget),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = artist.name,
                style = typography.titleTrack,
                color = colors.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = "${artist.albumCount} albums",
                style = typography.labelMono,
                color = colors.textSecondary,
            )
        }
    }
}

private const val SEARCH_ROW_OFFLINE_ALPHA = 0.45f

@Composable
fun TrackSearchRow(
    track: Track,
    onClick: (() -> Unit)? = null,
    isActive: Boolean = false,
    isOffline: Boolean = false,
    isLocallyAvailable: Boolean = false,
    onOverflowClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    val unavailableOffline = isOffline && !isLocallyAvailable
    val contentAlpha = if (unavailableOffline) SEARCH_ROW_OFFLINE_ALPHA else 1f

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
                .semantics(mergeDescendants = onClick == null) {
                    if (unavailableOffline) {
                        stateDescription = "Unavailable offline"
                    }
                }
                .testTag("track_search_row_${track.id}")
                .padding(vertical = spacing.spaceSM),
        horizontalArrangement = Arrangement.spacedBy(spacing.spaceMD),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CoverArtImage(
            coverArtId = track.coverArtId,
            sizeBucket = CoverArtSizeBucket.THUMB,
            contentDescription = "${track.albumTitle} cover art",
            modifier = Modifier.size(spacing.minTouchTarget).alpha(contentAlpha),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title,
                style = typography.titleTrack,
                color = if (isActive) colors.accentPrimary else colors.textPrimary,
                maxLines = titleTrackMaxLines(LocalDensity.current.fontScale),
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.testTag("track_search_title_${track.id}").alpha(contentAlpha),
            )
            Text(
                text = "${track.artistName} • ${track.albumTitle}",
                style = typography.bodySubtitle,
                color = colors.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.alpha(contentAlpha),
            )
            if (unavailableOffline) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(spacing.spaceXS),
                    modifier = Modifier.clearAndSetSemantics {},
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
        if (onOverflowClick != null) {
            IconButton(
                onClick = onOverflowClick,
                modifier =
                    Modifier
                        .sizeIn(
                            minWidth = spacing.minTouchTarget,
                            minHeight = spacing.minTouchTarget,
                        )
                        .testTag("track_search_overflow_${track.id}"),
            ) {
                Icon(
                    imageVector = Icons.Filled.MoreVert,
                    contentDescription = "Track options",
                    tint = colors.textSecondary,
                )
            }
        }
    }
}

@Composable
fun QuickResumeTile(
    item: QuickResumeItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography

    Surface(
        modifier =
            modifier
                .fillMaxWidth()
                .sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                .clickable(onClick = onClick)
                .testTag("quick_resume_tile_${item.id}"),
        shape = NavifieldTheme.shapes.coverArt,
        color = colors.surfaceElevated,
        contentColor = colors.textPrimary,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(spacing.spaceSM),
        ) {
            CoverArtImage(
                coverArtId = item.coverArtId,
                sizeBucket = CoverArtSizeBucket.THUMB,
                contentDescription = "${item.title} artwork",
                shape = NavifieldTheme.shapes.coverArt,
                modifier = Modifier.size(spacing.minTouchTarget),
            )
            Text(
                text = item.title,
                style = typography.titleTrack,
                color = colors.textPrimary,
                maxLines = titleTrackMaxLines(LocalDensity.current.fontScale),
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f).padding(end = spacing.spaceSM),
            )
        }
    }
}

@Composable
fun TrackCard(
    track: Track,
    onClick: (() -> Unit)? = null,
    isActive: Boolean = false,
    isOffline: Boolean = false,
    isLocallyAvailable: Boolean = false,
    onOverflowClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val spacing = NavifieldTheme.spacing
    val typography = NavifieldTheme.typography
    val cardWidth = spacing.spaceXL * 6
    val unavailableOffline = isOffline && !isLocallyAvailable
    val contentAlpha = if (unavailableOffline) SEARCH_ROW_OFFLINE_ALPHA else 1f

    val clickableModifier =
        if (onClick != null) {
            Modifier.clickable(enabled = !unavailableOffline, onClick = onClick)
        } else {
            Modifier
        }

    Column(
        modifier =
            modifier
                .width(cardWidth)
                .sizeIn(minWidth = spacing.minTouchTarget, minHeight = spacing.minTouchTarget)
                .then(clickableModifier)
                .semantics(mergeDescendants = onClick == null) {
                    if (unavailableOffline) {
                        stateDescription = "Unavailable offline"
                    }
                }
                .padding(spacing.spaceXS)
                .testTag("track_card_${track.id}"),
        verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
    ) {
        CoverArtImage(
            coverArtId = track.coverArtId,
            sizeBucket = CoverArtSizeBucket.CARD,
            contentDescription = "${track.albumTitle} cover art",
            shape = NavifieldTheme.shapes.coverArt,
            modifier = Modifier.fillMaxWidth().aspectRatio(1f).alpha(contentAlpha),
        )
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(spacing.spaceXS),
            ) {
                Text(
                    text = track.title,
                    style = typography.titleTrack,
                    color = if (isActive) colors.accentPrimary else colors.textPrimary,
                    maxLines = titleTrackMaxLines(LocalDensity.current.fontScale),
                    overflow = TextOverflow.Ellipsis,
                    modifier =
                        Modifier
                            .testTag("track_card_title_${track.id}")
                            .alpha(contentAlpha),
                )
                Text(
                    text = track.artistName,
                    style = typography.bodySubtitle,
                    color = colors.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.alpha(contentAlpha),
                )
            }
            if (onOverflowClick != null) {
                IconButton(
                    onClick = onOverflowClick,
                    modifier =
                        Modifier
                            .sizeIn(
                                minWidth = spacing.minTouchTarget,
                                minHeight = spacing.minTouchTarget,
                            )
                            .testTag("track_card_overflow_${track.id}"),
                ) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "Track options",
                        tint = colors.textSecondary,
                    )
                }
            }
        }
        if (unavailableOffline) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(spacing.spaceXS),
                modifier = Modifier.clearAndSetSemantics {},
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
}
