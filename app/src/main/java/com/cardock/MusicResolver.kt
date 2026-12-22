package com.cardock

import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.OkHttpClient
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit

/**
 * Turns a YouTube link into a Spotify track, off the main thread.
 *
 * Two keyless-plus-one hops: YouTube's oEmbed says what the video is, the title
 * is cleaned into a search, and Spotify's catalogue is asked for the single best
 * match. The result is a track URI the dock can hand straight to Spotify, which
 * then builds its own continuation queue off it.
 */
class MusicResolver(prefs: Prefs) {

    sealed class Outcome {
        /** Found it: a URI ready to play, and the query that found it. */
        data class Track(val uri: String, val query: String) : Outcome()

        /** No Spotify app credentials saved, so the search cannot be made. */
        data object NoCredentials : Outcome()

        /** The lookup or the search came back empty. */
        data object NotFound : Outcome()
    }

    private val client = OkHttpClient.Builder()
        .connectTimeout(TIMEOUT_S, TimeUnit.SECONDS)
        .readTimeout(TIMEOUT_S, TimeUnit.SECONDS)
        .build()

    private val search = SpotifySearch(prefs)
    private val worker = Executors.newSingleThreadExecutor()
    private val main = Handler(Looper.getMainLooper())

    fun resolve(videoId: String, done: (Outcome) -> Unit) {
        worker.execute {
            val outcome = work(videoId)
            main.post { done(outcome) }
        }
    }

    fun stop() = worker.shutdownNow()

    private fun work(videoId: String): Outcome {
        if (!search.isConfigured()) return Outcome.NoCredentials

        val found = MusicLookup.youtube(client, videoId) ?: return Outcome.NotFound
        val query = MusicQuery.forTrack(found.title, found.author)
        if (query.isBlank()) return Outcome.NotFound

        Log.i(TAG, "searching Spotify for: $query")
        val id = search.trackId(client, query) ?: return Outcome.NotFound
        return Outcome.Track(SpotifyUri.of("track", id), query)
    }

    private companion object {
        const val TAG = "CarDock"
        const val TIMEOUT_S = 10L
    }
}
