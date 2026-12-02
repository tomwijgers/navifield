package com.navifield.data.network

import com.navifield.data.network.dto.SubsonicCatalogEnvelope
import com.navifield.data.network.dto.SubsonicCatalogPayload
import com.navifield.data.network.dto.SubsonicScanStatusDto
import com.navifield.data.network.mapper.AlbumWithTracks
import com.navifield.data.network.mapper.PlaylistWithTracks
import com.navifield.data.network.mapper.StarredIds
import com.navifield.data.network.mapper.toAlbumWithTracks
import com.navifield.data.network.mapper.toDomainAlbums
import com.navifield.data.network.mapper.toDomainArtists
import com.navifield.data.network.mapper.toDomainGenres
import com.navifield.data.network.mapper.toDomainPlaylists
import com.navifield.data.network.mapper.toPlaylistWithTracks
import com.navifield.data.network.mapper.toStarredIds
import com.navifield.domain.auth.SubsonicAuthSigner
import com.navifield.domain.model.Album
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.Artist
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.Genre
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.ServerPlaylist
import io.ktor.client.HttpClient
import io.ktor.client.call.body
import io.ktor.client.request.get
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException

/**
 * Ktor OpenSubsonic API client for indexing Navidrome catalog metadata.
 */
class NavidromeCatalogApi(
    private val httpClient: HttpClient,
    private val authSigner: SubsonicAuthSigner,
) {
    suspend fun getScanStatus(
        config: ServerConfig,
        password: String,
    ): AppResult<SubsonicScanStatusDto> =
        executeEndpoint(
            config = config,
            password = password,
            endpoint = "getScanStatus",
        ) { payload ->
            payload.scanStatus ?: SubsonicScanStatusDto()
        }

    suspend fun getArtists(
        config: ServerConfig,
        password: String,
    ): AppResult<List<Artist>> =
        executeEndpoint(
            config = config,
            password = password,
            endpoint = "getArtists",
        ) { payload ->
            payload.artists.toDomainArtists()
        }

    suspend fun getAlbumList2(
        config: ServerConfig,
        password: String,
        type: String = "newest",
        size: Int = DEFAULT_ALBUM_PAGE_SIZE,
        offset: Int = 0,
    ): AppResult<List<Album>> =
        executeEndpoint(
            config = config,
            password = password,
            endpoint = "getAlbumList2",
            extraParams =
                mapOf(
                    "type" to type,
                    "size" to size.toString(),
                    "offset" to offset.toString(),
                ),
        ) { payload ->
            payload.albumList2.toDomainAlbums()
        }

    suspend fun getAlbum(
        config: ServerConfig,
        password: String,
        albumId: String,
    ): AppResult<AlbumWithTracks> =
        executeEndpointResult(
            config = config,
            password = password,
            endpoint = "getAlbum",
            extraParams = mapOf("id" to albumId),
        ) { payload ->
            val album = payload.album
            if (album == null) {
                AppResult.Failure(DomainError.ServerError(code = -1, message = "Missing album payload for id=$albumId"))
            } else {
                AppResult.Success(album.toAlbumWithTracks())
            }
        }

    suspend fun getGenres(
        config: ServerConfig,
        password: String,
    ): AppResult<List<Genre>> =
        executeEndpoint(
            config = config,
            password = password,
            endpoint = "getGenres",
        ) { payload ->
            payload.genres.toDomainGenres()
        }

    suspend fun getPlaylists(
        config: ServerConfig,
        password: String,
    ): AppResult<List<ServerPlaylist>> =
        executeEndpoint(
            config = config,
            password = password,
            endpoint = "getPlaylists",
        ) { payload ->
            payload.playlists.toDomainPlaylists()
        }

    suspend fun getPlaylist(
        config: ServerConfig,
        password: String,
        playlistId: String,
    ): AppResult<PlaylistWithTracks> =
        executeEndpointResult(
            config = config,
            password = password,
            endpoint = "getPlaylist",
            extraParams = mapOf("id" to playlistId),
        ) { payload ->
            val playlist = payload.playlist
            if (playlist == null) {
                AppResult.Failure(DomainError.ServerError(code = -1, message = "Missing playlist payload for id=$playlistId"))
            } else {
                AppResult.Success(playlist.toPlaylistWithTracks())
            }
        }

    suspend fun getStarred2(
        config: ServerConfig,
        password: String,
    ): AppResult<StarredIds> =
        executeEndpoint(
            config = config,
            password = password,
            endpoint = "getStarred2",
        ) { payload ->
            payload.starred2.toStarredIds()
        }

    private suspend inline fun <T> executeEndpoint(
        config: ServerConfig,
        password: String,
        endpoint: String,
        extraParams: Map<String, String> = emptyMap(),
        crossinline mapper: (SubsonicCatalogPayload) -> T,
    ): AppResult<T> =
        executeEndpointResult(
            config = config,
            password = password,
            endpoint = endpoint,
            extraParams = extraParams,
        ) { payload ->
            AppResult.Success(mapper(payload))
        }

    private suspend inline fun <T> executeEndpointResult(
        config: ServerConfig,
        password: String,
        endpoint: String,
        extraParams: Map<String, String> = emptyMap(),
        crossinline mapper: (SubsonicCatalogPayload) -> AppResult<T>,
    ): AppResult<T> {
        val baseUrl = config.baseUrl.trimEnd('/')
        val signedParams = authSigner.signParams(username = config.username, password = password)
        return try {
            val response =
                httpClient.get("$baseUrl/rest/$endpoint") {
                    url {
                        signedParams.forEach { (key, value) ->
                            parameters.append(key, value)
                        }
                        extraParams.forEach { (key, value) ->
                            parameters.append(key, value)
                        }
                    }
                }
            if (!response.status.isSuccess()) {
                return AppResult.Failure(
                    DomainError.ServerError(
                        code = response.status.value,
                        message = response.status.description,
                    ),
                )
            }
            val envelope = response.body<SubsonicCatalogEnvelope>()
            val payload = envelope.subsonicResponse
            if (payload.status != "ok") {
                return AppResult.Failure(SubsonicErrorMapper.mapSubsonicError(payload.error))
            }
            mapper(payload)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (throwable: Throwable) {
            AppResult.Failure(SubsonicErrorMapper.mapThrowable(throwable))
        }
    }

    companion object {
        const val DEFAULT_ALBUM_PAGE_SIZE = 500
    }
}
