package com.cardock

import android.os.SystemClock
import android.util.Log
import okhttp3.FormBody
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.IOException
import java.net.URLEncoder
import java.util.Base64

/**
 * Finds the one Spotify track that matches a search, so a link from another
 * service can be played as a Spotify track rather than offered as a list.
 *
 * This is the piece that cannot be keyless. There is no public endpoint that
 * turns a song title into a Spotify id, so the dock uses the official Web API
 * under the client-credentials flow — an app id and secret, no user login, no
 * Premium requirement, and `/v1/search` is one of the endpoints that flow is
 * explicitly allowed to call.
 *
 * The id and secret are the user's, held only in SharedPreferences alongside
 * the ntfy topic. Neither they nor the bearer token are ever logged.
 */
class SpotifySearch(private val prefs: Prefs) {

    private var token: String? = null
    private var tokenExpiresAt = 0L

    /** True once both halves of the credential are present. */
    fun isConfigured(): Boolean = prefs.spotifyClientId != null && prefs.spotifyClientSecret != null

    /**
     * The first track id for this query, or null if the search found nothing,
     * the credentials are missing or wrong, or the network is down.
     */
    fun trackId(client: OkHttpClient, query: String): String? {
        val bearer = token(client) ?: return null
        val encoded = URLEncoder.encode(query, "UTF-8")
        val url = "https://api.spotify.com/v1/search?q=$encoded&type=track&limit=1"

        return try {
            val request = Request.Builder()
                .url(url)
                .header("Authorization", "Bearer $bearer")
                .build()

            client.newCall(request).execute().use { response ->
                if (response.code == 401) {
                    // Token went stale early; drop it so the next try re-fetches.
                    token = null
                    tokenExpiresAt = 0L
                }
                val id = MusicParser.firstTrackId(response.body?.string())
                Log.i(TAG, "spotify search http=${response.code} matched=${id != null}")
                id
            }
        } catch (offline: IOException) {
            Log.w(TAG, "spotify search failed", offline)
            null
        }
    }

    private fun token(client: OkHttpClient): String? {
        val cached = token
        if (cached != null && SystemClock.elapsedRealtime() < tokenExpiresAt) return cached

        val id = prefs.spotifyClientId ?: return null
        val secret = prefs.spotifyClientSecret ?: return null
        val basic = Base64.getEncoder().encodeToString("$id:$secret".toByteArray())

        return try {
            val request = Request.Builder()
                .url("https://accounts.spotify.com/api/token")
                .header("Authorization", "Basic $basic")
                .post(FormBody.Builder().add("grant_type", "client_credentials").build())
                .build()

            client.newCall(request).execute().use { response ->
                val body = response.body?.string()
                val fresh = MusicParser.accessToken(body)
                // Logs whether it worked, never what came back.
                Log.i(TAG, "spotify token http=${response.code} ok=${fresh != null}")

                if (fresh != null) {
                    token = fresh
                    tokenExpiresAt = SystemClock.elapsedRealtime() +
                        (MusicParser.expiresInSeconds(body) - EXPIRY_MARGIN_S) * 1_000L
                }
                fresh
            }
        } catch (offline: IOException) {
            Log.w(TAG, "spotify token failed", offline)
            null
        }
    }

    private companion object {
        const val TAG = "CarDock"

        /** Refresh a minute early rather than racing an expiry mid-drive. */
        const val EXPIRY_MARGIN_S = 60L
    }
}
