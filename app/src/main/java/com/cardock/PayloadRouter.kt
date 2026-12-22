package com.cardock

/**
 * Decides what an incoming ntfy message is for. One topic carries map
 * destinations and music links, so this runs before anything else touches it.
 *
 * Everything musical ends up in Spotify. A YouTube link is not handed to
 * YouTube Music, because launching that app dismisses split screen outright —
 * measured on the tablet on 2026-12-21, and not fixable from inside the dock.
 * It is resolved to a song title and searched for in Spotify instead, which
 * keeps the player in its own pane and the map on screen.
 *
 * Pure, so the whole decision table is unit-testable.
 */
object PayloadRouter {

    /**
     * Players the dock will follow and control. Only Spotify is ever launched;
     * YouTube Music is here so that if the user starts it themselves, the dock
     * still shows and drives it.
     */
    enum class Player(val packageName: String, val label: String) {
        SPOTIFY("com.spotify.music", "Spotify"),
        YOUTUBE_MUSIC("com.google.android.apps.youtube.music", "YT Music")
    }

    sealed class Route {
        /** Blank, a keepalive, or nothing we can act on. */
        data object None : Route()

        /** A Spotify URI ready to hand over; it starts playing on arrival. */
        data class Play(val uri: String) : Route()

        /** A YouTube video to resolve to a title, then search for in Spotify. */
        data class Lookup(val videoId: String) : Route()

        /** A music link from a service the dock deliberately does not handle. */
        data class Unsupported(val service: String) : Route()

        /** Anything else stays a map destination, exactly as before. */
        data class Navigate(val destination: String) : Route()
    }

    private val URL_TOKEN = Regex(
        "(?:https?://|www\\.)[^\\s\\]\\)<>\"]+" +
            "|(?:music\\.youtube\\.com|m\\.youtube\\.com|youtube\\.com|youtu\\.be" +
            "|open\\.spotify\\.com|music\\.apple\\.com|music\\.amazon\\.[a-z.]+)" +
            "/[^\\s\\]\\)<>\"]*",
        RegexOption.IGNORE_CASE
    )

    /**
     * `station/` is Spotify's radio form. The dock plays what the station is
     * built from; Spotify then grows its own queue off it, which is what the
     * radio would have done anyway.
     */
    private val SPOTIFY_URL = Regex(
        "spotify\\.com/(?:intl-[a-z-]+/)?(?:station/)?(track|album|playlist|artist)/([A-Za-z0-9]+)",
        RegexOption.IGNORE_CASE
    )

    private val SPOTIFY_URI = Regex(
        "spotify:(?:station:)?(track|album|playlist|artist):([A-Za-z0-9]+)",
        RegexOption.IGNORE_CASE
    )

    /** Eleven characters of id, as every YouTube watch URL carries it. */
    private val YOUTUBE_ID = Regex(
        "(?:youtu\\.be/|[?&]v=|/embed/|/shorts/)([A-Za-z0-9_-]{11})",
        RegexOption.IGNORE_CASE
    )

    fun route(raw: String?): Route {
        val message = raw?.trim().orEmpty()
        if (message.isEmpty() || message.equals("triggered", ignoreCase = true)) return Route.None

        // Spotify first, and against the whole message: its links carry the id
        // outright, with or without a scheme.
        SPOTIFY_URI.find(message)?.let { return spotify(it) }
        SPOTIFY_URL.find(message)?.let { return spotify(it) }

        val url = URL_TOKEN.find(message)?.value?.let {
            if (it.startsWith("http://", true) || it.startsWith("https://", true)) it
            else "https://$it"
        }

        if (url != null) {
            when (hostKind(url)) {
                Host.YOUTUBE -> {
                    val id = YOUTUBE_ID.find(url)?.groupValues?.get(1)
                        ?: return Route.Unsupported("YouTube")
                    return Route.Lookup(id)
                }

                Host.APPLE -> return Route.Unsupported("Apple Music")
                Host.AMAZON -> return Route.Unsupported("Amazon Music")
                null -> Unit
            }
        }

        val destination = DestinationParser.parse(message) ?: return Route.None
        return Route.Navigate(destination)
    }

    private fun spotify(match: MatchResult) =
        Route.Play(SpotifyUri.of(match.groupValues[1], match.groupValues[2]))

    private enum class Host { YOUTUBE, APPLE, AMAZON }

    private fun hostKind(url: String): Host? {
        val host = hostOf(url) ?: return null
        return when {
            host == "music.youtube.com" || host == "youtu.be" ||
                host.removePrefix("www.").removePrefix("m.") == "youtube.com" -> Host.YOUTUBE
            host == "music.apple.com" -> Host.APPLE
            host.startsWith("music.amazon.") -> Host.AMAZON
            else -> null
        }
    }

    private fun hostOf(url: String): String? {
        val afterScheme = url.substringAfter("://", url)
        val host = afterScheme.substringBefore('/').substringBefore('?').substringBefore('#')
        return host.substringBefore(':').lowercase().takeIf { it.isNotEmpty() }
    }
}
