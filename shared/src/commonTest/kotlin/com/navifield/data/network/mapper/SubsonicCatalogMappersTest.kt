package com.navifield.data.network.mapper

import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.data.network.HttpClientFactory
import com.navifield.data.network.NavidromeCatalogApi
import com.navifield.data.network.dto.SubsonicCatalogEnvelope
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.PlaylistOrigin
import com.navifield.domain.model.ServerConfig
import com.navifield.testing.loadFixture
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.datetime.Instant
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNull
import kotlin.test.assertTrue

class SubsonicCatalogMappersTest {
    private val json = HttpClientFactory.defaultJson
    private val fixedSigner = DefaultSubsonicAuthSigner(SaltGenerator { "salt9999" })
    private val serverConfig = ServerConfig(baseUrl = "https://music.example.com", username = "alex")

    @Test
    fun decodesScanStatusIdleAndScanningFixtures() {
        val idle = json.decodeFromString<SubsonicCatalogEnvelope>(loadFixture("scan_status_idle.json")).subsonicResponse.scanStatus
        val scanning = json.decodeFromString<SubsonicCatalogEnvelope>(loadFixture("scan_status_scanning.json")).subsonicResponse.scanStatus

        assertEquals(false, idle?.scanning)
        assertEquals(420, idle?.count)
        assertEquals("2026-01-15T10:30:00Z", idle?.lastScan)

        assertEquals(true, scanning?.scanning)
        assertEquals(120, scanning?.count)
        assertNull(scanning?.lastScan)
    }

    @Test
    fun mapsArtistsAlbumsMultiDiscTracksGenresPlaylistsAndStarredFixtures() {
        val artistsEnvelope = json.decodeFromString<SubsonicCatalogEnvelope>(loadFixture("get_artists.json"))
        val artists = artistsEnvelope.subsonicResponse.artists.toDomainArtists()
        assertEquals(2, artists.size)
        assertEquals("ar-1", artists[0].id)
        assertEquals("Boards of Canada", artists[0].name)
        assertEquals(2, artists[0].albumCount)
        assertEquals("ar-cov-1", artists[0].coverArtId)
        assertTrue(artists[0].isStarred)
        assertFalse(artists[1].isStarred)

        val albumsEnvelope = json.decodeFromString<SubsonicCatalogEnvelope>(loadFixture("get_album_list2_page1.json"))
        val albums = albumsEnvelope.subsonicResponse.albumList2.toDomainAlbums()
        assertEquals(2, albums.size)
        assertEquals(Instant.parse("2025-10-01T12:00:00Z"), albums[0].createdAt)
        assertTrue(albums[0].isStarred)
        assertNull(albums[1].createdAt) // malformed timestamp becomes null cleanly
        assertFalse(albums[1].isStarred)

        val albumDetailEnvelope = json.decodeFromString<SubsonicCatalogEnvelope>(loadFixture("get_album_multi_disc.json"))
        val tracks = albumDetailEnvelope.subsonicResponse.album.toDomainTracks()
        assertEquals(3, tracks.size)
        assertEquals(945, tracks[0].bitRateKbps)
        assertEquals(37912345L, tracks[0].sizeBytes)
        assertEquals(1, tracks[0].discNumber)
        assertTrue(tracks[0].isStarred)

        assertEquals(2, tracks[1].discNumber)
        assertNull(tracks[1].genre)
        assertNull(tracks[1].year)
        assertEquals(0L, tracks[1].sizeBytes)

        // Track omitting discNumber, genre, year, bitRate, size defaults cleanly and falls back to album coverArt
        assertEquals(1, tracks[2].discNumber)
        assertEquals("al-cov-1", tracks[2].coverArtId)
        assertNull(tracks[2].genre)
        assertNull(tracks[2].year)
        assertNull(tracks[2].bitRateKbps)
        assertNull(tracks[2].suffix)
        assertEquals(0L, tracks[2].sizeBytes)

        val genresEnvelope = json.decodeFromString<SubsonicCatalogEnvelope>(loadFixture("get_genres.json"))
        val genres = genresEnvelope.subsonicResponse.genres.toDomainGenres()
        assertEquals(2, genres.size)
        assertEquals("Electronic", genres[0].name)
        assertEquals(42, genres[0].songCount)
        assertEquals(6, genres[0].albumCount)

        val playlistsEnvelope = json.decodeFromString<SubsonicCatalogEnvelope>(loadFixture("get_playlists.json"))
        val playlists = playlistsEnvelope.subsonicResponse.playlists.toDomainPlaylists()
        assertEquals(1, playlists.size)
        assertEquals(PlaylistOrigin.SERVER, playlists[0].origin)
        assertEquals(Instant.parse("2026-01-10T21:15:30Z"), playlists[0].changedAt)

        val playlistDetailEnvelope = json.decodeFromString<SubsonicCatalogEnvelope>(loadFixture("get_playlist_detail.json"))
        val playlistTracks = playlistDetailEnvelope.subsonicResponse.playlist.toDomainPlaylistTracks()
        assertEquals(2, playlistTracks.size)
        assertEquals(0, playlistTracks[0].position)
        assertEquals("tr-1", playlistTracks[0].trackId)
        assertEquals(1, playlistTracks[1].position)
        assertEquals("tr-2", playlistTracks[1].trackId)

        val starredEnvelope = json.decodeFromString<SubsonicCatalogEnvelope>(loadFixture("get_starred2.json"))
        val starred = starredEnvelope.subsonicResponse.starred2.toStarredIds()
        assertEquals(setOf("ar-1"), starred.artistIds)
        assertEquals(setOf("al-1"), starred.albumIds)
        assertEquals(setOf("tr-1"), starred.trackIds)
    }

    @Test
    fun catalogApiCallsSignedEndpointsAndMapsSubsonicErrors() =
        runTest {
            val capturedUrls = mutableListOf<String>()
            val engine =
                MockEngine { request ->
                    capturedUrls += request.url.toString()
                    when (request.url.encodedPath) {
                        "/rest/getScanStatus" ->
                            respond(
                                content = loadFixture("scan_status_idle.json"),
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                        "/rest/getAlbumList2" ->
                            respond(
                                content = loadFixture("ping_error_40.json"),
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                        else ->
                            respond(
                                content = loadFixture("get_genres.json"),
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                    }
                }
            val api = NavidromeCatalogApi(HttpClientFactory.create(engine), fixedSigner)

            val scan = api.getScanStatus(serverConfig, "secret")
            val scanOk = assertIs<AppResult.Success<*>>(scan).value as com.navifield.data.network.dto.SubsonicScanStatusDto
            assertEquals(420, scanOk.count)
            assertTrue(capturedUrls[0].contains("/rest/getScanStatus?"))
            assertTrue(capturedUrls[0].contains("s=salt9999"))

            val failed = api.getAlbumList2(serverConfig, "secret", offset = 500, size = 500)
            val err = assertIs<AppResult.Failure>(failed).error
            assertEquals(DomainError.Unauthorized, err)
            assertTrue(capturedUrls[1].contains("offset=500"))
            assertTrue(capturedUrls[1].contains("size=500"))
            assertTrue(capturedUrls[1].contains("type=newest"))
        }

    @Test
    fun decodesGoNullCollectionFieldsAndFallsBackToAlbumArtistAndCoverArt() {
        val nullPayload =
            """
            {
              "subsonic-response": {
                "status": "ok",
                "artists": {"index": null},
                "albumList2": {"album": null},
                "album": {
                  "id": "al-null",
                  "artistId": "ar-null",
                  "artist": "Album Fallback Artist",
                  "name": "Fallback Album",
                  "coverArt": "al-cov-fallback",
                  "song": [
                    {"id": "tr-fb", "title": "Track Missing Artist", "artist": "", "coverArt": null}
                  ]
                },
                "genres": {"genre": [{"value": null, "songCount": 1, "albumCount": 1}, {"value": "Ambient", "songCount": 2, "albumCount": 1}]},
                "playlists": {"playlist": null},
                "playlist": {"id": "pl-null", "name": "Empty", "entry": null},
                "starred2": {"artist": null, "album": null, "song": null}
              }
            }
            """.trimIndent()

        val payload = json.decodeFromString<SubsonicCatalogEnvelope>(nullPayload).subsonicResponse
        assertEquals(emptyList(), payload.artists.toDomainArtists())
        assertEquals(emptyList(), payload.albumList2.toDomainAlbums())
        assertEquals(listOf("Ambient"), payload.genres.toDomainGenres().map { it.name })
        assertEquals(emptyList(), payload.playlists.toDomainPlaylists())
        assertEquals(emptyList(), payload.playlist.toDomainPlaylistTracks())
        assertEquals(StarredIds(), payload.starred2.toStarredIds())

        val tracks = payload.album.toDomainTracks()
        assertEquals(1, tracks.size)
        assertEquals("Album Fallback Artist", tracks[0].artistName)
        assertEquals("al-cov-fallback", tracks[0].coverArtId)
    }
}
