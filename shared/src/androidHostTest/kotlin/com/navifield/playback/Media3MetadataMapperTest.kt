package com.navifield.playback

import com.navifield.domain.model.Track
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class Media3MetadataMapperTest {
    @Test
    fun mapsTrackToMediaItemWithNonSecretNavifieldUrisAndMetadata() {
        val track =
            Track(
                id = "tr-42",
                albumId = "al-7",
                artistId = "ar-3",
                title = "Midnight Echo",
                artistName = "Echo Band",
                albumTitle = "Nocturne",
                durationSec = 245,
                trackNumber = 3,
                discNumber = 1,
                genre = "Electronic",
                year = 2024,
                bitRateKbps = 980,
                suffix = "flac",
                sizeBytes = 30_000_000L,
                coverArtId = "cov-99",
                createdAt = null,
                isStarred = true,
            )

        val item = Media3MetadataMapper.toMediaItem(track)

        assertEquals("tr-42", item.mediaId)
        assertEquals("navifield://track/tr-42", item.localConfiguration?.uri.toString())
        assertEquals("Midnight Echo", item.mediaMetadata.title.toString())
        assertEquals("Echo Band", item.mediaMetadata.artist.toString())
        assertEquals("Nocturne", item.mediaMetadata.albumTitle.toString())
        assertEquals(3, item.mediaMetadata.trackNumber)
        assertEquals(1, item.mediaMetadata.discNumber)
        assertEquals("navifield://cover/cov-99?size=512", item.mediaMetadata.artworkUri.toString())
        assertFalse(item.localConfiguration?.uri.toString().contains("t="))
        assertFalse(item.mediaMetadata.artworkUri.toString().contains("s="))
        assertEquals("cov-99", Media3MetadataMapper.parseCoverArtId(item.mediaMetadata.artworkUri!!))
        assertEquals("tr-42", Media3MetadataMapper.parseTrackId(item.localConfiguration!!.uri))
    }

    @Test
    fun omitsArtworkUriWhenCoverArtIdIsNullOrBlank() {
        val track =
            Track(
                id = "tr-10",
                albumId = "al-1",
                artistId = "ar-1",
                title = "Plain Song",
                artistName = "Artist",
                albumTitle = "Album",
                durationSec = 180,
                trackNumber = 1,
                discNumber = 1,
                genre = null,
                year = null,
                bitRateKbps = null,
                suffix = null,
                sizeBytes = 0L,
                coverArtId = " ",
                createdAt = null,
                isStarred = false,
            )

        val item = Media3MetadataMapper.toMediaItem(track)

        assertNull(item.mediaMetadata.artworkUri)
    }
}
