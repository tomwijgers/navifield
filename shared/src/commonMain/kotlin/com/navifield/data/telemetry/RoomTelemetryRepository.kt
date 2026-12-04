package com.navifield.data.telemetry

import com.navifield.data.local.dao.TelemetryDao
import com.navifield.data.local.entity.ContainerRecencyEntity
import com.navifield.data.local.mapper.toDomain
import com.navifield.domain.model.QuickResumeItem
import com.navifield.domain.model.QuickResumeType
import com.navifield.domain.model.Track
import com.navifield.domain.model.TrackTelemetry
import com.navifield.domain.repository.TelemetryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.datetime.Instant

class RoomTelemetryRepository(
    private val telemetryDao: TelemetryDao,
) : TelemetryRepository {
    override suspend fun recordPlayStarted(
        trackId: String,
        timestamp: Instant,
    ) {
        telemetryDao.incrementPlayStarted(trackId, timestamp.toEpochMilliseconds())
    }

    override suspend fun recordTrackCompleted(
        trackId: String,
        timestamp: Instant,
    ) {
        telemetryDao.incrementTrackCompleted(trackId, timestamp.toEpochMilliseconds())
    }

    override suspend fun recordEarlySkip(
        trackId: String,
        elapsedMs: Long,
    ) {
        telemetryDao.incrementEarlySkip(trackId)
    }

    override suspend fun recordContainerPlayed(
        containerId: String,
        type: QuickResumeType,
        timestamp: Instant,
    ) {
        telemetryDao.upsertContainerRecency(
            ContainerRecencyEntity(
                containerId = containerId,
                containerType = type.name,
                lastPlayedAtMs = timestamp.toEpochMilliseconds(),
            ),
        )
    }

    override suspend fun getAllTelemetry(): List<TrackTelemetry> =
        telemetryDao.getAllTelemetry().map { entity ->
            TrackTelemetry(
                trackId = entity.trackId,
                playCount = entity.playCount,
                completedPlayCount = entity.completedPlayCount,
                skipCount = entity.skipCount,
                lastPlayedAt = entity.lastPlayedAtMs?.let { Instant.fromEpochMilliseconds(it) },
            )
        }

    override fun observeMostPlayed(limit: Int): Flow<List<Track>> =
        telemetryDao.observeMostPlayed(limit).map { entities -> entities.map { it.toDomain() } }

    override fun observeRecentlyPlayed(limit: Int): Flow<List<Track>> =
        telemetryDao.observeRecentlyPlayed(limit).map { entities -> entities.map { it.toDomain() } }

    override fun observeQuickResume(limit: Int): Flow<List<QuickResumeItem>> =
        telemetryDao.observeQuickResume(limit).map { rows ->
            rows.mapNotNull { row ->
                val type = QuickResumeType.entries.firstOrNull { it.name == row.type } ?: return@mapNotNull null
                QuickResumeItem(
                    id = row.id,
                    type = type,
                    title = row.title,
                    coverArtId = row.coverArtId,
                    lastPlayedAt = Instant.fromEpochMilliseconds(row.lastPlayedAtMs),
                )
            }
        }

    override suspend fun clearAll() {
        telemetryDao.clearAll()
    }
}
