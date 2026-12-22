package com.cardock

import java.net.URLDecoder

/**
 * Pure JVM so it stays unit-testable: no android.net.Uri.
 */
object DestinationParser {

    private val URL_TOKEN = Regex("(?:https?://|www\\.)[^\\s\\]\\)<>\"]+", RegexOption.IGNORE_CASE)
    private val AT_COORDINATES = Regex("@(-?\\d+\\.\\d+,-?\\d+\\.\\d+)")

    fun parse(raw: String?): String? {
        val message = raw?.trim().orEmpty()
        if (message.isEmpty() || message.equals("triggered", ignoreCase = true)) return null

        val url = URL_TOKEN.find(message)?.value?.let {
            if (it.startsWith("www.", ignoreCase = true)) "https://$it" else it
        }

        url?.let { queryParameter(it, "q") }
            ?.takeIf { it.isNotBlank() }
            ?.let { return it }

        AT_COORDINATES.find(message)?.groupValues?.get(1)?.let { return it }

        return message
    }

    private fun queryParameter(url: String, key: String): String? {
        val query = url.substringAfter('?', "").substringBefore('#')
        if (query.isEmpty()) return null

        for (pair in query.split('&')) {
            val separator = pair.indexOf('=')
            if (separator <= 0 || pair.substring(0, separator) != key) continue
            return decode(pair.substring(separator + 1))
        }
        return null
    }

    private fun decode(value: String): String? = try {
        URLDecoder.decode(value, "UTF-8")
    } catch (malformedEscape: IllegalArgumentException) {
        null
    }
}
