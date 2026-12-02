package com.navifield.domain.repository

import com.navifield.domain.model.NetworkTransport
import kotlinx.coroutines.flow.Flow

interface ConnectivityObserver {
    fun observeIsOnline(): Flow<Boolean>

    suspend fun isCurrentlyOnline(): Boolean

    fun observeTransport(): Flow<NetworkTransport>

    suspend fun currentTransport(): NetworkTransport
}
