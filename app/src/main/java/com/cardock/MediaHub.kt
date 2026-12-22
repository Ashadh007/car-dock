package com.cardock

import android.content.ComponentName
import android.content.Context
import android.graphics.Bitmap
import android.media.MediaMetadata
import android.media.session.MediaController
import android.media.session.MediaSession
import android.media.session.MediaSessionManager
import android.media.session.PlaybackState
import android.os.RemoteException
import android.support.v4.media.session.MediaControllerCompat
import android.support.v4.media.session.MediaSessionCompat
import android.support.v4.media.session.PlaybackStateCompat
import android.os.SystemClock
import android.provider.Settings
import android.util.Log

/**
 * Reads whatever is playing through MediaSessionManager, preferring Spotify.
 * Needs no SDK, no API key and no account: the notification-listener grant is
 * the whole authorisation story.
 */
class MediaHub(
    context: Context,
    private val maxArtPx: Int,
    private val onState: (State) -> Unit
) {

    data class Track(val id: Long, val title: String, val artist: String?)

    data class State(
        val title: String?,
        val artist: String?,
        val art: Bitmap?,
        val playing: Boolean,
        val hasSession: Boolean,
        val durationMs: Long = 0,
        val canSeek: Boolean = false,
        val queue: List<Track> = emptyList(),
        val queueTitle: String? = null,
        val activeQueueId: Long = MediaSession.QueueItem.UNKNOWN_ID.toLong(),
        val upNext: String? = null,
        val shuffling: Boolean = false,
        val canShuffle: Boolean = false
    )

    private val appContext = context.applicationContext
    private val component = ComponentName(appContext, DockNotificationListener::class.java)
    private val sessionManager =
        appContext.getSystemService(Context.MEDIA_SESSION_SERVICE) as MediaSessionManager

    private var controller: MediaController? = null
    private var listening = false
    private var cached: Pair<MediaSession.Token, MediaControllerCompat>? = null
    private var known: List<MediaController> = emptyList()
    private var watched: List<MediaController> = emptyList()
    private var artSource: Bitmap? = null
    private var artScaled: Bitmap? = null

    /** Shuffle changes arrive only through the compat layer. */
    private val shuffleWatcher = object : MediaControllerCompat.Callback() {
        override fun onShuffleModeChanged(shuffleMode: Int) = emit()
    }

    /** Fires for any supported player, so the dock can follow the one that starts. */
    private val selectionWatcher = object : MediaController.Callback() {
        override fun onPlaybackStateChanged(state: PlaybackState?) = choose()
    }

    private val sessionsChanged =
        MediaSessionManager.OnActiveSessionsChangedListener { attach(it) }

    private val controllerCallback = object : MediaController.Callback() {
        override fun onMetadataChanged(metadata: MediaMetadata?) = emit()
        override fun onPlaybackStateChanged(state: PlaybackState?) = emit()
        override fun onQueueChanged(queue: MutableList<MediaSession.QueueItem>?) = emit()
        override fun onSessionDestroyed() = refresh()
    }

    fun start() {
        if (listening) return
        if (!isListenerEnabled(appContext)) {
            emitEmpty()
            return
        }
        try {
            sessionManager.addOnActiveSessionsChangedListener(sessionsChanged, component)
        } catch (grantRevoked: SecurityException) {
            emitEmpty()
            return
        }
        listening = true
        refresh()
    }

    fun stop() {
        listening = false
        sessionManager.removeOnActiveSessionsChangedListener(sessionsChanged)
        watched.forEach { it.unregisterCallback(selectionWatcher) }
        watched = emptyList()
        known = emptyList()
        detach()
    }

    fun playPause() {
        val controls = controller?.transportControls ?: return
        if (isPlaying(controller?.playbackState)) controls.pause() else controls.play()
    }

    /**
     * Flips shuffle on the player itself, so the setting is the one Spotify
     * uses rather than a copy the dock keeps.
     *
     * Spotify advertises the shuffle actions in its mask, but an advertised
     * action is capability and not permission — the same mask advertises
     * ACTION_PLAY_FROM_URI, which it silently discards. The dock therefore
     * reads the mode back from the session rather than assuming the write
     * landed, and the button reflects whatever the player says.
     */
    fun toggleShuffle() {
        val compat = compatController() ?: return
        val next = if (isShuffling(compat.shuffleMode)) {
            PlaybackStateCompat.SHUFFLE_MODE_NONE
        } else {
            PlaybackStateCompat.SHUFFLE_MODE_ALL
        }
        Log.i(TAG, "asking for shuffle mode $next")
        compat.transportControls.setShuffleMode(next)
    }

    /** What the player currently reports, for the audit after a toggle. */
    fun describeShuffle(): String =
        compatController()?.let { "mode=${it.shuffleMode} shuffling=${isShuffling(it.shuffleMode)}" }
            ?: "no session"

    /**
     * A compat view of the session the dock is already following.
     *
     * Shuffle does not exist in the framework's android.media.session API —
     * there is no getShuffleMode, no setShuffleMode and no constants, as
     * android.jar confirms. It lives only in the compat layer, reached through
     * the session's extra binder, which is also why Spotify's action mask
     * carries PlaybackStateCompat bits.
     */
    private fun compatController(): MediaControllerCompat? {
        val token = controller?.sessionToken ?: return null
        cached?.let { (forToken, compat) -> if (forToken == token) return compat }

        releaseCompat()
        return try {
            val compat = MediaControllerCompat(
                appContext,
                MediaSessionCompat.Token.fromToken(token)
            )
            // The framework callback has no shuffle hook, so without this the
            // button only refreshes when some unrelated event happens to fire.
            compat.registerCallback(shuffleWatcher)
            cached = token to compat
            compat
        } catch (unusable: RemoteException) {
            Log.w(TAG, "no compat view of this session", unusable)
            null
        }
    }

    private fun releaseCompat() {
        cached?.second?.unregisterCallback(shuffleWatcher)
        cached = null
    }

    private fun isShuffling(mode: Int?) =
        mode == PlaybackStateCompat.SHUFFLE_MODE_ALL ||
            mode == PlaybackStateCompat.SHUFFLE_MODE_GROUP

    fun previous() {
        controller?.transportControls?.skipToPrevious()
    }

    fun next() {
        controller?.transportControls?.skipToNext()
    }

    fun seekTo(ms: Long) {
        controller?.transportControls?.seekTo(ms.coerceAtLeast(0))
    }

    /** What the player says it accepts, logged so a silent refusal is visible. */
    private fun actionMask(): Long = controller?.playbackState?.actions ?: -1L

    /** The state the player actually settled on, a moment after a command. */
    fun describeState(): String {
        val state = controller?.playbackState ?: return "no session"
        return "state=${state.state} position=${state.position} item=${state.activeQueueItemId}"
    }

    fun playQueueItem(id: Long) {
        controller?.transportControls?.skipToQueueItem(id)
    }

    /**
     * Live position. PlaybackState only reports where playback was at
     * lastPositionUpdateTime, so while playing we extrapolate from there rather
     * than polling the session every tick.
     */
    fun positionMs(): Long {
        val state = controller?.playbackState ?: return 0
        var position = state.position
        if (state.state == PlaybackState.STATE_PLAYING) {
            val elapsed = SystemClock.elapsedRealtime() - state.lastPositionUpdateTime
            position += (elapsed * state.playbackSpeed).toLong()
        }
        val duration = durationMs()
        return if (duration > 0) position.coerceIn(0, duration) else position.coerceAtLeast(0)
    }

    private fun durationMs(): Long {
        val duration = controller?.metadata?.getLong(MediaMetadata.METADATA_KEY_DURATION) ?: 0
        return if (duration > 0) duration else 0
    }

    private fun refresh() {
        val sessions = try {
            sessionManager.getActiveSessions(component)
        } catch (grantRevoked: SecurityException) {
            emitEmpty()
            return
        }
        attach(sessions)
    }

    private fun attach(sessions: List<MediaController>?) {
        known = sessions.orEmpty()
        rewatch()
        choose()
    }

    /**
     * Watch the playback state of *every* supported player, not just the one
     * being shown.
     *
     * getActiveSessions only reports when the set of sessions changes, never
     * when one of them starts playing. Without these extra callbacks a link
     * that launches YouTube Music leaves the dock stuck on Spotify, because
     * YouTube Music is still buffering at the moment the session list changes.
     */
    private fun rewatch() {
        watched.forEach { it.unregisterCallback(selectionWatcher) }
        watched = known.filter { it.packageName in PLAYERS }
        watched.forEach { it.registerCallback(selectionWatcher) }
    }

    /**
     * Whichever of the two players is actually playing wins, so a link that
     * starts YouTube Music moves the dock's controls over to it. With both idle
     * the first supported one is kept, and failing that any session at all, so
     * the dock still shows something for a player we do not manage.
     */
    private fun choose() {
        val supported = known.filter { it.packageName in PLAYERS }
        val next = supported.firstOrNull { isPlaying(it.playbackState) }
            ?: supported.firstOrNull()
            ?: known.firstOrNull()

        if (next?.sessionToken == controller?.sessionToken) {
            emit()
            return
        }

        Log.i(TAG, "now following ${next?.packageName ?: "no session"}")
        detach()
        controller = next?.also { it.registerCallback(controllerCallback) }
        emit()
    }

    private fun detach() {
        releaseCompat()
        controller?.unregisterCallback(controllerCallback)
        controller = null
    }

    private fun emit() {
        val current = controller
        if (current == null) {
            emitEmpty()
            return
        }

        val metadata = current.metadata
        val playback = current.playbackState
        val queue = current.queue.orEmpty().map { item ->
            Track(
                id = item.queueId,
                title = item.description.title?.toString().orEmpty(),
                artist = item.description.subtitle?.toString()
            )
        }
        val activeId = playback?.activeQueueItemId ?: MediaSession.QueueItem.UNKNOWN_ID.toLong()
        val upNext = QueueMath.indexOfNext(queue.map { it.id }, activeId)
            ?.let { queue[it].title }
            ?.takeIf { it.isNotBlank() }

        onState(
            State(
                title = metadata?.getText(MediaMetadata.METADATA_KEY_TITLE)?.toString(),
                artist = metadata?.getText(MediaMetadata.METADATA_KEY_ARTIST)?.toString()
                    ?: metadata?.getText(MediaMetadata.METADATA_KEY_ALBUM_ARTIST)?.toString(),
                art = artworkOf(metadata),
                playing = isPlaying(playback),
                hasSession = true,
                durationMs = durationMs(),
                canSeek = (playback?.actions ?: 0L) and PlaybackState.ACTION_SEEK_TO != 0L,
                queue = queue,
                queueTitle = current.queueTitle?.toString(),
                activeQueueId = activeId,
                upNext = upNext,
                shuffling = isShuffling(compatController()?.shuffleMode),
                canShuffle = (playback?.actions ?: 0L) and SHUFFLE_ACTIONS != 0L
            )
        )
    }

    private fun emitEmpty() {
        artSource = null
        artScaled = null
        onState(State(null, null, null, playing = false, hasSession = false))
    }

    /**
     * Spotify ships art up to 640x640 ARGB_8888 (~1.6 MB). The dock shows it at
     * 84dp, so scale once per source bitmap and never touch the session's own copy.
     */
    private fun artworkOf(metadata: MediaMetadata?): Bitmap? {
        val source = metadata?.getBitmap(MediaMetadata.METADATA_KEY_ALBUM_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_ART)
            ?: metadata?.getBitmap(MediaMetadata.METADATA_KEY_DISPLAY_ICON)
            ?: return null

        if (source === artSource) return artScaled

        artSource = source
        artScaled = if (source.width > maxArtPx && source.width > 0) {
            val height = (source.height.toLong() * maxArtPx / source.width).toInt().coerceAtLeast(1)
            Bitmap.createScaledBitmap(source, maxArtPx, height, true)
        } else {
            source
        }
        return artScaled
    }

    private fun isPlaying(state: PlaybackState?): Boolean =
        state?.state == PlaybackState.STATE_PLAYING || state?.state == PlaybackState.STATE_BUFFERING

    /** The label of whatever is currently playing, for the status row. */
    fun sourceLabel(): String? {
        val pkg = controller?.packageName ?: return null
        return PayloadRouter.Player.entries.firstOrNull { it.packageName == pkg }?.label
    }

    companion object {
        private const val TAG = "CarDock"
        /** Either spelling of "I can shuffle", the old flag and the current one. */
        private const val SHUFFLE_ACTIONS =
            PlaybackStateCompat.ACTION_SET_SHUFFLE_MODE or
                PlaybackStateCompat.ACTION_SET_SHUFFLE_MODE_ENABLED

        private val PLAYERS = PayloadRouter.Player.entries.map { it.packageName }

        fun isListenerEnabled(context: Context): Boolean {
            val granted = Settings.Secure.getString(
                context.contentResolver,
                "enabled_notification_listeners"
            ) ?: return false

            return granted.split(':').any {
                ComponentName.unflattenFromString(it)?.packageName == context.packageName
            }
        }
    }
}
