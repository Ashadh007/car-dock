package com.cardock

import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException

/**
 * Asks YouTube what a video actually is, through oEmbed.
 *
 * Keyless and public, which is the whole reason this route exists: the dock can
 * turn a shared YouTube link into a song title without anyone registering an
 * app or signing in.
 */
object MusicLookup {

    fun youtube(client: OkHttpClient, videoId: String): MusicParser.Found? {
        val url = "https://www.youtube.com/oembed" +
            "?url=https://www.youtube.com/watch%3Fv%3D$videoId&format=json"

        return try {
            client.newCall(Request.Builder().url(url).build()).execute().use { response ->
                val found = MusicParser.oembed(response.body?.string())
                Log.i(TAG, "youtube lookup http=${response.code} resolved=${found != null}")
                found
            }
        } catch (offline: IOException) {
            Log.w(TAG, "youtube lookup failed", offline)
            null
        }
    }

    private const val TAG = "CarDock"
}
