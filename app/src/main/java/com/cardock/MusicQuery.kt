package com.cardock

/**
 * Turns a YouTube video title into something worth searching Spotify for.
 *
 * YouTube titles carry promotional furniture that Spotify's catalogue does not
 * ("(Official Music Video)", "| 4K Remaster", "- Topic"). Stripping it matters:
 * the noise is what makes a one-to-one search miss.
 *
 * Pure, so the whole table of awkward real titles is unit-testable.
 */
object MusicQuery {

    /**
     * Bracketed noise. A bracket starting with "from" is kept on purpose — for
     * film songs, `(From "Thangalaan")` is often the only thing separating two
     * tracks with the same name.
     */
    private val NOISE_BRACKET = Regex(
        "[\\(\\[](?!\\s*from\\b)[^\\)\\]]*\\b(?:" +
            "official|video|audio|lyric|lyrics|visuali[sz]er|remaster|remastered|" +
            "hd|4k|hq|mv|m/v|full\\s+song|music\\s+video|color\\s+coded|out\\s+now" +
            ")\\b[^\\)\\]]*[\\)\\]]",
        RegexOption.IGNORE_CASE
    )

    /** Channels append their own billing after a pipe. */
    private val AFTER_PIPE = Regex("\\|.*$")

    /** Auto-generated artist channels. */
    private val CHANNEL_SUFFIX = Regex("\\s*-\\s*topic$|\\s*vevo$", RegexOption.IGNORE_CASE)

    private val SPACES = Regex("\\s{2,}")

    /** Left behind once the brackets go: " - " at either end, stray dashes. */
    private val EDGE_JUNK = Regex("^[\\s\\-–—:]+|[\\s\\-–—:]+$")

    fun forTrack(title: String, author: String?): String {
        val cleanTitle = tidy(title.replace(AFTER_PIPE, ""))
        val cleanAuthor = author?.let { tidy(it.replace(CHANNEL_SUFFIX, "")) }.orEmpty()

        if (cleanAuthor.isEmpty()) return cleanTitle
        if (cleanTitle.isEmpty()) return cleanAuthor

        // A title like "Rick Astley - Never Gonna Give You Up" already names the
        // artist; repeating it only dilutes the search.
        val mentionsAuthor = cleanTitle.contains(cleanAuthor, ignoreCase = true)
        return if (mentionsAuthor) cleanTitle else "$cleanAuthor $cleanTitle"
    }

    private fun tidy(value: String): String =
        value.replace(NOISE_BRACKET, " ")
            .replace(SPACES, " ")
            .replace(EDGE_JUNK, "")
            .trim()
}
