package com.cardock

import org.junit.Assert.assertEquals
import org.junit.Test

class PlaybackFormatTest {

    @Test
    fun formatsUnderAnHour() {
        assertEquals("0:00", PlaybackFormat.formatTime(0))
        assertEquals("0:07", PlaybackFormat.formatTime(7_400))
        assertEquals("1:12", PlaybackFormat.formatTime(72_000))
        assertEquals("3:48", PlaybackFormat.formatTime(228_000))
    }

    @Test
    fun formatsPastAnHour() {
        assertEquals("1:00:00", PlaybackFormat.formatTime(3_600_000))
        assertEquals("2:05:09", PlaybackFormat.formatTime(7_509_000))
    }

    @Test
    fun clampsNegativeAndUnknown() {
        assertEquals("0:00", PlaybackFormat.formatTime(-1))
        assertEquals("0:00", PlaybackFormat.formatTime(Long.MIN_VALUE))
    }
}
