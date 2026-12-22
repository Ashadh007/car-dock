package com.cardock

import android.Manifest
import android.app.ActivityManager
import android.content.Intent
import android.content.res.ColorStateList
import android.graphics.Bitmap
import android.graphics.drawable.BitmapDrawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import android.net.Uri
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import android.os.SystemClock
import android.provider.Settings
import android.util.Log
import android.view.Gravity
import android.view.View
import android.view.WindowManager
import android.widget.EditText
import android.widget.FrameLayout
import android.widget.LinearLayout
import android.widget.ImageView
import android.widget.ScrollView
import android.widget.SeekBar
import android.widget.TextView
import android.widget.Toast
import androidx.activity.OnBackPressedCallback
import androidx.activity.result.contract.ActivityResultContracts
import androidx.appcompat.app.AlertDialog
import androidx.appcompat.app.AppCompatActivity
import androidx.core.content.ContextCompat
import androidx.core.graphics.drawable.RoundedBitmapDrawableFactory
import androidx.recyclerview.widget.LinearLayoutManager
import com.cardock.databinding.ActivityMainBinding

class MainActivity : AppCompatActivity() {

    private lateinit var binding: ActivityMainBinding
    private lateinit var prefs: Prefs
    private lateinit var media: MediaHub
    private lateinit var bridge: NtfyBridge
    private lateinit var resolver: MusicResolver

    /** Only the tall layout carries the clock row, so this stays null in the strip. */
    private var weather: WeatherHub? = null

    /** True while a request the user started by tapping the temperature is in flight. */
    private var locationTapPending = false

    private val askLocation = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        Log.i("CarDock", "location permission granted=$granted")
        val fromTap = locationTapPending
        locationTapPending = false
        when {
            granted -> weather?.start()
            // No rationale offered after a denial means the system will not show
            // the dialog again, so a tap that changed nothing goes to Settings.
            fromTap && !shouldShowRequestPermissionRationale(LOCATION) -> openAppSettings()
            else -> renderWeather(null)
        }
    }

    private val queueAdapter = QueueAdapter(::pickQueueItem)
    private val linkHandler = Handler(Looper.getMainLooper())
    private val ticker = Handler(Looper.getMainLooper())
    private val tick = object : Runnable {
        override fun run() {
            renderProgress()
            ticker.postDelayed(this, 1_000)
        }
    }

    private var scrubbing = false
    private var queueOpen = false
    private var hasSession = false
    private var shownArt: Bitmap? = null
    private var shownTitle: String? = null
    private var blurredArt: Bitmap? = null
    private var launchedPlayerAt = 0L
    private var warnedAboutOverlay = false

    /** Set while a link has been handed over and Spotify has not started it yet. */
    private var awaitingPlayback = false

    /** What was playing when the link went out, so a new track can be told apart. */
    private var titleBeforeLink: String? = null
    private var activeQueueId = -1L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        binding = ActivityMainBinding.inflate(layoutInflater)
        setContentView(binding.root)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        prefs = Prefs(this)
        resolver = MusicResolver(prefs)
        media = MediaHub(
            context = this,
            maxArtPx = resources.getDimensionPixelSize(R.dimen.album_art),
            onState = ::renderMedia
        )
        bridge = NtfyBridge(
            prefs = prefs,
            onStatus = ::renderStatus,
            onMessage = ::handleMessage
        )

        binding.temperature?.let { view ->
            weather = WeatherHub(this, ::renderWeather)
            view.setOnClickListener { requestWeatherAccess() }
            renderWeather(null)
        }

        binding.queueList.layoutManager = LinearLayoutManager(this)
        binding.queueList.adapter = queueAdapter
        binding.queueList.setHasFixedSize(true)

        binding.previous.setOnClickListener { media.previous() }
        binding.playPause.setOnClickListener {
            if (hasSession) media.playPause() else wakeSpotify()
        }
        binding.next.setOnClickListener { media.next() }
        binding.settingsButton.setOnClickListener { showSettingsDialog() }
        binding.queueButton.setOnClickListener { openQueue() }
        binding.shuffleButton.setOnClickListener { toggleShuffle() }
        binding.queueClose.setOnClickListener { closeQueue() }
        // In the tall layout the "up next" pill is the queue's main tap target.
        binding.upNext.setOnClickListener { openQueue() }
        binding.permissionBanner.setOnClickListener {
            startActivity(Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
        }

        binding.seekBar.setOnSeekBarChangeListener(object : SeekBar.OnSeekBarChangeListener {
            override fun onProgressChanged(bar: SeekBar, progress: Int, fromUser: Boolean) {
                if (fromUser) {
                    binding.positionText.text = PlaybackFormat.formatTime(progress.toLong())
                }
            }

            override fun onStartTrackingTouch(bar: SeekBar) {
                scrubbing = true
            }

            override fun onStopTrackingTouch(bar: SeekBar) {
                scrubbing = false
                media.seekTo(bar.progress.toLong())
            }
        })

        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            override fun handleOnBackPressed() {
                if (queueOpen) {
                    closeQueue()
                } else {
                    isEnabled = false
                    onBackPressedDispatcher.onBackPressed()
                }
            }
        })
    }

    override fun onStart() {
        super.onStart()
        binding.permissionBanner.visibility =
            if (MediaHub.isListenerEnabled(this)) View.GONE else View.VISIBLE
        media.start()
        bridge.start()

        weather?.let { hub ->
            when {
                hub.hasPermission() -> hub.start()
                // Once per process, not per instance: the activity is recreated
                // whenever the split divider moves, and an in-flight permission
                // dialog dies with the instance that asked for it.
                !askedForLocation -> {
                    askedForLocation = true
                    askLocation.launch(LOCATION)
                }
                else -> renderWeather(null)
            }
        }
    }

    override fun onStop() {
        ticker.removeCallbacks(tick)
        // While a link is in flight the session has to stay watched even though
        // the dock is off screen: Spotify starting the track is the signal that
        // the pane can be taken back.
        // linkHandler is deliberately NOT cleared here. Launching a player
        // stops this activity within a few hundred milliseconds, so clearing it
        // would cancel the very callback that brings the dock back.
        if (!awaitingPlayback) media.stop()
        bridge.stop()
        weather?.stop()
        super.onStop()
    }

    override fun onDestroy() {
        awaitingPlayback = false
        linkHandler.removeCallbacksAndMessages(null)
        resolver.stop()
        super.onDestroy()
    }

    /**
     * The dock asked Spotify to play something and is waiting to take its pane
     * back. The moment to do that is when a *different* track is playing: any
     * earlier and Spotify is still starting up, any later and the driver is
     * staring at the wrong app.
     */
    private fun noticePlaybackStarted(state: MediaHub.State) {
        if (!awaitingPlayback) return
        if (!state.playing || state.title == null || state.title == titleBeforeLink) return

        awaitingPlayback = false
        linkHandler.removeCallbacksAndMessages(null)
        Log.i("CarDock", "spotify started '${state.title}' at ${sinceLaunch()}ms")
        returnToDock()
    }

    private fun renderMedia(state: MediaHub.State) {
        noticePlaybackStarted(state)
        shownTitle = state.title
        binding.trackTitle.text = state.title ?: getString(R.string.nothing_playing)
        binding.trackArtist.text = state.artist.orEmpty()

        if (state.art !== shownArt) {
            shownArt = state.art
            renderArt(state.art)
        }

        binding.playPause.setImageResource(
            if (state.playing) R.drawable.ic_pause else R.drawable.ic_play
        )
        binding.playPause.contentDescription =
            getString(if (state.playing) R.string.cd_pause else R.string.cd_play)

        // Play stays lit with no session: there it wakes Spotify instead.
        hasSession = state.hasSession
        val skipAlpha = if (state.hasSession) 1f else 0.35f
        binding.previous.alpha = skipAlpha
        binding.next.alpha = skipAlpha

        // Which of the two players the dock is driving right now.
        binding.sourceLabel?.let { label ->
            val source = if (state.hasSession) media.sourceLabel() else null
            label.text = source.orEmpty()
            label.visibility = if (source == null) View.GONE else View.VISIBLE
        }

        binding.upNext.text = state.upNext?.let { getString(R.string.up_next, it) }
        binding.upNext.visibility = if (state.upNext == null) View.GONE else View.VISIBLE

        val seekable = state.canSeek && state.durationMs > 0
        binding.seekBar.isEnabled = seekable
        binding.seekBar.max = if (state.durationMs > 0) state.durationMs.toInt() else 1
        binding.durationText.text =
            if (state.durationMs > 0) PlaybackFormat.formatTime(state.durationMs) else ""

        activeQueueId = state.activeQueueId
        queueAdapter.submit(state.queue, state.activeQueueId)
        binding.queueTitleText.text = state.queueTitle ?: getString(R.string.queue_title)
        binding.queueButton.visibility = if (state.queue.isEmpty()) View.GONE else View.VISIBLE

        // Shown only when the player says it can shuffle, and lit from what the
        // player reports rather than from what the dock last asked for.
        binding.shuffleButton.visibility =
            if (state.hasSession && state.canShuffle) View.VISIBLE else View.GONE
        binding.shuffleButton.imageTintList = ColorStateList.valueOf(
            ContextCompat.getColor(
                this,
                if (state.shuffling) R.color.accent else R.color.text_secondary
            )
        )
        binding.shuffleButton.alpha = if (state.shuffling) 1f else 0.6f
        if (queueOpen && state.queue.isEmpty()) closeQueue()

        renderProgress()
        ticker.removeCallbacks(tick)
        if (state.playing) ticker.postDelayed(tick, 1_000)
    }

    private fun renderProgress() {
        if (scrubbing) return
        val position = media.positionMs()
        binding.seekBar.progress = position.toInt()
        binding.positionText.text = PlaybackFormat.formatTime(position)
    }

    private fun renderArt(art: Bitmap?) {
        if (art == null) {
            // The placeholder is a small glyph: let it sit at its own size.
            binding.albumArt.scaleType = ImageView.ScaleType.CENTER_INSIDE
            binding.albumArt.setImageResource(R.drawable.ic_album_placeholder)
            binding.artWash.background = null
            blurredArt?.recycle()
            blurredArt = null
            return
        }

        // Spotify hands over roughly 300px art; the hero cover is larger than
        // that, and centerInside would leave it floating in its own box.
        binding.albumArt.scaleType = ImageView.ScaleType.FIT_CENTER
        binding.albumArt.setImageDrawable(
            RoundedBitmapDrawableFactory.create(resources, art).apply {
                cornerRadius = resources.getDimension(R.dimen.art_corner)
            }
        )

        // The backdrop: the cover scaled down to a thumbnail and stretched back
        // out with filtering. That is a real blur for about six kilobytes, and
        // it works on every API level, unlike RenderEffect.
        val blurred = Bitmap.createScaledBitmap(art, BLUR_PX, BLUR_PX, true)
        val backdrop = BitmapDrawable(resources, blurred).apply {
            setFilterBitmap(true)
            gravity = Gravity.FILL
        }

        // Without a scrim the white text would sit on whatever the album happens
        // to be. It thickens downwards, where the type is.
        val scrim = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(SCRIM_TOP, SCRIM_MIDDLE, SCRIM_BOTTOM)
        )

        binding.artWash.background = LayerDrawable(arrayOf(backdrop, scrim))

        if (blurredArt !== blurred) blurredArt?.recycle()
        blurredArt = blurred
    }

    private fun renderStatus(status: NtfyBridge.Status) {
        val label: Int
        val tint: Int
        when (status) {
            NtfyBridge.Status.NO_TOPIC -> {
                label = R.string.status_no_topic
                tint = R.color.status_idle
            }
            NtfyBridge.Status.CONNECTING -> {
                label = R.string.status_connecting
                tint = R.color.status_warn
            }
            NtfyBridge.Status.CONNECTED -> {
                label = R.string.status_connected
                tint = R.color.accent
            }
            NtfyBridge.Status.RECONNECTING -> {
                label = R.string.status_reconnecting
                tint = R.color.status_warn
            }
        }
        binding.statusText.setText(label)
        binding.statusDot.setColorFilter(ContextCompat.getColor(this, tint))
    }

    /**
     * Accent colour while there is nothing to show: the dash is also the tap
     * target that asks for location, so it needs to look like one.
     */
    private fun renderWeather(reading: WeatherParser.Reading?) {
        val view = binding.temperature ?: return
        view.text = WeatherFormat.temperature(reading?.celsius)

        val needsPermission = weather?.hasPermission() != true
        view.setTextColor(
            ContextCompat.getColor(
                this,
                if (needsPermission) R.color.accent else R.color.text_primary
            )
        )

        val icon = binding.weatherIcon ?: return
        val sky = reading?.sky
        if (sky == null || sky == Sky.UNKNOWN) {
            icon.visibility = View.GONE
            return
        }

        val day = reading.day
        val drawable = when (sky) {
            Sky.CLEAR -> if (day) R.drawable.ic_wx_clear else R.drawable.ic_wx_night
            Sky.PARTLY -> if (day) R.drawable.ic_wx_partly else R.drawable.ic_wx_cloudy
            Sky.CLOUDY -> R.drawable.ic_wx_cloudy
            Sky.FOG -> R.drawable.ic_wx_fog
            Sky.DRIZZLE -> R.drawable.ic_wx_drizzle
            Sky.RAIN -> R.drawable.ic_wx_rain
            Sky.SNOW -> R.drawable.ic_wx_snow
            Sky.STORM -> R.drawable.ic_wx_storm
            Sky.UNKNOWN -> R.drawable.ic_wx_cloudy
        }
        val tint = when (sky) {
            Sky.CLEAR -> if (day) R.color.wx_sun else R.color.wx_moon
            Sky.PARTLY -> if (day) R.color.wx_sun else R.color.wx_moon
            Sky.CLOUDY -> R.color.wx_cloud
            Sky.FOG -> R.color.wx_fog
            Sky.DRIZZLE, Sky.RAIN -> R.color.wx_rain
            Sky.SNOW -> R.color.wx_snow
            Sky.STORM -> R.color.wx_storm
            Sky.UNKNOWN -> R.color.wx_cloud
        }

        icon.setImageResource(drawable)
        icon.setColorFilter(ContextCompat.getColor(this, tint))
        icon.visibility = View.VISIBLE
    }

    private fun requestWeatherAccess() {
        val hub = weather ?: return
        if (hub.hasPermission()) return
        askedForLocation = true
        locationTapPending = true
        askLocation.launch(LOCATION)
    }

    private fun openAppSettings() {
        startActivity(
            Intent(
                Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                Uri.fromParts("package", packageName, null)
            )
        )
    }

    private fun openQueue() {
        if (queueOpen) return
        queueOpen = true

        val panel = binding.queuePanel
        panel.visibility = View.INVISIBLE
        panel.post {
            panel.translationY = panel.height.toFloat()
            panel.visibility = View.VISIBLE
            panel.animate().translationY(0f).setDuration(200).start()
        }

        val index = queueAdapter.positionOf(activeQueueId)
        if (index >= 0) binding.queueList.scrollToPosition(index)
    }

    private fun closeQueue() {
        if (!queueOpen) return
        queueOpen = false

        val panel = binding.queuePanel
        panel.animate()
            .translationY(panel.height.toFloat())
            .setDuration(180)
            .withEndAction { panel.visibility = View.GONE }
            .start()
    }

    private fun wakeSpotify() {
        val sent = SpotifyWake.wake(this)
        Log.i("CarDock", "spotify wake broadcast sent=$sent")
        if (sent) {
            binding.trackTitle.setText(R.string.waking_spotify)
        } else {
            Toast.makeText(this, R.string.spotify_missing, Toast.LENGTH_LONG).show()
        }
    }

    private fun pickQueueItem(id: Long) {
        media.playQueueItem(id)
        closeQueue()
    }

    /**
     * One topic carries both map destinations and music links, so every frame
     * goes through the router before anything acts on it.
     */
    private fun handleMessage(message: String) {
        when (val route = PayloadRouter.route(message)) {
            is PayloadRouter.Route.None ->
                Log.i("CarDock", "message routed to: nothing")

            is PayloadRouter.Route.Navigate -> navigateTo(route.destination)

            is PayloadRouter.Route.Unsupported -> {
                Log.i("CarDock", "message routed to: unsupported ${route.service}")
                report(getString(R.string.service_unsupported, route.service))
            }

            is PayloadRouter.Route.Play -> {
                Log.i("CarDock", "message routed to: play a Spotify link")
                playLink(route.uri)
            }

            is PayloadRouter.Route.Lookup -> lookUp(route.videoId)
        }
    }

    /**
     * A YouTube link names a song but not a Spotify one, so it has to be
     * resolved and searched for before anything can play. That is two network
     * hops, hence the holding message.
     */
    private fun lookUp(videoId: String) {
        Log.i("CarDock", "message routed to: look up a YouTube video")
        binding.statusText.text = getString(R.string.looking_up)

        resolver.resolve(videoId) { outcome ->
            when (outcome) {
                is MusicResolver.Outcome.Track -> playLink(outcome.uri)

                MusicResolver.Outcome.NoCredentials -> {
                    Log.i("CarDock", "no Spotify credentials saved, cannot search")
                    report(getString(R.string.need_spotify_keys))
                }

                MusicResolver.Outcome.NotFound -> {
                    Log.i("CarDock", "no Spotify match for that link")
                    report(getString(R.string.no_match))
                }
            }
        }
    }

    /**
     * Hands the URI to Spotify, which is the only thing it acts on, then takes
     * the pane back once it has started.
     */
    private fun playLink(uri: String) {
        titleBeforeLink = shownTitle

        if (!LinkLauncher.play(this, uri)) {
            report(getString(R.string.player_missing, PayloadRouter.Player.SPOTIFY.label))
            return
        }

        binding.statusText.text =
            getString(R.string.playing_on, PayloadRouter.Player.SPOTIFY.label)

        launchedPlayerAt = SystemClock.elapsedRealtime()
        linkHandler.removeCallbacksAndMessages(null)

        if (canReturnToFront()) {
            // Spotify needs the pane until it has actually started the track;
            // taking it back early kills the startup and the link is lost. So
            // the return waits for playback, with a backstop in case it never
            // comes.
            awaitingPlayback = true
            linkHandler.postDelayed(::returnToDock, BACKSTOP_MS)
        } else {
            warnCannotReturn()
        }
        auditPlayback("link to Spotify")
    }

    /**
     * Whether the dock is allowed to pull itself back in front.
     *
     * Without "display over other apps" the return is accepted by
     * ActivityTaskManager and then quietly does nothing — verified on the tablet
     * on 2026-12-21, where three starts were logged and no window was ever
     * created. The same Intent from a shell works at once, which is what makes
     * it the background-launch restriction rather than the flags.
     */
    private fun canReturnToFront() = Settings.canDrawOverlays(this)

    private fun warnCannotReturn() {
        if (warnedAboutOverlay) return
        warnedAboutOverlay = true
        Log.i("CarDock", "cannot return to the front: display-over-other-apps is off")
        Toast.makeText(this, R.string.need_overlay, Toast.LENGTH_LONG).show()
    }

    private fun sinceLaunch() = SystemClock.elapsedRealtime() - launchedPlayerAt

    /**
     * Asks the player to flip shuffle, then logs what it actually did a moment
     * later. Spotify advertises the shuffle actions, but this project has
     * already caught it advertising actions it discards, so the result is
     * measured rather than assumed.
     */
    private fun toggleShuffle() {
        Log.i("CarDock", "shuffle before: ${media.describeShuffle()}")
        media.toggleShuffle()
        linkHandler.postDelayed(
            { Log.i("CarDock", "shuffle after: ${media.describeShuffle()}") },
            SHUFFLE_AUDIT_MS
        )
    }

    private fun report(text: String) {
        binding.statusText.text = text
        Toast.makeText(this, text, Toast.LENGTH_LONG).show()
    }

    /**
     * The player's window is in front after the Intent; put the dock back.
     *
     * Moving the *task* is the operation that matters. Spotify and the dock are
     * separate tasks inside the same split-screen-secondary stack, so what has
     * to change is which task is on top of that stack.
     * FLAG_ACTIVITY_REORDER_TO_FRONT cannot do it: it reorders an activity
     * within its own task, and the dock is already the top of task — measured on
     * 2026-12-21, where ActivityTaskManager logged the start as allowed and no
     * window was ever created.
     *
     * moveTaskToFront says exactly what is meant. startActivity stays as a
     * fallback for the case where the task has gone and the activity has to be
     * created again.
     */
    private fun returnToDock() {
        // Whatever happens below, the link is no longer in flight: leaving this
        // set would keep the session watched after the dock goes off screen.
        awaitingPlayback = false

        // If the user opened the player themselves afterwards, leave them there.
        if (SystemClock.elapsedRealtime() - launchedPlayerAt > RETURN_WINDOW_MS) {
            Log.i("CarDock", "return window passed, leaving the player in front")
            return
        }

        try {
            val tasks = getSystemService(ACTIVITY_SERVICE) as ActivityManager
            tasks.moveTaskToFront(taskId, 0)
            Log.i("CarDock", "dock task moved to the front at ${sinceLaunch()}ms")
        } catch (refused: SecurityException) {
            Log.w("CarDock", "system refused the return at ${sinceLaunch()}ms", refused)
        }
    }

    /** Logs what the player did a few seconds after a command, to catch silent refusals. */
    private fun auditPlayback(what: String) {
        linkHandler.postDelayed(
            { Log.i("CarDock", "after $what -> ${media.describeState()}") },
            AUDIT_MS
        )
    }

    private fun navigateTo(destination: String) {
        val launched = Navigator.navigate(this, destination)
        Log.i("CarDock", "navigate to '$destination' launched=$launched")
        if (!launched) {
            Toast.makeText(this, R.string.maps_missing, Toast.LENGTH_LONG).show()
        }
        binding.statusText.text = getString(R.string.status_destination, destination)
    }

    /**
     * Topic and Spotify credentials in one sheet. Both are the user's secrets:
     * they live here and in SharedPreferences, and are never logged.
     */
    private fun showSettingsDialog() {
        val padding = resources.getDimensionPixelSize(R.dimen.dialog_padding)

        val topic = field(R.string.topic_hint, prefs.topic)
        val clientId = field(R.string.client_id_hint, prefs.spotifyClientId)
        val clientSecret = field(R.string.client_secret_hint, prefs.spotifyClientSecret)

        val container = LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            setPadding(padding, padding / 2, padding, 0)
            addView(label(R.string.topic_title))
            addView(topic)
            addView(label(R.string.spotify_keys_title))
            addView(clientId)
            addView(clientSecret)
        }

        AlertDialog.Builder(this)
            .setTitle(R.string.settings_title)
            .setView(ScrollView(this).apply { addView(container) })
            .setPositiveButton(R.string.save) { _, _ ->
                prefs.topic = topic.text.toString()
                prefs.spotifyClientId = clientId.text.toString()
                prefs.spotifyClientSecret = clientSecret.text.toString()
                bridge.restart()
            }
            .setNeutralButton(R.string.allow_return) { _, _ -> askForOverlay() }
            .setNegativeButton(R.string.cancel, null)
            .show()
    }

    /** Sends the user to the one toggle that lets the dock reclaim its pane. */
    private fun askForOverlay() {
        startActivity(
            Intent(
                Settings.ACTION_MANAGE_OVERLAY_PERMISSION,
                Uri.fromParts("package", packageName, null)
            )
        )
    }

    private fun field(hint: Int, value: String?) = EditText(this).apply {
        setSingleLine()
        setHint(hint)
        setText(value.orEmpty())
    }

    private fun label(text: Int) = TextView(this).apply {
        setText(text)
        setPadding(0, resources.getDimensionPixelSize(R.dimen.dialog_padding) / 2, 0, 0)
    }

    private companion object {
        const val LOCATION = Manifest.permission.ACCESS_COARSE_LOCATION

        /** Thumbnail size the cover is reduced to before being stretched back out. */
        const val BLUR_PX = 40

        /** How long Spotify gets to publish a session after being woken. */
        /**
         * How long the dock waits for Spotify to start the track before taking
         * the pane back regardless.
         *
         * No fixed delay works as the normal path. Warm, a 2.5s return stopped
         * Spotify mid-startup and the link was simply lost; cold, Spotify had
         * not published a session even six seconds in. Both measured on
         * 2026-12-21. So the return follows playback, and this is only the
         * backstop for a link that never starts.
         *
         * Generous on purpose: a measured cold start took 9997ms, and a backstop
         * that fires mid-startup takes the pane back and loses the link, which
         * is the very failure the event is there to avoid. Waiting too long only
         * costs a few seconds in the rare case where nothing ever plays.
         */
        const val BACKSTOP_MS = 20_000L

        /** Long enough for the player to answer a shuffle request. */
        const val SHUFFLE_AUDIT_MS = 1_500L

        /** Past this, assume the user opened the player themselves and stay out. */
        const val RETURN_WINDOW_MS = 30_000L

        /** Long enough for Spotify to have loaded a track if it accepted the command. */
        const val AUDIT_MS = 16_000L

        val SCRIM_TOP = 0x661A1A1A.toInt()
        val SCRIM_MIDDLE = 0xCC1A1A1A.toInt()
        val SCRIM_BOTTOM = 0xF51A1A1A.toInt()

        /**
         * Process-scoped, so the dialog is offered once per app launch rather
         * than again on every recreation caused by a divider drag.
         */
        var askedForLocation = false
    }
}
