package com.cardock

import org.junit.Assert.assertEquals
import org.junit.Test

class MusicQueryTest {

    @Test
    fun `promotional brackets are stripped`() {
        assertEquals(
            "Rick Astley Never Gonna Give You Up",
            MusicQuery.forTrack(
                "Never Gonna Give You Up (Official Video) (4K Remaster)",
                "Rick Astley"
            )
        )
    }

    @Test
    fun `a title that already names the artist is not doubled up`() {
        assertEquals(
            "Rick Astley - Never Gonna Give You Up",
            MusicQuery.forTrack("Rick Astley - Never Gonna Give You Up", "Rick Astley")
        )
    }

    @Test
    fun `a From bracket is kept because it tells two film songs apart`() {
        assertEquals(
            "Sai Abhyankkar Sithira Puthiri (From \"Think Indie\")",
            MusicQuery.forTrack(
                "Sithira Puthiri (From \"Think Indie\") (Official Video)",
                "Sai Abhyankkar"
            )
        )
    }

    @Test
    fun `channel billing after a pipe is dropped`() {
        assertEquals(
            "Arijit Singh Kesariya",
            MusicQuery.forTrack("Kesariya | Official Music Video | Brahmastra", "Arijit Singh")
        )
    }

    @Test
    fun `auto-generated channel suffixes are removed`() {
        assertEquals(
            "Jack Johnson Better Together",
            MusicQuery.forTrack("Better Together", "Jack Johnson - Topic")
        )
        assertEquals(
            "Dua Lipa Levitating",
            MusicQuery.forTrack("Levitating", "DuaLipaVEVO".replace("DuaLipa", "Dua Lipa"))
        )
    }

    @Test
    fun `square bracket noise is stripped too`() {
        assertEquals(
            "Weeknd Blinding Lights",
            MusicQuery.forTrack("Blinding Lights [Official Audio]", "Weeknd")
        )
    }

    @Test
    fun `a missing author still produces a usable query`() {
        assertEquals("Blinding Lights", MusicQuery.forTrack("Blinding Lights (Lyrics)", null))
    }

    @Test
    fun `a title that is nothing but noise falls back to the artist`() {
        assertEquals("Coldplay", MusicQuery.forTrack("(Official Video)", "Coldplay"))
    }
}
