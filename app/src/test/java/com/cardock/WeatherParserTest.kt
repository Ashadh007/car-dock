package com.cardock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class WeatherParserTest {

    @Test
    fun `reads the current temperature`() {
        val body = """
            {"latitude":26.25,"longitude":50.25,"timezone":"GMT",
             "current_units":{"temperature_2m":"°C"},
             "current":{"time":"2026-12-21T15:00","interval":900,"temperature_2m":17.3}}
        """.trimIndent()
        assertEquals(17.3, WeatherParser.temperatureC(body)!!, 0.001)
    }

    @Test
    fun `reads a negative temperature`() {
        val body = """{"current":{"temperature_2m":-4.2}}"""
        assertEquals(-4.2, WeatherParser.temperatureC(body)!!, 0.001)
    }

    @Test
    fun `returns null when the current block is missing`() {
        assertNull(WeatherParser.temperatureC("""{"latitude":26.25}"""))
    }

    @Test
    fun `returns null when the field is missing`() {
        assertNull(WeatherParser.temperatureC("""{"current":{"time":"2026-12-21T15:00"}}"""))
    }

    @Test
    fun `survives a captive portal serving html`() {
        assertNull(WeatherParser.temperatureC("<html><body>Sign in to continue</body></html>"))
    }

    @Test
    fun `survives an empty or absent body`() {
        assertNull(WeatherParser.temperatureC(null))
        assertNull(WeatherParser.temperatureC(""))
        assertNull(WeatherParser.temperatureC("   "))
    }

    @Test
    fun `returns null when the value is not a number`() {
        assertNull(WeatherParser.temperatureC("""{"current":{"temperature_2m":"warm"}}"""))
    }
}
