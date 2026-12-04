package com.navifield.domain.repository

import com.navifield.domain.model.QuickResumeItem
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.Track
import com.navifield.domain.model.TrackTelemetry
import kotlinx.coroutines.flow.Flow
import kotlinx.datetime.Instant

interface TelemetryRepository {
    suspend fun recordPlayStarted(
        trackId: String,
        timestamp: Instant,
    )

    suspend fun recordTrackCompleted(
        trackId: String,
        timestamp: Instant,
    )

    suspend fun recordEarlySkip(
        trackId: String,
        elapsedMs: Long,
    )

    suspend fun recordContainerPlayed(
        containerId: String,
        type: QuickResumeType,
        timestamp: Instant,
    )

    suspend fun getAllTelemetry(): List<TrackTelemetry>

    fun observeMostPlayed(limit: Int = 20): Flow<List<Track>>

    fun observeRecentlyPlayed(limit: Int = 20): Flow<List<Track>>

    fun observeQuickResume(limit: Int = 6): Flow<List<QuickResumeItem>>

    suspend fun clearAll()
}
