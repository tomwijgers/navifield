package com.navifield.data.network.dto

import com.navifield.data.network.SubsonicErrorDto
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SubsonicCatalogEnvelope(
    @SerialName("subsonic-response")
    val subsonicResponse: SubsonicCatalogPayload,
)

@Serializable
data class SubsonicCatalogPayload(
    val status: String = "",
    val error: SubsonicErrorDto? = null,
    val scanStatus: SubsonicScanStatusDto? = null,
    val artists: SubsonicArtistsContainerDto? = null,
    val albumList2: SubsonicAlbumList2Dto? = null,
    val album: SubsonicAlbumDto? = null,
    val genres: SubsonicGenresContainerDto? = null,
    val playlists: SubsonicPlaylistsContainerDto? = null,
    val playlist: SubsonicPlaylistDto? = null,
    val starred2: SubsonicStarred2Dto? = null,
)

@Serializable
data class SubsonicScanStatusDto(
    val scanning: Boolean = false,
    val count: Int? = null,
    val lastScan: String? = null,
)

@Serializable
data class SubsonicArtistsContainerDto(
    val index: List<SubsonicArtistIndexDto> = emptyList(),
)

@Serializable
data class SubsonicArtistIndexDto(
    val name: String = "",
    val artist: List<SubsonicArtistDto> = emptyList(),
)

@Serializable
data class SubsonicArtistDto(
    val id: String,
    val name: String = "",
    val albumCount: Int = 0,
    val coverArt: String? = null,
    val starred: String? = null,
)

@Serializable
data class SubsonicAlbumList2Dto(
    val album: List<SubsonicAlbumDto> = emptyList(),
)

@Serializable
data class SubsonicAlbumDto(
    val id: String,
    val artistId: String? = null,
    val artist: String = "",
    val name: String? = null,
    val title: String? = null,
    val year: Int? = null,
    val genre: String? = null,
    val songCount: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null,
    val created: String? = null,
    val starred: String? = null,
    val song: List<SubsonicTrackDto> = emptyList(),
)

@Serializable
data class SubsonicTrackDto(
    val id: String,
    val albumId: String? = null,
    val artistId: String? = null,
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val duration: Int = 0,
    val track: Int = 0,
    val discNumber: Int? = null,
    val genre: String? = null,
    val year: Int? = null,
    val bitRate: Int? = null,
    val suffix: String? = null,
    val size: Long? = null,
    val coverArt: String? = null,
    val created: String? = null,
    val starred: String? = null,
)

@Serializable
data class SubsonicGenresContainerDto(
    val genre: List<SubsonicGenreDto> = emptyList(),
)

@Serializable
data class SubsonicGenreDto(
    val value: String = "",
    val songCount: Int = 0,
    val albumCount: Int = 0,
)

@Serializable
data class SubsonicPlaylistsContainerDto(
    val playlist: List<SubsonicPlaylistDto> = emptyList(),
)

@Serializable
data class SubsonicPlaylistDto(
    val id: String,
    val name: String = "",
    val songCount: Int = 0,
    val duration: Int = 0,
    val coverArt: String? = null,
    val changed: String? = null,
    val entry: List<SubsonicTrackDto> = emptyList(),
)

@Serializable
data class SubsonicStarred2Dto(
    val artist: List<SubsonicArtistDto> = emptyList(),
    val album: List<SubsonicAlbumDto> = emptyList(),
    val song: List<SubsonicTrackDto> = emptyList(),
)
