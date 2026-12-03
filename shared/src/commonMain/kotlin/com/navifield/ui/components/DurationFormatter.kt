package com.navifield.ui.components

/**
 * Formats a non-negative duration in seconds as `m:ss` or `h:mm:ss` for tabular monospace display.
 */
fun formatDurationSec(seconds: Int): String {
    val safeSeconds = seconds.coerceAtLeast(0)
    val hours = safeSeconds / 3600
    val minutes = (safeSeconds % 3600) / 60
    val remainingSeconds = safeSeconds % 60
    val secPadded = remainingSeconds.toString().padStart(2, '0')
    return if (hours > 0) {
        val minPadded = minutes.toString().padStart(2, '0')
        "$hours:$minPadded:$secPadded"
    } else {
        "$minutes:$secPadded"
    }
}

/**
 * Formats a non-negative duration in milliseconds as `m:ss` or `h:mm:ss` for tabular monospace display.
 */
fun formatDurationMs(ms: Long): String {
    val safeSeconds = (ms.coerceAtLeast(0L) / 1_000L).toInt()
    return formatDurationSec(safeSeconds)
}
