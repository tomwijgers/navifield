package com.navifield.data.network.mapper

import com.navifield.data.network.dto.SubsonicAlbumDto
import com.navifield.data.network.dto.SubsonicAlbumList2Dto
import com.navifield.data.network.dto.SubsonicArtistDto
import com.navifield.data.network.dto.SubsonicArtistsContainerDto
import com.navifield.data.network.dto.SubsonicGenreDto
import com.navifield.data.network.dto.SubsonicGenresContainerDto
import com.navifield.data.network.dto.SubsonicPlaylistDto
import com.navifield.data.network.dto.SubsonicPlaylistsContainerDto
import com.navifield.data.network.dto.SubsonicStarred2Dto
import com.navifield.data.network.dto.SubsonicTrackDto
import com.navifield.domain.model.Album
import com.navifield.domain.model.Artist
import com.navifield.domain.model.Genre
import com.navifield.domain.model.PlaylistOrigin
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.ServerPlaylistTrack
import com.navifield.domain.model.Track
import kotlinx.datetime.Instant

data class StarredIds(
    val artistIds: Set<String> = emptySet(),
    val albumIds: Set<String> = emptySet(),
    val trackIds: Set<String> = emptySet(),
)

data class AlbumWithTracks(
    val album: Album,
    val tracks: List<Track>,
)

data class PlaylistWithTracks(
    val playlist: ServerPlaylist,
    val tracks: List<ServerPlaylistTrack>,
)

fun SubsonicArtistsContainerDto?.toDomainArtists(): List<Artist> =
    this?.index
        .orEmpty()
        .flatMap { it.artist }
        .map { it.toDomain() }

fun SubsonicArtistDto.toDomain(): Artist =
    Artist(
        id = id,
        name = name,
        albumCount = albumCount,
        coverArtId = coverArt?.takeIf { it.isNotBlank() },
        isStarred = !starred.isNullOrBlank(),
    )

fun SubsonicAlbumList2Dto?.toDomainAlbums(): List<Album> =
    this?.album
        .orEmpty()
        .map { it.toDomainAlbum() }

fun SubsonicAlbumDto.toDomainAlbum(): Album =
    Album(
        id = id,
        artistId = artistId.orEmpty(),
        artistName = artist,
        title = title?.takeIf { it.isNotBlank() } ?: name.orEmpty(),
        year = year,
        genre = genre?.takeIf { it.isNotBlank() },
        songCount = songCount,
        durationSec = duration,
        coverArtId = coverArt?.takeIf { it.isNotBlank() },
        createdAt = parseInstantOrNull(created),
        isStarred = !starred.isNullOrBlank(),
    )

fun SubsonicAlbumDto?.toDomainTracks(): List<Track> {
    if (this == null) return emptyList()
    val albumCover = coverArt?.takeIf { it.isNotBlank() }
    val albumTitle = title?.takeIf { it.isNotBlank() } ?: name.orEmpty()
    return song.map { trackDto ->
        trackDto.toDomainTrack(
            fallbackAlbumId = id,
            fallbackArtistId = artistId.orEmpty(),
            fallbackArtistName = artist,
            fallbackAlbumTitle = albumTitle,
            fallbackCoverArtId = albumCover,
        )
    }
}

fun SubsonicAlbumDto.toAlbumWithTracks(): AlbumWithTracks =
    AlbumWithTracks(
        album = toDomainAlbum(),
        tracks = toDomainTracks(),
    )

fun SubsonicTrackDto.toDomainTrack(
    fallbackAlbumId: String = "",
    fallbackArtistId: String = "",
    fallbackArtistName: String = "",
    fallbackAlbumTitle: String = "",
    fallbackCoverArtId: String? = null,
): Track =
    Track(
        id = id,
        albumId = albumId?.takeIf { it.isNotBlank() } ?: fallbackAlbumId,
        artistId = artistId?.takeIf { it.isNotBlank() } ?: fallbackArtistId,
        title = title,
        artistName = artist.takeIf { it.isNotBlank() } ?: fallbackArtistName,
        albumTitle = album.takeIf { it.isNotBlank() } ?: fallbackAlbumTitle,
        durationSec = duration,
        trackNumber = track,
        discNumber = discNumber?.takeIf { it > 0 } ?: 1,
        genre = genre?.takeIf { it.isNotBlank() },
        year = year,
        bitRateKbps = bitRate,
        suffix = suffix?.takeIf { it.isNotBlank() },
        sizeBytes = size ?: 0L,
        coverArtId = coverArt?.takeIf { it.isNotBlank() } ?: fallbackCoverArtId,
        createdAt = parseInstantOrNull(created),
        isStarred = !starred.isNullOrBlank(),
    )

fun SubsonicGenresContainerDto?.toDomainGenres(): List<Genre> =
    this?.genre
        .orEmpty()
        .mapNotNull { it.toDomainOrNull() }

fun SubsonicGenreDto.toDomainOrNull(): Genre? {
    val trimmed = value.trim()
    if (trimmed.isEmpty()) return null
    return Genre(
        name = trimmed,
        songCount = songCount,
        albumCount = albumCount,
    )
}

fun SubsonicPlaylistsContainerDto?.toDomainPlaylists(): List<ServerPlaylist> =
    this?.playlist
        .orEmpty()
        .map { it.toDomainPlaylist() }

fun SubsonicPlaylistDto.toDomainPlaylist(): ServerPlaylist =
    ServerPlaylist(
        id = id,
        name = name,
        songCount = songCount,
        durationSec = duration,
        coverArtId = coverArt?.takeIf { it.isNotBlank() },
        changedAt = parseInstantOrNull(changed),
        origin = PlaylistOrigin.SERVER,
    )

fun SubsonicPlaylistDto?.toDomainPlaylistTracks(): List<ServerPlaylistTrack> {
    if (this == null) return emptyList()
    return entry.mapIndexed { index, track ->
        ServerPlaylistTrack(
            playlistId = id,
            position = index,
            trackId = track.id,
        )
    }
}

fun SubsonicPlaylistDto.toPlaylistWithTracks(): PlaylistWithTracks =
    PlaylistWithTracks(
        playlist = toDomainPlaylist(),
        tracks = toDomainPlaylistTracks(),
    )

fun SubsonicStarred2Dto?.toStarredIds(): StarredIds {
    if (this == null) return StarredIds()
    return StarredIds(
        artistIds = artist.mapTo(linkedSetOf()) { it.id },
        albumIds = album.mapTo(linkedSetOf()) { it.id },
        trackIds = song.mapTo(linkedSetOf()) { it.id },
    )
}

private fun parseInstantOrNull(raw: String?): Instant? {
    val trimmed = raw?.trim().orEmpty()
    if (trimmed.isEmpty()) return null
    return runCatching { Instant.parse(trimmed) }.getOrNull()
}
