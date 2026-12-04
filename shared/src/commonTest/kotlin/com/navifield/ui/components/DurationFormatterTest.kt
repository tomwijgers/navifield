package com.navifield.ui.components

import kotlin.test.Test
import kotlin.test.assertEquals

class DurationFormatterTest {
    @Test
    fun formatDurationSecHandlesZeroNegativeMinutesAndHours() {
        assertEquals("0:00", formatDurationSec(0))
        assertEquals("0:00", formatDurationSec(-12))
        assertEquals("3:45", formatDurationSec(225))
        assertEquals("1:02:09", formatDurationSec(3729))
    }

    @Test
    fun formatDurationMsHandlesZeroNegativeSubMinuteAndHours() {
        assertEquals("0:00", formatDurationMs(0L))
        assertEquals("0:00", formatDurationMs(-5_000L))
        assertEquals("0:42", formatDurationMs(42_900L))
        assertEquals("3:45", formatDurationMs(225_000L))
        assertEquals("1:02:09", formatDurationMs(3_729_000L))
    }
}
