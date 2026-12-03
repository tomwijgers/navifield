package com.navifield.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Album
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import coil3.compose.AsyncImage
import coil3.compose.LocalPlatformContext
import coil3.request.ImageRequest
import com.navifield.domain.model.CoverArtRequest
import com.navifield.domain.model.CoverArtSizeBucket
import com.navifield.ui.theme.NavifieldTheme

/**
 * Renders album/artist/playlist cover art via Coil 3 using non-null [CoverArtRequest] keys with zero Composable I/O.
 */
@Composable
fun CoverArtImage(
    coverArtId: String?,
    sizeBucket: CoverArtSizeBucket,
    contentDescription: String?,
    modifier: Modifier = Modifier,
    shape: Shape = NavifieldTheme.shapes.coverArt,
) {
    val colors = NavifieldTheme.colors
    val clippedModifier =
        modifier
            .clip(shape)
            .background(colors.surfaceInteractive)

    if (coverArtId.isNullOrBlank()) {
        CoverArtPlaceholder(
            contentDescription = contentDescription,
            modifier = clippedModifier,
        )
        return
    }

    val platformContext = LocalPlatformContext.current
    val request =
        remember(platformContext, coverArtId, sizeBucket) {
            ImageRequest.Builder(platformContext)
                .data(CoverArtRequest(coverArtId = coverArtId, sizeBucket = sizeBucket))
                .build()
        }
    var isLoaded by remember(coverArtId, sizeBucket) { mutableStateOf(false) }

    Box(
        modifier = clippedModifier,
        contentAlignment = Alignment.Center,
    ) {
        if (!isLoaded) {
            CoverArtPlaceholder(
                contentDescription = null,
                modifier = Modifier.fillMaxSize(),
            )
        }
        AsyncImage(
            model = request,
            contentDescription = contentDescription,
            contentScale = ContentScale.Crop,
            onSuccess = { isLoaded = true },
            onError = { isLoaded = false },
            modifier = Modifier.fillMaxSize(),
        )
    }
}

@Composable
private fun CoverArtPlaceholder(
    contentDescription: String?,
    modifier: Modifier = Modifier,
) {
    val colors = NavifieldTheme.colors
    val accessibilityModifier =
        if (contentDescription != null) {
            Modifier.semantics {
                this.contentDescription = contentDescription
                this.role = Role.Image
            }
        } else {
            Modifier
        }

    Box(
        modifier = modifier.then(accessibilityModifier),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            imageVector = Icons.Filled.Album,
            contentDescription = null,
            tint = colors.textSecondary,
            modifier = Modifier.fillMaxSize(0.45f),
        )
    }
}
