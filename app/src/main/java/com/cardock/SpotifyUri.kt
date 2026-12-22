package com.cardock

/**
 * Builds the `spotify:` URI that an ACTION_VIEW Intent actually starts playing.
 *
 * A bare container URI only *opens* the page. Verified on the tablet on
 * 2026-12-21: `spotify:playlist:37i9dQZF1DXcBWIGoYBM5M` left Spotify with no
 * media session at all, while the same id with a `:play` suffix came back
 * `state=3` and playing. Single tracks already start on their own, so they are
 * left alone rather than given a suffix that was never needed.
 */
object SpotifyUri {

    /** Types whose URI opens a page rather than starting playback. */
    private val CONTAINERS = setOf("album", "playlist", "artist")

    fun of(type: String, id: String): String {
        val kind = type.lowercase()
        return if (kind in CONTAINERS) "spotify:$kind:$id:play" else "spotify:$kind:$id"
    }
}
