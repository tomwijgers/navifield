package com.navifield.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.ui.theme.NavifieldTheme

/**
 * Renders playlist hero artwork using [coverArtId] when present or a 2x2 collage fallback from [collageCoverArtIds].
 */
@Composable
fun PlaylistCollageArt(
    coverArtId: String?,
    collageCoverArtIds: List<String>,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    sizeBucket: CoverArtSizeBucket = CoverArtSizeBucket.HERO,
) {
    val shape = NavifieldTheme.shapes.coverArt
    if (!coverArtId.isNullOrBlank()) {
        CoverArtImage(
            coverArtId = coverArtId,
            sizeBucket = sizeBucket,
            contentDescription = contentDescription,
            shape = shape,
            modifier = modifier.aspectRatio(1f),
        )
        return
    }

    if (collageCoverArtIds.size < 4) {
        CoverArtImage(
            coverArtId = collageCoverArtIds.firstOrNull(),
            sizeBucket = sizeBucket,
            contentDescription = contentDescription,
            shape = shape,
            modifier = modifier.aspectRatio(1f),
        )
        return
    }

    val accessibilityModifier =
        if (contentDescription != null) {
            Modifier.semantics {
                this.contentDescription = contentDescription
                this.role = Role.Image
            }
        } else {
            Modifier
        }

    Column(
        modifier =
            modifier
                .aspectRatio(1f)
                .clip(shape)
                .then(accessibilityModifier),
    ) {
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
        ) {
            CoverArtImage(
                coverArtId = collageCoverArtIds[0],
                sizeBucket = CoverArtSizeBucket.THUMB,
                contentDescription = null,
                shape = RectangleShape,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
            )
            CoverArtImage(
                coverArtId = collageCoverArtIds[1],
                sizeBucket = CoverArtSizeBucket.THUMB,
                contentDescription = null,
                shape = RectangleShape,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxHeight(),
            )
        }
        Row(
            modifier =
                Modifier
                    .fillMaxWidth()
                    .weight(1f),
        ) {
            CoverArtImage(
                coverArtId = collageCoverArtIds[2],
                sizeBucket = CoverArtSizeBucket.THUMB,
                contentDescription = null,
                shape = RectangleShape,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxSize(),
            )
            CoverArtImage(
                coverArtId = collageCoverArtIds[3],
                sizeBucket = CoverArtSizeBucket.THUMB,
                contentDescription = null,
                shape = RectangleShape,
                modifier =
                    Modifier
                        .weight(1f)
                        .fillMaxSize(),
            )
        }
    }
}
