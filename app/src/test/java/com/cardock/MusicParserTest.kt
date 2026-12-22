package com.cardock

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class MusicParserTest {

    @Test
    fun `oembed gives the title and the channel`() {
        val found = MusicParser.oembed(
            """{"title":"Never Gonna Give You Up","author_name":"Rick Astley"}"""
        )
        assertEquals("Never Gonna Give You Up", found?.title)
        assertEquals("Rick Astley", found?.author)
    }

    @Test
    fun `oembed without an author is still usable`() {
        assertEquals("Levitating", MusicParser.oembed("""{"title":"Levitating"}""")?.title)
        assertNull(MusicParser.oembed("""{"title":"Levitating"}""")?.author)
    }

    @Test
    fun `malformed or empty bodies give nothing rather than throwing`() {
        assertNull(MusicParser.oembed(null))
        assertNull(MusicParser.oembed(""))
        assertNull(MusicParser.oembed("<html>404</html>"))
        assertNull(MusicParser.oembed("""{"author_name":"Rick Astley"}"""))
    }

    @Test
    fun `the first search hit is the one taken`() {
        val body = """
            {"tracks":{"items":[
              {"id":"4cOdK2wGLETKBW3PvgPWqT","name":"Never Gonna Give You Up"},
              {"id":"ignored","name":"a worse match"}
            ]}}
        """.trimIndent()
        assertEquals("4cOdK2wGLETKBW3PvgPWqT", MusicParser.firstTrackId(body))
    }

    @Test
    fun `an empty search result gives nothing`() {
        assertNull(MusicParser.firstTrackId("""{"tracks":{"items":[]}}"""))
        assertNull(MusicParser.firstTrackId("""{"tracks":{}}"""))
        assertNull(MusicParser.firstTrackId("""{"error":{"status":401}}"""))
    }

    @Test
    fun `the access token is read and its lifetime respected`() {
        val body = """{"access_token":"BQD-not-a-real-token","expires_in":3600}"""
        assertEquals("BQD-not-a-real-token", MusicParser.accessToken(body))
        assertEquals(3600L, MusicParser.expiresInSeconds(body))
    }

    @Test
    fun `a token error gives nothing and a safe default lifetime`() {
        assertNull(MusicParser.accessToken("""{"error":"invalid_client"}"""))
        assertEquals(3600L, MusicParser.expiresInSeconds("""{"error":"invalid_client"}"""))
    }
}
