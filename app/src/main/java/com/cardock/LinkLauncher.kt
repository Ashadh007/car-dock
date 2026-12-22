package com.cardock

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.util.Log

/**
 * Starts playback by handing a URI to Spotify.
 *
 * This is deliberately not the MediaController route. Spotify advertises
 * ACTION_PLAY_FROM_URI and ACTION_PLAY_FROM_SEARCH but silently discards both
 * from a third-party controller — verified on this tablet on 2026-12-21, where
 * the session stayed paused at the same position after each call. An Intent is
 * the only thing it acts on.
 *
 * The cost is that Spotify's window comes to the front. Because its task is
 * already in the split-screen stack it takes the dock's pane rather than the
 * whole screen, and MainActivity brings the dock back a couple of seconds
 * later; playback is unaffected by that.
 */
object LinkLauncher {

    fun play(context: Context, uri: String): Boolean {
        val intent = Intent(Intent.ACTION_VIEW, Uri.parse(uri)).apply {
            setPackage(PayloadRouter.Player.SPOTIFY.packageName)
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }

        return try {
            context.startActivity(intent)
            Log.i(TAG, "handed link to Spotify")
            true
        } catch (missing: ActivityNotFoundException) {
            Log.w(TAG, "Spotify cannot open that link", missing)
            false
        }
    }

    private const val TAG = "CarDock"
}
