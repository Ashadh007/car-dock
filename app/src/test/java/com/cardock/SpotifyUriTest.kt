package com.cardock

import org.junit.Assert.assertEquals
import org.junit.Test

class SpotifyUriTest {

    @Test
    fun `a track needs no play suffix because it starts on its own`() {
        assertEquals("spotify:track:4cOdK2wGLETKBW3PvgPWqT", SpotifyUri.of("track", "4cOdK2wGLETKBW3PvgPWqT"))
    }

    @Test
    fun `containers get the play suffix that actually starts them`() {
        assertEquals("spotify:playlist:abc:play", SpotifyUri.of("playlist", "abc"))
        assertEquals("spotify:album:abc:play", SpotifyUri.of("album", "abc"))
        assertEquals("spotify:artist:abc:play", SpotifyUri.of("artist", "abc"))
    }

    @Test
    fun `the type is normalised so a capitalised link still works`() {
        assertEquals("spotify:playlist:abc:play", SpotifyUri.of("PlayList", "abc"))
        assertEquals("spotify:track:abc", SpotifyUri.of("TRACK", "abc"))
    }
}
