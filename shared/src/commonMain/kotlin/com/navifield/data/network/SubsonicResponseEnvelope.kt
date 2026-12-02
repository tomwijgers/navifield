package com.navifield.data.network

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class SubsonicErrorDto(
    val code: Int = 0,
    val message: String = "",
)

@Serializable
data class SubsonicPingPayload(
    val status: String = "",
    val version: String? = null,
    val type: String? = null,
    val serverVersion: String? = null,
    val openSubsonic: Boolean = false,
    val error: SubsonicErrorDto? = null,
)

@Serializable
data class SubsonicPingEnvelope(
    @SerialName("subsonic-response")
    val subsonicResponse: SubsonicPingPayload,
)
