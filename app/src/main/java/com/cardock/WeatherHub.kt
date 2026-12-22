package com.cardock

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationManager
import android.os.Handler
import android.os.Looper
import android.util.Log
import androidx.core.content.ContextCompat
import okhttp3.Call
import okhttp3.Callback
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import java.io.IOException
import java.util.concurrent.TimeUnit

/**
 * The temperature for the dock's top row.
 *
 * Position comes from whatever fix the system already holds rather than from a
 * fresh request: Maps is normally running beside the dock, so there is a recent
 * one going spare and no GPS wake to pay for. Coordinates are rounded before
 * they leave the tablet and are never logged.
 */
class WeatherHub(
    private val context: Context,
    private val onReading: (WeatherParser.Reading?) -> Unit
) {

    private val handler = Handler(Looper.getMainLooper())
    private val refresh = Runnable { if (running) fetch() }

    private var client: OkHttpClient? = null
    private var running = false

    /** Bumped on every fetch and on stop, so a late response cannot overwrite a newer one. */
    @Volatile
    private var generation = 0

    fun hasPermission(): Boolean = ContextCompat.checkSelfPermission(
        context,
        Manifest.permission.ACCESS_COARSE_LOCATION
    ) == PackageManager.PERMISSION_GRANTED

    fun start() {
        if (running) return
        running = true
        fetch()
    }

    fun stop() {
        running = false
        generation += 1
        handler.removeCallbacks(refresh)
    }

    private fun fetch() {
        if (!hasPermission()) {
            report(null, "no location permission")
            return
        }

        val fix = lastKnownFix()
        if (fix == null) {
            report(null, "no location fix available yet")
            return
        }

        val stream = ++generation
        val http = client ?: OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
            .also { client = it }

        val url = "https://api.open-meteo.com/v1/forecast" +
            "?latitude=${WeatherFormat.coordinate(fix.latitude)}" +
            "&longitude=${WeatherFormat.coordinate(fix.longitude)}" +
            "&current=temperature_2m,weather_code,is_day"

        http.newCall(Request.Builder().url(url).build()).enqueue(object : Callback {

            override fun onFailure(call: Call, e: IOException) {
                Log.w(TAG, "weather request failed", e)
                publish(stream, null)
            }

            override fun onResponse(call: Call, response: Response) {
                val body = response.use { it.body?.string() }
                val reading = WeatherParser.read(body)
                Log.i(TAG, "weather ${reading?.sky?.name ?: "response unusable"}")
                publish(stream, reading)
            }
        })
    }

    /** Hands a reading to the UI and queues the next refresh, both on the main thread. */
    private fun publish(stream: Int, reading: WeatherParser.Reading?) {
        handler.post {
            if (!running || stream != generation) return@post
            onReading(reading)
            schedule()
        }
    }

    private fun report(reading: WeatherParser.Reading?, reason: String) {
        Log.i(TAG, "weather skipped: $reason")
        onReading(reading)
        schedule()
    }

    private fun schedule() {
        handler.removeCallbacks(refresh)
        handler.postDelayed(refresh, REFRESH_MS)
    }

    private fun lastKnownFix(): Location? {
        val manager = context.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return null

        var best: Location? = null
        for (provider in PROVIDERS) {
            val fix = try {
                manager.getLastKnownLocation(provider)
            } catch (denied: SecurityException) {
                null
            } catch (absent: IllegalArgumentException) {
                null // provider not present on this device
            } ?: continue

            val chosen = best
            if (chosen == null || fix.time > chosen.time) best = fix
        }
        return best
    }

    private companion object {
        const val TAG = "CarDock"
        const val REFRESH_MS = 15 * 60 * 1000L
        val PROVIDERS = listOf(
            LocationManager.PASSIVE_PROVIDER,
            LocationManager.NETWORK_PROVIDER,
            LocationManager.GPS_PROVIDER
        )
    }
}
