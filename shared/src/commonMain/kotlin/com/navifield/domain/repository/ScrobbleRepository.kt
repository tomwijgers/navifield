package com.navifield.domain.repository

import com.navifield.domain.model.AppResult
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

interface ScrobbleRepository {
    fun observePendingScrobbleCount(): Flow<Int>

    fun observeScrobblingEnabled(): Flow<Boolean>

    suspend fun setScrobblingEnabled(enabled: Boolean)

    suspend fun submitNowPlaying(trackId: String)

    suspend fun submitCompletedScrobble(
        trackId: String,
        timestamp: Instant,
    )

    suspend fun flushPendingScrobbles(): AppResult<Int>
}
