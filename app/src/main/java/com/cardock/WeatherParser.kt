package com.cardock

import org.json.JSONException
import org.json.JSONObject

/**
 * Pulls the current conditions out of an Open-Meteo forecast response:
 * {"current":{"time":"…","temperature_2m":17.3,"weather_code":61,"is_day":1}}
 *
 * Anything unexpected is a null rather than a crash — this runs on whatever a
 * phone hotspot hands back, including captive-portal HTML.
 */
object WeatherParser {

    data class Reading(
        val celsius: Double?,
        val sky: Sky,
        val day: Boolean
    )

    fun read(body: String?): Reading? {
        if (body.isNullOrBlank()) return null

        val current = try {
            JSONObject(body).optJSONObject("current")
        } catch (malformed: JSONException) {
            null
        } ?: return null

        return Reading(
            celsius = temperature(current),
            sky = WeatherCode.sky(code(current)),
            // Absent is_day is treated as daytime: a sun reads better than a
            // moon when we simply do not know.
            day = current.optInt(FIELD_DAY, 1) != 0
        )
    }

    /** Kept for the temperature-only path and for callers that need just the number. */
    fun temperatureC(body: String?): Double? = read(body)?.celsius

    private fun temperature(current: JSONObject): Double? {
        if (!current.has(FIELD_TEMPERATURE)) return null
        val celsius = current.optDouble(FIELD_TEMPERATURE, Double.NaN)
        return if (celsius.isNaN()) null else celsius
    }

    private fun code(current: JSONObject): Int? {
        if (!current.has(FIELD_CODE)) return null
        val code = current.optInt(FIELD_CODE, Int.MIN_VALUE)
        return if (code == Int.MIN_VALUE) null else code
    }

    private const val FIELD_TEMPERATURE = "temperature_2m"
    private const val FIELD_CODE = "weather_code"
    private const val FIELD_DAY = "is_day"
}
