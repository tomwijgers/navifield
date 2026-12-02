package com.navifield.domain.model

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertSame

class AppResultTest {
    @Test
    fun allEightDomainErrorVariantsCarryExpectedData() {
        val errors: List<DomainError> = listOf(
            DomainError.NetworkUnavailable,
            DomainError.TlsError("Untrusted certificate"),
            DomainError.Unauthorized,
            DomainError.InvalidUrl("not-a-url"),
            DomainError.InsufficientStorage(requiredBytes = 200L, availableBytes = 100L),
            DomainError.VerificationFailed(trackId = "track-1", reason = "size mismatch"),
            DomainError.ServerError(code = 70, message = "Data not found"),
            DomainError.AiUnavailable("Missing key"),
        )

        assertEquals(8, errors.size)
        assertEquals("Untrusted certificate", (errors[1] as DomainError.TlsError).message)
        assertEquals("not-a-url", (errors[3] as DomainError.InvalidUrl).rawUrl)
        val storage = errors[4] as DomainError.InsufficientStorage
        assertEquals(200L, storage.requiredBytes)
        assertEquals(100L, storage.availableBytes)
        val verification = errors[5] as DomainError.VerificationFailed
        assertEquals("track-1", verification.trackId)
        assertEquals("size mismatch", verification.reason)
        val server = errors[6] as DomainError.ServerError
        assertEquals(70, server.code)
        assertEquals("Data not found", server.message)
        assertEquals("Missing key", (errors[7] as DomainError.AiUnavailable).reason)
    }

    @Test
    fun successCombinatorsTransformValueAndHaveNoError() {
        val result: AppResult<Int> = AppResult.Success(21)

        assertEquals(21, result.getOrNull())
        assertNull(result.errorOrNull())
        assertEquals(AppResult.Success(42), result.map { it * 2 })
        assertEquals(AppResult.Success("21"), result.flatMap { AppResult.Success(it.toString()) })
        assertEquals("ok:21", result.fold(onSuccess = { "ok:$it" }, onFailure = { "err" }))
    }

    @Test
    fun failureCombinatorsShortCircuitAndPreserveOriginalError() {
        val error = DomainError.TlsError("Handshake failed")
        val result: AppResult<Int> = AppResult.Failure(error)
        var mapCalled = false
        var flatMapCalled = false

        assertNull(result.getOrNull())
        assertSame(error, result.errorOrNull())

        val mapped = result.map {
            mapCalled = true
            it * 2
        }
        val flatMapped = result.flatMap {
            flatMapCalled = true
            AppResult.Success(it.toString())
        }

        assertEquals(false, mapCalled)
        assertEquals(false, flatMapCalled)
        assertSame(error, mapped.errorOrNull())
        assertSame(error, flatMapped.errorOrNull())
        assertEquals(
            "err:Handshake failed",
            result.fold(onSuccess = { "ok" }, onFailure = { "err:${(it as DomainError.TlsError).message}" }),
        )
    }

    @Test
    fun themeModeDefinesDarkLightAndSystem() {
        assertEquals(
            listOf(ThemeMode.DARK, ThemeMode.LIGHT, ThemeMode.SYSTEM),
            ThemeMode.entries,
        )
    }
}
