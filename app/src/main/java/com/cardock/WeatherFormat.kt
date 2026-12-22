package com.cardock

import java.util.Locale
import kotlin.math.roundToInt

/** Pure formatting for the dock's top row, so it can be tested on the JVM. */
object WeatherFormat {

    /** Shown whenever there is no usable reading: no permission, no fix, no network. */
    const val UNKNOWN = "—"

    fun temperature(celsius: Double?): String {
        if (celsius == null || celsius.isNaN() || celsius.isInfinite()) return UNKNOWN
        return "${celsius.roundToInt()}°"
    }

    /**
     * Two decimal places is about a kilometre. The forecast grid is coarser than
     * that, so there is nothing to gain by sending a sharper position.
     */
    fun coordinate(value: Double): String = String.format(Locale.US, "%.2f", value)
}
