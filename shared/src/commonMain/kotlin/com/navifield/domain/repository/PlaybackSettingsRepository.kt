package com.navifield.domain.repository

import com.navifield.domain.model.StreamQualityConfig
import kotlinx.coroutines.flow.Flow

interface PlaybackSettingsRepository {
    fun observeWifiStreamQuality(): Flow<StreamQualityConfig>

    suspend fun setWifiStreamQuality(config: StreamQualityConfig)

    suspend fun updateWifiStreamQuality(transform: (StreamQualityConfig) -> StreamQualityConfig)

    fun observeCellularStreamQuality(): Flow<StreamQualityConfig>

    suspend fun setCellularStreamQuality(config: StreamQualityConfig)

    suspend fun updateCellularStreamQuality(transform: (StreamQualityConfig) -> StreamQualityConfig)
}
