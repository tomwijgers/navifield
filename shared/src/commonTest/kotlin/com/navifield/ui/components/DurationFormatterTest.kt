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
}
