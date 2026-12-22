package com.cardock

import android.content.Context
import android.content.Intent
import android.view.KeyEvent

/**
 * Wakes Spotify without putting it on screen, so Spotify Connect from the phone
 * has something to find while Google Maps keeps the top of the split screen.
 *
 * An explicit media-button broadcast starts the app's process and makes it
 * publish a media session; launching its activity would steal the window, which
 * is the one thing the dock must never do.
 */
object SpotifyWake {

    private const val SPOTIFY = "com.spotify.music"

    fun wake(context: Context): Boolean {
        if (context.packageManager.getLaunchIntentForPackage(SPOTIFY) == null) return false

        send(context, KeyEvent.ACTION_DOWN)
        send(context, KeyEvent.ACTION_UP)
        return true
    }

    private fun send(context: Context, action: Int) {
        val intent = Intent(Intent.ACTION_MEDIA_BUTTON).apply {
            setPackage(SPOTIFY)
            // Spotify may have been swiped away; without this the broadcast is dropped.
            addFlags(Intent.FLAG_INCLUDE_STOPPED_PACKAGES)
            putExtra(Intent.EXTRA_KEY_EVENT, KeyEvent(action, KeyEvent.KEYCODE_MEDIA_PLAY))
        }
        context.sendBroadcast(intent)
    }
}
