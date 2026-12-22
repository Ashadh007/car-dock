package com.cardock

/** The conditions the dock draws an icon for. */
enum class Sky { CLEAR, PARTLY, CLOUDY, FOG, DRIZZLE, RAIN, SNOW, STORM, UNKNOWN }

/**
 * WMO weather interpretation codes, as Open-Meteo reports them, folded down to
 * the handful of pictures worth drawing at 26dp in a moving car.
 *
 * https://open-meteo.com/en/docs — code table under "WMO Weather interpretation".
 */
object WeatherCode {

    fun sky(code: Int?): Sky = when (code) {
        null -> Sky.UNKNOWN
        0 -> Sky.CLEAR
        1, 2 -> Sky.PARTLY
        3 -> Sky.CLOUDY
        45, 48 -> Sky.FOG
        51, 53, 55, 56, 57 -> Sky.DRIZZLE
        61, 63, 65, 66, 67, 80, 81, 82 -> Sky.RAIN
        71, 73, 75, 77, 85, 86 -> Sky.SNOW
        95, 96, 99 -> Sky.STORM
        else -> Sky.UNKNOWN
    }
}
