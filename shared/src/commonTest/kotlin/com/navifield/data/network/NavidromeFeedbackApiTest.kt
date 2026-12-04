package com.navifield.data.network

import com.navifield.data.auth.DefaultSubsonicAuthSigner
import com.navifield.domain.auth.SaltGenerator
import com.navifield.domain.model.AppResult
import com.navifield.domain.model.DomainError
import com.navifield.domain.model.ServerConfig
import com.navifield.domain.model.StarItemType
import com.navifield.testing.loadFixture
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import kotlinx.coroutines.test.runTest
import kotlinx.io.IOException
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNull

class NavidromeFeedbackApiTest {
    private val signer = DefaultSubsonicAuthSigner(SaltGenerator { "salt1234" })
    private val serverConfig = ServerConfig("https://music.example.com", "alex")

    @Test
    fun scrobbleSendsSubmissionAndOptionalEpochTimeAndParsesOkFixture() =
        runTest {
            val urls = mutableListOf<io.ktor.http.Url>()
            val engine =
                MockEngine { request ->
                    urls += request.url
                    respond(
                        content = loadFixture("scrobble_ok.json"),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val api = NavidromeFeedbackApi(HttpClientFactory.create(engine), signer)

            val nowPlaying = api.scrobble(serverConfig, "secret", "tr-1", submission = false, timeEpochMs = null)
            val completed = api.scrobble(serverConfig, "secret", "tr-1", submission = true, timeEpochMs = 1_700_000_123_000L)

            assertIs<AppResult.Success<Unit>>(nowPlaying)
            assertIs<AppResult.Success<Unit>>(completed)

            assertEquals("/rest/scrobble", urls[0].encodedPath)
            assertEquals("tr-1", urls[0].parameters["id"])
            assertEquals("false", urls[0].parameters["submission"])
            assertNull(urls[0].parameters["time"])

            assertEquals("true", urls[1].parameters["submission"])
            assertEquals("1700000123000", urls[1].parameters["time"])
        }

    @Test
    fun starAndUnstarUseIdForTracksAndAlbumIdForAlbums() =
        runTest {
            val urls = mutableListOf<io.ktor.http.Url>()
            val engine =
                MockEngine { request ->
                    urls += request.url
                    respond(
                        content = loadFixture("star_ok.json"),
                        status = HttpStatusCode.OK,
                        headers = headersOf(HttpHeaders.ContentType, "application/json"),
                    )
                }
            val api = NavidromeFeedbackApi(HttpClientFactory.create(engine), signer)

            assertIs<AppResult.Success<Unit>>(api.star(serverConfig, "secret", StarItemType.TRACK, "tr-9"))
            assertIs<AppResult.Success<Unit>>(api.unstar(serverConfig, "secret", StarItemType.ALBUM, "al-4"))

            assertEquals("/rest/star", urls[0].encodedPath)
            assertEquals("tr-9", urls[0].parameters["id"])
            assertNull(urls[0].parameters["albumId"])

            assertEquals("/rest/unstar", urls[1].encodedPath)
            assertEquals("al-4", urls[1].parameters["albumId"])
            assertNull(urls[1].parameters["id"])
        }

    @Test
    fun mapsSubsonic70UnauthorizedAndIoErrorsToTypedDomainErrors() =
        runTest {
            var mode = 0
            val engine =
                MockEngine {
                    when (mode) {
                        0 ->
                            respond(
                                content = """{"subsonic-response":{"status":"failed","error":{"code":70,"message":"Data not found"}}}""",
                                status = HttpStatusCode.OK,
                                headers = headersOf(HttpHeaders.ContentType, "application/json"),
                            )
                        1 ->
                            respond(
                                content = "",
                                status = HttpStatusCode.Unauthorized,
                            )
                        else -> throw IOException("Network dropped")
                    }
                }
            val api = NavidromeFeedbackApi(HttpClientFactory.create(engine), signer)

            mode = 0
            val notFound = assertIs<AppResult.Failure>(api.scrobble(serverConfig, "secret", "tr-missing", true, 1000L))
            val serverError = assertIs<DomainError.ServerError>(notFound.error)
            assertEquals(70, serverError.code)

            mode = 1
            val unauth = assertIs<AppResult.Failure>(api.star(serverConfig, "secret", StarItemType.TRACK, "tr-1"))
            assertEquals(DomainError.Unauthorized, unauth.error)

            mode = 2
            val offline = assertIs<AppResult.Failure>(api.unstar(serverConfig, "secret", StarItemType.TRACK, "tr-1"))
            assertEquals(DomainError.NetworkUnavailable, offline.error)
        }
}
