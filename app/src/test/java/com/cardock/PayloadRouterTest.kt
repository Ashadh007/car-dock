package com.cardock

import com.cardock.PayloadRouter.Player
import com.cardock.PayloadRouter.Route
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PayloadRouterTest {

    private fun route(raw: String?) = PayloadRouter.route(raw)

    @Test
    fun `spotify track link plays that track`() {
        assertEquals(
            Route.Play("spotify:track:4cOdK2wGLETKBW3PvgPWqT"),
            route("https://open.spotify.com/track/4cOdK2wGLETKBW3PvgPWqT?si=abc123")
        )
    }

    @Test
    fun `spotify localised path is handled`() {
        assertEquals(
            Route.Play("spotify:track:1A2b3C4d5E6f7G8h9I0j"),
            route("https://open.spotify.com/intl-de/track/1A2b3C4d5E6f7G8h9I0j")
        )
    }

    @Test
    fun `spotify link without a scheme still plays`() {
        assertEquals(
            Route.Play("spotify:album:1DFixLWuPkv3KT3TnV35m3:play"),
            route("open.spotify.com/album/1DFixLWuPkv3KT3TnV35m3")
        )
    }

    @Test
    fun `a bare spotify uri is passed through`() {
        assertEquals(
            Route.Play("spotify:track:4cOdK2wGLETKBW3PvgPWqT"),
            route("spotify:track:4cOdK2wGLETKBW3PvgPWqT")
        )
    }

    @Test
    fun `a playlist link asks spotify to play rather than just open it`() {
        assertEquals(
            Route.Play("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M:play"),
            route("https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=xyz")
        )
    }

    @Test
    fun `an artist link plays rather than opening the artist page`() {
        assertEquals(
            Route.Play("spotify:artist:0du5cEVh5yTK9QJze8zA0C:play"),
            route("https://open.spotify.com/artist/0du5cEVh5yTK9QJze8zA0C")
        )
    }

    @Test
    fun `a radio station link plays what the station is built from`() {
        assertEquals(
            Route.Play("spotify:playlist:37i9dQZF1DXcBWIGoYBM5M:play"),
            route("https://open.spotify.com/station/playlist/37i9dQZF1DXcBWIGoYBM5M")
        )
        assertEquals(
            Route.Play("spotify:track:4cOdK2wGLETKBW3PvgPWqT"),
            route("spotify:station:track:4cOdK2wGLETKBW3PvgPWqT")
        )
    }

    @Test
    fun `youtube music link becomes a lookup`() {
        assertEquals(
            Route.Lookup("dQw4w9WgXcQ"),
            route("https://music.youtube.com/watch?v=dQw4w9WgXcQ&feature=share")
        )
    }

    @Test
    fun `plain youtube and short links become the same lookup`() {
        val expected = Route.Lookup("dQw4w9WgXcQ")
        assertEquals(expected, route("https://youtu.be/dQw4w9WgXcQ?t=43"))
        assertEquals(expected, route("https://www.youtube.com/watch?v=dQw4w9WgXcQ"))
        assertEquals(expected, route("https://m.youtube.com/watch?v=dQw4w9WgXcQ"))
    }

    @Test
    fun `apple and amazon links are declined by name`() {
        assertEquals(
            Route.Unsupported("Apple Music"),
            route("https://music.apple.com/us/album/better-together/1440857781?i=1440857786")
        )
        assertEquals(
            Route.Unsupported("Amazon Music"),
            route("https://music.amazon.com/albums/B0DTM2JH9V?trackAsin=B0DTM3XYZ1")
        )
    }

    @Test
    fun `a youtube link with no video id is declined rather than navigated to`() {
        assertEquals(Route.Unsupported("YouTube"), route("https://music.youtube.com/library"))
    }

    @Test
    fun `a maps link still navigates`() {
        assertEquals(
            Route.Navigate("Amwaj Mall"),
            route("https://www.google.com/maps?q=Amwaj+Mall&shh=CAE&")
        )
    }

    @Test
    fun `a dropped pin still navigates`() {
        assertEquals(
            Route.Navigate("26.2794,50.2083"),
            route("https://www.google.com/maps/@26.2794,50.2083,15z")
        )
    }

    @Test
    fun `blank and keepalive payloads do nothing`() {
        assertEquals(Route.None, route(null))
        assertEquals(Route.None, route("   "))
        assertEquals(Route.None, route("triggered"))
        assertEquals(Route.None, route("TRIGGERED"))
    }

    @Test
    fun `a link inside a shared sentence is still found`() {
        assertEquals(
            Route.Lookup("abc123XYZ_1"),
            route("Listen to this https://music.youtube.com/watch?v=abc123XYZ_1 it's great")
        )
    }

    @Test
    fun `a non-music amazon link is not treated as music`() {
        assertTrue(route("https://www.amazon.com/dp/B0DTM2JH9V") is Route.Navigate)
    }

    @Test
    fun `the two players name the packages the manifest declares`() {
        assertEquals("com.spotify.music", Player.SPOTIFY.packageName)
        assertEquals("com.google.android.apps.youtube.music", Player.YOUTUBE_MUSIC.packageName)
    }
}
