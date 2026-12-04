package com.navifield.domain.model

enum class AudioCodec(val apiValue: String) {
    RAW("raw"),
    OPUS("opus"),
    MP3("mp3"),
    AAC("aac"),
}

enum class RepeatMode {
    OFF,
    ALL,
    ONE,
}

enum class StorageTier {
    PERMANENT,
    LOOKAHEAD,
}

data class StreamQualityConfig(
    val mode: Mode,
    val codec: AudioCodec = AudioCodec.OPUS,
    val maxBitrateKbps: Int = 192,
) {
    enum class Mode {
        ORIGINAL_RAW,
        TRANSCODED,
    }
}
