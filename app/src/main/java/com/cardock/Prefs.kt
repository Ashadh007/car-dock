package com.cardock

import android.content.Context

class Prefs(context: Context) {

    private val store = context.applicationContext
        .getSharedPreferences("car_dock", Context.MODE_PRIVATE)

    var topic: String?
        get() = read(KEY_TOPIC)
        set(value) = write(KEY_TOPIC, value)

    /**
     * Spotify Web API client credentials, used only to turn a song title into a
     * track id. The user's own, from their developer dashboard; they stay on the
     * device and are never logged.
     */
    var spotifyClientId: String?
        get() = read(KEY_CLIENT_ID)
        set(value) = write(KEY_CLIENT_ID, value)

    var spotifyClientSecret: String?
        get() = read(KEY_CLIENT_SECRET)
        set(value) = write(KEY_CLIENT_SECRET, value)

    private fun read(key: String): String? =
        store.getString(key, null)?.trim()?.takeIf { it.isNotEmpty() }

    private fun write(key: String, value: String?) {
        store.edit().putString(key, value?.trim()?.takeIf { it.isNotEmpty() }).apply()
    }

    private companion object {
        const val KEY_TOPIC = "ntfy_topic"
        const val KEY_CLIENT_ID = "spotify_client_id"
        const val KEY_CLIENT_SECRET = "spotify_client_secret"
    }
}
