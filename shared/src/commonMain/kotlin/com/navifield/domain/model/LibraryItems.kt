package com.navifield.domain.model

sealed interface LibraryItems {
    data class Playlists(val items: List<ServerPlaylist>) : LibraryItems

    data class Albums(val items: List<Album>) : LibraryItems

    data class Artists(val items: List<Artist>) : LibraryItems

    data class Downloaded(val tracks: List<Track>) : LibraryItems

    data class Favorites(
        val albums: List<Album>,
        val tracks: List<Track>,
    ) : LibraryItems
}
