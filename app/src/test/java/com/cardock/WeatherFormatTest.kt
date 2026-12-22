package com.cardock

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherFormatTest {

    @Test
    fun `rounds to a whole degree`() {
        assertEquals("17°", WeatherFormat.temperature(17.3))
        assertEquals("18°", WeatherFormat.temperature(17.6))
    }

    @Test
    fun `keeps the sign below freezing`() {
        assertEquals("-4°", WeatherFormat.temperature(-3.6))
        assertEquals("0°", WeatherFormat.temperature(-0.2))
    }

    @Test
    fun `falls back when there is no reading`() {
        assertEquals(WeatherFormat.UNKNOWN, WeatherFormat.temperature(null))
        assertEquals(WeatherFormat.UNKNOWN, WeatherFormat.temperature(Double.NaN))
        assertEquals(WeatherFormat.UNKNOWN, WeatherFormat.temperature(Double.POSITIVE_INFINITY))
    }

    @Test
    fun `coordinates are rounded to about a kilometre`() {
        assertEquals("26.28", WeatherFormat.coordinate(26.2794456))
        assertEquals("-50.21", WeatherFormat.coordinate(-50.2083))
    }

    @Test
    fun `coordinates do not pick up a locale decimal comma`() {
        val original = java.util.Locale.getDefault()
        try {
            java.util.Locale.setDefault(java.util.Locale.GERMANY)
            assertEquals("26.28", WeatherFormat.coordinate(26.2794456))
        } finally {
            java.util.Locale.setDefault(original)
        }
    }
}
