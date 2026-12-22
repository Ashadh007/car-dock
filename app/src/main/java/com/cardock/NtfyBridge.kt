package com.cardock

import android.os.Handler
import android.os.Looper
import android.util.Log
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.Response
import okhttp3.sse.EventSource
import okhttp3.sse.EventSourceListener
import okhttp3.sse.EventSources
import org.json.JSONException
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * Holds a long-lived SSE connection to https://ntfy.sh/<topic>/sse and reconnects
 * with backoff, which is what an iPhone hotspot dropping in and out of range needs.
 */
class NtfyBridge(
    private val prefs: Prefs,
    private val onStatus: (Status) -> Unit,
    private val onMessage: (String) -> Unit
) {

    enum class Status { NO_TOPIC, CONNECTING, CONNECTED, RECONNECTING }

    private val handler = Handler(Looper.getMainLooper())
    private val reconnect = Runnable { if (running) connect() }

    private var client: OkHttpClient? = null
    private var source: EventSource? = null
    private var retryMs = MIN_RETRY_MS
    private var running = false

    /**
     * Bumped before every connect so callbacks from a cancelled stream can be
     * told apart from the live one without racing the `source` assignment.
     */
    @Volatile
    private var generation = 0

    fun start() {
        if (running) return
        running = true
        connect()
    }

    fun stop() {
        running = false
        generation += 1
        handler.removeCallbacks(reconnect)
        source?.cancel()
        source = null
    }

    fun restart() {
        stop()
        retryMs = MIN_RETRY_MS
        start()
    }

    private fun connect() {
        generation += 1
        source?.cancel()
        source = null

        val topic = prefs.topic
        if (topic == null) {
            publish(Status.NO_TOPIC)
            return
        }

        publish(Status.CONNECTING)

        val http = client ?: OkHttpClient.Builder()
            .readTimeout(0, TimeUnit.MILLISECONDS)
            .connectTimeout(15, TimeUnit.SECONDS)
            .pingInterval(45, TimeUnit.SECONDS)
            .retryOnConnectionFailure(true)
            .build()
            .also { client = it }

        val request = Request.Builder()
            .url("https://ntfy.sh/$topic/sse")
            .header("Accept", "text/event-stream")
            .build()

        source = EventSources.createFactory(http).newEventSource(request, listener(generation))
    }

    private fun listener(stream: Int) = object : EventSourceListener() {

        private fun stale() = stream != generation

        override fun onOpen(eventSource: EventSource, response: Response) {
            if (stale()) return
            handler.post {
                retryMs = MIN_RETRY_MS
                publish(Status.CONNECTED)
            }
        }

        override fun onEvent(
            eventSource: EventSource,
            id: String?,
            type: String?,
            data: String
        ) {
            if (stale()) return
            val message = messageFrom(data) ?: return
            handler.post { onMessage(message) }
        }

        override fun onFailure(eventSource: EventSource, t: Throwable?, response: Response?) {
            if (stale()) return
            Log.w(TAG, "stream failed (http ${response?.code ?: "-"})", t)
            scheduleReconnect()
        }

        override fun onClosed(eventSource: EventSource) {
            if (stale()) return
            scheduleReconnect()
        }
    }

    /**
     * Keepalives, open frames and truncated JSON all land here; none may kill
     * the stream. What a message *means* is PayloadRouter's job, not ours.
     */
    private fun messageFrom(data: String): String? {
        val frame = try {
            JSONObject(data)
        } catch (malformed: JSONException) {
            Log.w(TAG, "dropped unparseable frame (${data.length} chars)")
            return null
        }

        val event = frame.optString("event")
        if (event != "message") {
            Log.i(TAG, "ignoring '$event' frame")
            return null
        }

        val message = frame.optString("message").trim()
        Log.i(TAG, "message frame (${message.length} chars)")
        return message.takeIf { it.isNotEmpty() }
    }

    private fun publish(status: Status) {
        Log.i(TAG, "bridge $status")
        onStatus(status)
    }

    private fun scheduleReconnect() {
        handler.post {
            if (!running) return@post
            publish(Status.RECONNECTING)
            Log.i(TAG, "retrying in ${retryMs}ms")
            handler.removeCallbacks(reconnect)
            handler.postDelayed(reconnect, retryMs)
            retryMs = (retryMs * 2).coerceAtMost(MAX_RETRY_MS)
        }
    }

    private companion object {
        const val TAG = "CarDock"
        const val MIN_RETRY_MS = 5_000L
        const val MAX_RETRY_MS = 60_000L
    }
}
