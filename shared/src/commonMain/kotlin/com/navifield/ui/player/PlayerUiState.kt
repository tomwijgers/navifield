package com.navifield.ui.player

import com.navifield.domain.model.PlaybackStatus
import com.navifield.domain.model.RepeatMode
import com.navifield.domain.model.Track
import com.navifield.ui.navigation.VerificationBadgeState

data class PlayerUiState(
    val currentTrack: Track? = null,
    val status: PlaybackStatus = PlaybackStatus.Idle,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val qualityLabel: String? = null,
    val shuffleEnabled: Boolean = false,
    val repeatMode: RepeatMode = RepeatMode.OFF,
    val verificationBadgeState: VerificationBadgeState = VerificationBadgeState.NONE,
    val isFavorite: Boolean = false,
)
