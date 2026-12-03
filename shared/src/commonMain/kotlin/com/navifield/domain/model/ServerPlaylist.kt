package com.navifield.domain.model

import kotlinx.datetime.Instant

enum class PlaylistOrigin {
    SERVER,
    LOCAL,
    LOCAL_AI,
}

data class ServerPlaylist(
    val id: String,
    val name: String,
    val songCount: Int,
    val durationSec: Int,
    val coverArtId: String?,
    val changedAt: Instant?,
    val origin: PlaylistOrigin = PlaylistOrigin.SERVER,
)

data class ServerPlaylistTrack(
    val playlistId: String,
    val position: Int,
    val trackId: String,
)
