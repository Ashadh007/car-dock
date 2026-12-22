package com.cardock

import org.json.JSONException
import org.json.JSONObject

/**
 * Pure parsing for the two music lookups, kept apart from the network so the
 * awkward shapes are unit-testable.
 */
object MusicParser {

    data class Found(val title: String, val author: String?)

    /** YouTube's oEmbed reply. Keyless, and it carries exactly what we need. */
    fun oembed(body: String?): Found? {
        val json = parse(body) ?: return null
        val title = json.optString("title").takeIf { it.isNotBlank() } ?: return null
        val author = json.optString("author_name").takeIf { it.isNotBlank() }
        return Found(title, author)
    }

    /**
     * The id of the first track in a Spotify search reply, which is the whole
     * point of searching with limit=1.
     */
    fun firstTrackId(body: String?): String? {
        val json = parse(body) ?: return null
        val items = json.optJSONObject("tracks")?.optJSONArray("items") ?: return null
        if (items.length() == 0) return null
        return items.optJSONObject(0)?.optString("id")?.takeIf { it.isNotBlank() }
    }

    /** The bearer token from the client-credentials reply. Never logged. */
    fun accessToken(body: String?): String? =
        parse(body)?.optString("access_token")?.takeIf { it.isNotBlank() }

    /** How long that token lasts, in seconds; Spotify currently says 3600. */
    fun expiresInSeconds(body: String?): Long =
        parse(body)?.optLong("expires_in", 0L)?.takeIf { it > 0 } ?: DEFAULT_EXPIRY

    private fun parse(body: String?): JSONObject? {
        if (body.isNullOrBlank()) return null
        return try {
            JSONObject(body)
        } catch (malformed: JSONException) {
            null
        }
    }

    private const val DEFAULT_EXPIRY = 3_600L
}
