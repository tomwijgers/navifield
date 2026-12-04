package com.navifield.data.local.mapper

import com.navifield.data.local.entity.AlbumEntity
import com.navifield.data.local.entity.ArtistEntity
import com.navifield.data.local.entity.GenreEntity
import com.navifield.data.local.entity.ServerPlaylistEntity
import com.navifield.data.local.entity.ServerPlaylistTrackEntity
import com.navifield.data.local.entity.SyncStateEntity
import com.navifield.data.local.entity.TrackEntity
import com.navifield.domain.model.Album
import com.navifield.domain.model.Artist
import com.navifield.domain.model.Genre
import com.navifield.domain.model.PlaylistOrigin
import com.navifield.domain.model.ServerPlaylist
import com.navifield.domain.model.ServerPlaylistTrack
import com.navifield.domain.model.SyncState
import com.navifield.domain.model.Track

fun Artist.toEntity(starredAtMs: Long? = null): ArtistEntity =
    ArtistEntity(
        id = id,
        name = name,
        albumCount = albumCount,
        coverArtId = coverArtId,
        isStarred = isStarred,
        starredAtMs = starredAtMs,
    )

fun ArtistEntity.toDomain(): Artist =
    Artist(
        id = id,
        name = name,
        albumCount = albumCount,
        coverArtId = coverArtId,
        isStarred = isStarred,
    )

fun Album.toEntity(starredAtMs: Long? = null): AlbumEntity =
    AlbumEntity(
        id = id,
        artistId = artistId,
        artistName = artistName,
        title = title,
        year = year,
        genre = genre,
        songCount = songCount,
        durationSec = durationSec,
        coverArtId = coverArtId,
        createdAt = createdAt,
        isStarred = isStarred,
        starredAtMs = starredAtMs,
    )

fun AlbumEntity.toDomain(): Album =
    Album(
        id = id,
        artistId = artistId,
        artistName = artistName,
        title = title,
        year = year,
        genre = genre,
        songCount = songCount,
        durationSec = durationSec,
        coverArtId = coverArtId,
        createdAt = createdAt,
        isStarred = isStarred,
    )

fun Track.toEntity(starredAtMs: Long? = null): TrackEntity =
    TrackEntity(
        id = id,
        albumId = albumId,
        artistId = artistId,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        durationSec = durationSec,
        trackNumber = trackNumber,
        discNumber = discNumber,
        genre = genre,
        year = year,
        bitRateKbps = bitRateKbps,
        suffix = suffix,
        sizeBytes = sizeBytes,
        coverArtId = coverArtId,
        createdAt = createdAt,
        isStarred = isStarred,
        starredAtMs = starredAtMs,
    )

fun TrackEntity.toDomain(): Track =
    Track(
        id = id,
        albumId = albumId,
        artistId = artistId,
        title = title,
        artistName = artistName,
        albumTitle = albumTitle,
        durationSec = durationSec,
        trackNumber = trackNumber,
        discNumber = discNumber,
        genre = genre,
        year = year,
        bitRateKbps = bitRateKbps,
        suffix = suffix,
        sizeBytes = sizeBytes,
        coverArtId = coverArtId,
        createdAt = createdAt,
        isStarred = isStarred,
    )

fun Genre.toEntity(): GenreEntity =
    GenreEntity(
        name = name,
        songCount = songCount,
        albumCount = albumCount,
    )

fun GenreEntity.toDomain(): Genre =
    Genre(
        name = name,
        songCount = songCount,
        albumCount = albumCount,
    )

fun ServerPlaylist.toEntity(): ServerPlaylistEntity =
    ServerPlaylistEntity(
        id = id,
        name = name,
        songCount = songCount,
        durationSec = durationSec,
        coverArtId = coverArtId,
        changedAt = changedAt,
        origin = origin.name,
    )

fun ServerPlaylistEntity.toDomain(): ServerPlaylist =
    ServerPlaylist(
        id = id,
        name = name,
        songCount = songCount,
        durationSec = durationSec,
        coverArtId = coverArtId,
        changedAt = changedAt,
        origin = PlaylistOrigin.entries.firstOrNull { it.name == origin } ?: PlaylistOrigin.SERVER,
    )

fun ServerPlaylistTrack.toEntity(): ServerPlaylistTrackEntity =
    ServerPlaylistTrackEntity(
        playlistId = playlistId,
        position = position,
        trackId = trackId,
    )

fun SyncState.toEntity(): SyncStateEntity =
    SyncStateEntity(
        id = SyncStateEntity.SINGLETON_ID,
        lastScan = lastScan,
        scanCount = scanCount,
        lastSyncedAt = lastSyncedAt,
    )

fun SyncStateEntity.toDomain(): SyncState =
    SyncState(
        lastScan = lastScan,
        scanCount = scanCount,
        lastSyncedAt = lastSyncedAt,
    )
