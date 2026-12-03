package com.navifield.domain.model

sealed interface ResolvedMediaSource {
    data class LocalFile(
        val filePath: String,
        val tier: StorageTier,
        val qualityLabel: String,
    ) : ResolvedMediaSource

    data class RemoteStream(
        val url: String,
        val qualityLabel: String,
    ) : ResolvedMediaSource

    data class Error(val error: DomainError) : ResolvedMediaSource

    data object UnavailableOffline : ResolvedMediaSource
}
