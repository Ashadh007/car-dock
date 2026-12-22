package com.cardock

import org.junit.Assert.assertEquals
import org.junit.Test

class WeatherCodeTest {

    @Test
    fun `maps the WMO groups the dock draws`() {
        assertEquals(Sky.CLEAR, WeatherCode.sky(0))
        assertEquals(Sky.PARTLY, WeatherCode.sky(2))
        assertEquals(Sky.CLOUDY, WeatherCode.sky(3))
        assertEquals(Sky.FOG, WeatherCode.sky(45))
        assertEquals(Sky.DRIZZLE, WeatherCode.sky(53))
        assertEquals(Sky.RAIN, WeatherCode.sky(61))
        assertEquals(Sky.RAIN, WeatherCode.sky(82))
        assertEquals(Sky.SNOW, WeatherCode.sky(75))
        assertEquals(Sky.STORM, WeatherCode.sky(95))
    }

    @Test
    fun `unknown and absent codes fall back`() {
        assertEquals(Sky.UNKNOWN, WeatherCode.sky(null))
        assertEquals(Sky.UNKNOWN, WeatherCode.sky(7))
        assertEquals(Sky.UNKNOWN, WeatherCode.sky(-1))
    }

    @Test
    fun `reads conditions and daylight out of a live response shape`() {
        val body = """
            {"current":{"time":"2026-12-21T15:30","temperature_2m":7.8,
             "weather_code":61,"is_day":1}}
        """.trimIndent()
        val reading = WeatherParser.read(body)!!
        assertEquals(7.8, reading.celsius!!, 0.001)
        assertEquals(Sky.RAIN, reading.sky)
        assertEquals(true, reading.day)
    }

    @Test
    fun `night is read from is_day zero`() {
        val reading = WeatherParser.read("""{"current":{"temperature_2m":12.0,"weather_code":0,"is_day":0}}""")!!
        assertEquals(Sky.CLEAR, reading.sky)
        assertEquals(false, reading.day)
    }

    @Test
    fun `a missing is_day is treated as daytime`() {
        val reading = WeatherParser.read("""{"current":{"temperature_2m":12.0,"weather_code":0}}""")!!
        assertEquals(true, reading.day)
    }
}
