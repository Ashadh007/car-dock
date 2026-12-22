# Car Dock

My car is old enough that it has no Bluetooth and no modern entertainment system of any kind —
just a plain AUX jack. So I did the obvious thing: wedged a spare Android tablet into the dash and
played music straight off it over AUX.

Two problems showed up fast. First, friends in the back seat wanted a say in what played, and the
only way to give them one was to hand over my actual phone and hope they knew what to do with
Spotify Connect — which I didn't want to do with everyone. Second, the day I needed to get
somewhere I didn't know, the best I had was a friend in the passenger seat reading directions off
their own phone, because looking up and typing a destination into the tablet myself, while
driving, obviously wasn't happening.

The fix seemed obvious: most tablets support split screen, so put Google Maps and Spotify side by
side. Maps was never going anywhere — I'm not about to write a better map, and didn't need to.
Spotify Connect from my phone covered song control, handed to whoever was in the back seat when I
wanted to. That solved both problems, in theory.

In practice, the tablet is a 3 GB one, and running *both* Google Maps and the full Spotify app
side by side made it lag badly — Spotify is a heavy app for what I actually needed out of it,
which was really just "tell me what's playing and let me control it." And typing a destination
into Maps on that same laggy split screen was worse than doing nothing: slow, distracting, and
exactly the kind of thing you shouldn't be doing while driving in the first place.

So the idea became: replace Spotify's own window with something much lighter that only talks to
its media session, and find a way to get a destination onto the tablet that needs **no typing on
the tablet at all**. That second part is what the ntfy bridge is for — share a place from any
phone, and it's navigating on the tablet a second or two later, nobody touching the dash.

Once that existed, sharing a *song* link the same way was a natural next step — solving the
original "I don't want to hand you my phone" problem properly, instead of working around it with
Spotify Connect. And since the people in the back seat didn't all use Spotify, support for
sharing links from the music services they actually had followed from there.

Car Dock is that whole chain: a lightweight stand-in for Spotify's own window, split-screened
next to Maps, driven entirely by links shared from any phone over one private channel — nobody
needs to touch the tablet, and nobody needs your phone to pick the next song.

It only needs Android 8.0 (API 26) or newer and a screen wide enough for split-screen — nothing
about it is tied to the tablet I happened to build it on. It's a personal, one-car project, and
I'm sharing it as-is in case any of this — the design, or the more painful Android details
documented below — is useful to someone wiring up the same kind of dock.

## Screenshots

<table>
<tr>
<td width="50%">

**What used to be blank space next to Maps**

Everything that used to mean picking up my phone — what's playing, is it paused, skip, scrub —
now lives in that second pane. This is the part that replaced Spotify's own heavy window.

<img src="screenshots/now-playing.png" width="100%" alt="Car Dock's now-playing pane: clock, date, weather, album art, track info and transport controls">

</td>
<td width="50%">

**The queue that used to mean handing over my phone**

This is what solved the original back-seat problem — without anyone needing Spotify Connect, or
my phone, at all.

<img src="screenshots/queue.png" width="100%" alt="Car Dock's full play queue panel">

</td>
</tr>
</table>

(Both cropped to just the dock's own pane — the other half of the split screen is Google Maps,
showing wherever I actually was when these were taken.)

## What it does

- **Shows whatever's playing in Spotify**, with real controls — play/pause, skip, scrub, shuffle,
  and the full queue in a panel that slides up — all read straight from the platform's media
  session. No Spotify SDK, no API keys, no extra login.
- **Shows the time, date and weather** on one line above the cover art: a self-ticking clock, and
  a day/night-aware weather icon from a free, keyless source.
- **Takes a destination from your phone.** Share any Google Maps link from a Shortcut (iPhone) or
  the Android equivalent, and Maps on the tablet starts turn-by-turn navigation within a
  second or two — nothing to type on the tablet itself.
- **Takes a song from your phone, too.** Share a Spotify link, or a YouTube / YouTube Music link,
  to the same Shortcut, and it starts playing in Spotify on the tablet. A YouTube link gets
  resolved to a song title and searched for in Spotify — see
  [Supported music services](#supported-music-services) below for what that needs.
- **Can wake Spotify itself.** Tap play with nothing running, and the dock nudges Spotify awake
  with a plain media-button broadcast — no window ever pops up over Maps to do it.

All of this rides over one private channel: a single [ntfy.sh](https://ntfy.sh) topic the dock
subscribes to. It costs nothing, needs no account on the tablet, and never touches your Google or
Spotify login.

## Supported music services

**The tablet only needs the Spotify app installed.** Car Dock drives Spotify directly through its
media session and, when it has to start something, through a plain `ACTION_VIEW` intent — no
other music app is required on the tablet, and no music app's own automation or SDK is used.

A **YouTube** or **YouTube Music** link is not opened in the YouTube Music app. Launching that
app from the background was found to dismiss the tablet's split screen entirely (see
[Why YouTube links are searched for, not opened](#why-youtube-links-are-searched-for-not-opened)), so instead the dock:

1. asks YouTube's public oEmbed endpoint what the video actually is (no key needed),
2. cleans the title into a plain search query, and
3. searches for that query in **your own Spotify catalogue** and plays the first match.

Step 3 needs your own free Spotify Developer Dashboard app — a client id and secret, not a login,
not Premium. Without it, Spotify links still work exactly as above; only YouTube links need this.
See [Spotify app credentials](#6-spotify-app-credentials-for-youtube-links) for the five-minute
setup.

Apple Music and Amazon Music links are recognised and declined by name — there is no keyless way
to resolve either into a Spotify search, and that was checked rather than assumed (see the
[payload handling](#payload-handling) notes below).

## Requirements

- An Android tablet or phone, API 26+, with a notification-listener permission the dock can be
  granted (this is normal; it's how the dock reads whatever media session is active).
- The **Spotify** app installed and signed in. YouTube Music is not required.
- Google Maps installed, for the navigation half.
- A free [ntfy.sh](https://ntfy.sh) topic — just a name, no account needed on the tablet.
- To play YouTube links: a free Spotify Developer Dashboard app (client id + secret).

## Download

The easiest way to get the app: grab the APK from the latest
**[GitHub Release](https://github.com/Ashadh007/car-dock/releases/latest)** and install it
directly — no build tools needed.

The release APK is a **debug build** (signed with the standard Android debug certificate), the
same one this project has been tested with throughout — not a Play Store release. Install it
with `adb install app-debug.apk`, or copy it to the tablet and open it with a file manager; either
way, Android will ask you to allow installing from that source once.

If you'd rather build it yourself, see below.

## Setup

### 1. Build and install

```bash
git clone https://github.com/Ashadh007/car-dock.git
cd car-dock
./gradlew assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

JDK 17 and Android SDK 35 (build-tools 35.0.0) are needed to build. If `./gradlew` can't find a
JDK, point `JAVA_HOME` at a JDK 17 install for that one command, e.g.:

```bash
JAVA_HOME=/path/to/jdk-17 ./gradlew assembleDebug
```

Run the unit test suite (pure logic only — no device needed) with:

```bash
./gradlew test
```

### 2. Create a private ntfy.sh topic

This is the one channel that carries both destinations and music links, and it is effectively a
password: anyone who knows the exact topic name can post to it.

1. Open <https://ntfy.sh/app> in any browser.
2. Click **Subscribe to topic** and pick a long, hard-to-guess name
   (e.g. `my-car-dash-7391` — not `my-car-dash`).
3. Use this exact name in the dock's settings (step 3) and in your phone's Shortcut (step 4).

### 3. First run on the tablet

1. Launch **Car Dock**. Tap the amber banner → grant **Car Dock media access** under
   notification access. Come back; the banner disappears.
2. Tap the gear icon → enter your ntfy.sh **topic name** (just the name, not the full URL).
   The dot turns green and the status reads `Connected`.
3. If you want YouTube links to play, also enter your Spotify **Client ID** and **Client
   secret** here — see [below](#6-spotify-app-credentials-for-youtube-links).
4. Put Spotify in the background, open Google Maps, and put Car Dock into split screen beside
   it — see [Setting up split screen](#4-set-up-split-screen) below if you haven't done this
   before. Drag the divider to taste; the layout switches automatically once the pane is tall
   enough.
5. The first time a link actually launches Spotify, Android may need one extra permission
   granted so the dock can reclaim its pane afterwards — the dock's **Allow return** button in
   settings opens the exact toggle (**Settings → Apps → Car Dock → Display over other apps**).
   Everything else works without it; only the automatic "return to dock" step needs it.

### 4. Set up split screen

The exact gesture varies a little by Android version and manufacturer, but the common path is:

1. Open **Google Maps** and start navigating, or just leave it open.
2. Open the **recent apps / overview** screen (the square button, or a swipe-up-and-hold
   gesture, depending on your device's navigation style).
3. Find **Car Dock** in the list of recent apps. Tap its app icon at the top of its card (not
   the card itself) and choose **Split screen** (sometimes labelled **Split top** / **Split
   screen** / shown as a small icon of two rectangles).
4. Maps should now be the other app on screen. If it isn't, tap it from the overview screen that
   appears next to pick it as the second app.
5. Drag the thick divider between the two apps to resize either pane. Car Dock switches between
   its two layouts automatically once its own pane crosses roughly 600dp tall — there's nothing
   to configure for that.
6. If your tablet or launcher offers a way to save this split (some do, as a shortcut or a
   "freeform" preset), save it so you don't have to redo it after a reboot. If it doesn't, you'll
   repeat steps 2–4 each time, which takes a few seconds.

Some manufacturers hide split screen behind a settings toggle (look for **Multi window** or
**Split screen** under display or multitasking settings) if the recent-apps gesture above doesn't
offer it at all.

### 5. Set up your phone to send links

The dock listens on one ntfy.sh topic for two kinds of message: a shared Google Maps link, and a
shared Spotify / YouTube / YouTube Music link. Both go to the exact same Shortcut.

#### iPhone (Apple Shortcuts)

**[Get the Shortcut](https://www.icloud.com/shortcuts/74af052a851746d0829dc9822ba633a0)** — the
exact one below, ready to add. Tap the link on your iPhone, add it, then open it in the
Shortcuts app and replace `YOUR-TOPIC-NAME` in its one URL field with your real topic from
step 2 above. That one edit is the only thing it needs.

Building it by hand instead is exactly these steps, and avoids the empty-body issue some
versions of iOS have with `ntfy.sh` by expanding the link and sending it as plain text:

1. Open the **Shortcuts** app and tap **`+`** to create a new shortcut. Rename it
   **`Send to Car`**.
2. Tap the **`ⓘ`** info icon → toggle **Show in Share Sheet** on → **Done**. At the top of the
   editor, set **Receive input from Share Sheet** to accept **URLs**, **Text**, and
   **Maps Links**.
3. Add **Get URLs from Input**, input set to **Shortcut Input** (this strips extra text that
   Maps and Spotify sometimes attach to a shared link).
4. Add **Expand URL**, connected to the URLs from the previous step (this turns a shortened
   `maps.app.goo.gl/...` or `spotify.link/...` share into its full address).
5. Add a **Text** action and insert the **Expanded URL** variable into it. This step matters:
   wrapping the URL in `Text` is what forces iOS to send it as a plain-text body instead of an
   empty one.
6. Add **Get Contents of URL** → URL: `https://ntfy.sh/YOUR-TOPIC-NAME` (your real topic from
   step 2) → expand the options → **Method: POST**, **Request Body: File**, **File:** the
   **Text** output from the previous step.
7. Optionally add **Show Notification** with the message `Sent to Car`, for a quick confirmation.

To use it: share a Google Maps place, a Spotify track/playlist, or a YouTube video to
**Send to Car** from the Share Sheet. Confirm on your ntfy.sh browser tab (or the tablet) that
the full link arrives rather than the word `triggered`.

#### Android phone or tablet

Android's Share Sheet works the same way; pick whichever of these you already have or prefer.

**HTTP Shortcuts** (Play Store and F-Droid, free and open source) — the closest Android
equivalent to Apple Shortcuts:

1. Install **HTTP Shortcuts**. Tap **`+`** → **Create from scratch** → **Regular HTTP Shortcut**,
   name it **`Send to Car`**.
2. Under **Basic Request Settings**: **Method: POST**, **URL:** `https://ntfy.sh/YOUR-TOPIC-NAME`.
3. Under **Variables** (the `{}` icon), add a **Text** variable named `shared_text` with
   **Share Text** / **Allow Share** enabled.
4. Under **Request Body**, set type to **Custom Text** and insert `{shared_text}`.
5. Under **Misc / Trigger**, enable **Show in Share Menu**.
6. Share a Maps place, Spotify link, or YouTube link → **HTTP Shortcuts → Send to Car**.

> Android's Google Maps share sheet gives a shortened `maps.app.goo.gl/...` link rather than the
> expanded one iOS produces. Car Dock's parser already follows `q=` and `@lat,lng` patterns in
> whatever URL it receives; if a shortened link ever doesn't resolve, add a quick redirect-follow
> `GET` step in HTTP Shortcuts before the `POST`, or use **Expand URL**-equivalent apps.

**MacroDroid** (free tier) — easiest visual builder:

1. New Macro → **Trigger: Share to MacroDroid** (or a floating button).
2. **Action: Web Interactions → HTTP Request** — **Method: POST**, **URL:**
   `https://ntfy.sh/YOUR-TOPIC-NAME`, **Content Body:** the shared-text variable
   (`[shared_text]` or `[clipboard]`).

**Tasker** (paid, for existing users):

1. Profile: **Event → UI → Share** (or the AutoShare plugin) to capture a shared link.
2. Action: **Net → HTTP Request** — **Method: POST**, **URL:**
   `https://ntfy.sh/YOUR-TOPIC-NAME`, **Body:** `%evtprm()`.

**Official `ntfy` app** (zero setup, more taps per send):

1. Install **ntfy** from the Play Store or F-Droid and subscribe to your topic.
2. Share → Copy Link in Maps or Spotify, open `ntfy`, paste and send as a message in your topic.

### 6. Spotify app credentials (for YouTube links)

Only needed if you want a shared YouTube or YouTube Music link to play. Spotify links work
without this step.

1. Create an app at <https://developer.spotify.com/dashboard>. Name and description can be
   anything; website can be left blank. Tick **Web API** if asked which APIs you'll use.
2. The form requires a **Redirect URI** even though Car Dock never uses it (there is no login
   step). Use `http://127.0.0.1:8080/callback` — plain `localhost` is rejected by the dashboard,
   and a loopback address with no port is rejected too.
3. Save, then copy the app's **Client ID** and **Client secret** (click **View client secret**).
4. Paste both into the dock's settings sheet, next to the ntfy topic.

These are your own credentials. They are stored only in `SharedPreferences` on the tablet, are
never written to the log, and are not part of this repository.

## Architecture

### Keeping it small

| Choice | Why |
| --- | --- |
| Kotlin + XML views | No Compose runtime, no Flutter/RN engine |
| AppCompat + ConstraintLayout only | Material Components dropped — the dark car theme needs nothing from it |
| `org.json` (platform) | No Gson/Moshi/kotlinx-serialization |
| Activity-scoped collaborators | No services, no WorkManager, no extra process |
| Album art downscaled before display | Spotify ships 640×640 ARGB_8888 ≈ 1.6 MB bitmaps |

Dependencies: `okhttp`, `okhttp-sse`, `androidx.appcompat`, `androidx.constraintlayout`,
`androidx.recyclerview`, `androidx.media` (shuffle only — see below), and JUnit for tests.
That's the whole list.

### Layout of the code

| File | Responsibility |
| --- | --- |
| `PayloadRouter.kt` | Pure: decides what an incoming message is — map link, Spotify link, YouTube link, unsupported, or nothing |
| `DestinationParser.kt` | Pure: a routed map payload → a destination string |
| `SpotifyUri.kt` | Pure: builds the `spotify:` URI that actually starts playback |
| `MusicQuery.kt` | Pure: cleans a YouTube title into a search query |
| `MusicParser.kt` | Pure: parsing for the oEmbed, search and token API replies |
| `MusicLookup.kt` | YouTube oEmbed network call |
| `SpotifySearch.kt` | Spotify Web API client-credentials token + search |
| `MusicResolver.kt` | Chains the lookup and search off the main thread |
| `LinkLauncher.kt` | Fires the `ACTION_VIEW` intent that actually starts Spotify |
| `NtfyBridge.kt` | SSE connection to ntfy.sh, backoff reconnect, status |
| `Navigator.kt` | `google.navigation:` intent, survives Maps being absent |
| `MediaHub.kt` | Active media session, metadata, art scaling, transport, queue, shuffle |
| `QueueAdapter.kt` | Queue rows; the playing one is accented |
| `PlaybackFormat.kt` / `QueueMath.kt` | Pure: time formatting and "what's next" |
| `WeatherHub.kt` | Location + Open-Meteo fetch, 15-minute refresh |
| `WeatherParser.kt` / `WeatherCode.kt` / `WeatherFormat.kt` | Pure: parsing, WMO code mapping, display formatting |
| `SpotifyWake.kt` | Media-button broadcast that wakes Spotify off screen |
| `DockNotificationListener.kt` | Empty — exists only to be the grantable notification-listener component |
| `Prefs.kt` | The ntfy topic and Spotify credentials, in `SharedPreferences` (never in source) |
| `MainActivity.kt` | Wiring, the dock UI, the settings sheet |

### Layout (two panes, chosen by height)

The dock has two layouts, chosen by the height of its own pane — not by device orientation,
because Android reports a landscape side-column as `port` (it is taller than it is wide):

| Pane | Resources | Shape |
|------|-----------|-------|
| ≥ 600dp tall | `res/layout-h600dp/`, `res/values-h600dp/` | Hero column: clock/weather row, large cover, big play button, "up next" pill, full-height queue |
| shorter | `res/layout/`, `res/values/` | Wide strip: small cover beside the text, controls on one row |

Both use the same view ids, so `MainActivity` and ViewBinding are shared across them.
`MainActivity` must **not** declare `screenSize`/`screenLayout` in `configChanges`, or the
activity is never recreated and the right layout is never re-inflated.

### Time, date and conditions

The clock and date are platform `TextClock` views — they tick themselves and cost nothing.

The condition icon comes from Open-Meteo's WMO `weather_code`, folded into nine icons worth
drawing at a glance, tinted per condition, with `is_day` choosing sun or moon. The temperature
comes from [Open-Meteo](https://open-meteo.com), keyless and accountless, refreshed every 15
minutes while the dock is on screen.

Position comes from `LocationManager.getLastKnownLocation` across the passive, network and GPS
providers — nothing requests a *new* fix, since Maps is normally running right next door and its
fix is reused. The app holds `ACCESS_COARSE_LOCATION` only. What leaves the tablet is a latitude
and longitude rounded to two decimal places (about a kilometre) and nothing else; coordinates are
never logged.

## Payload handling

One topic carries both map destinations and music links. Every message goes through
`PayloadRouter` first, which decides between five outcomes:

| Payload | Route | What happens |
|---------|-------|--------------|
| `open.spotify.com/track/<id>`, or a bare `spotify:track:<id>` | `Play` | Played in Spotify |
| `open.spotify.com/album\|playlist\|artist/<id>` | `Play` | Played, with a `:play` suffix (see below) |
| `open.spotify.com/station/<type>/<id>` | `Play` | Plays what the station is built from |
| `music.youtube.com`, `youtube.com`, `youtu.be` | `Lookup` | Resolved to a song, searched for in Spotify, played |
| `music.apple.com`, `music.amazon.*` | `Unsupported` | Declined by name, with a toast |
| anything else | `Navigate` | Google Maps, exactly as before |

Spotify is the only app the dock ever launches.

### Why an Intent and not the MediaController

The obvious route is `transportControls.playFromUri()` on the session the dock already holds.
**It does not work.** Spotify advertises both `ACTION_PLAY_FROM_URI` and
`ACTION_PLAY_FROM_SEARCH` in its action mask and silently discards both from a third-party
controller — verified on-device: each call went out with the correct mask, and seconds later
Spotify was still paused at the same position on the same queue item. The action bits describe
capability, not permission — almost certainly a caller allowlist for Android Auto, Assistant and
Wear.

`LinkLauncher` therefore fires an `ACTION_VIEW` intent at Spotify, which it does act on. Because
Spotify's task already sits in the split-screen stack, this takes the dock's pane rather than the
whole screen, and `MainActivity` takes the pane back afterwards.

**The return waits for playback, not for a clock.** No fixed delay worked in testing: returning
too early stopped Spotify mid-startup and the link was lost outright, while a cold start can take
several seconds to even publish a media session. So the dock keeps watching the media session
while it is off screen and takes its pane back the moment a *different* track starts playing,
with a generous backstop in case nothing ever plays.

Two permissions make the return possible, and the dock degrades gracefully without the first:

- `SYSTEM_ALERT_WINDOW` ("display over other apps") — draws nothing. It is the one
  user-grantable exemption from Android's background-activity-launch restrictions. Without it,
  the return is silently dropped: Android accepts the request and no window is ever created.
- `REORDER_TASKS` — lets the dock call `moveTaskToFront`. The simpler
  `FLAG_ACTIVITY_REORDER_TO_FRONT` is not enough, because it reorders an activity *within its own
  task*, and the dock is already the top of its own task; what has to move is the whole task, to
  the top of the split-screen stack.

### Why containers need a `:play` suffix

A bare container URI **opens the page without playing it** — confirmed on-device:
`spotify:playlist:<id>` left Spotify with no media session at all, while the same id as
`spotify:playlist:<id>:play` started playing immediately. Single tracks start on their own, so
`SpotifyUri` adds the suffix only for albums, playlists and artists. Spotify builds its own
continuation queue off whatever it's given, so "keep playing songs like this one" needs nothing
extra from the dock.

### Why YouTube links are searched for, not opened

YouTube Music *can* be driven by the dock — it publishes a media session, and `MediaHub` will
attach to whichever supported player is playing. But launching it by intent dismisses split
screen entirely, unlike Spotify, and placing its task in the split beforehand does not fix this.
So a YouTube link is resolved instead, in `MusicResolver`:

1. YouTube's public **oEmbed** endpoint (keyless) gives the video's title and channel.
2. `MusicQuery` strips promotional furniture — `(Official Video)`, `| 4K Remaster`, `- Topic` —
   while deliberately keeping a `(From "…")` bracket, which is often the only thing telling two
   film songs apart.
3. Spotify's `/v1/search` returns the single best match, and that track plays.

The dock still *follows* YouTube Music if you start it yourself; it just never launches it.

### Shuffle

The status row carries a shuffle toggle, deliberately placed there rather than in the transport
row: a fourth control there would push the large play button off centre, and shuffle is a
set-once preference rather than a per-song action.

Shuffle does not exist in the framework media-session API at all — `android.media.session` has
no getter, setter, callback or constants for it. It lives only in the AndroidX compat layer,
which is the one reason `androidx.media` is a dependency: the dock keeps its framework
`MediaController` for everything else and builds a `MediaControllerCompat` over the same session
token purely for shuffle. The button is lit from what the player actually reports, never from
what the dock last asked for, and it hides itself entirely when a player doesn't advertise the
capability.

### Map destinations

`DestinationParser` takes, in order:

1. the `q` query parameter (`?q=Amwaj+Mall,+Prince+Faisal...` → `Amwaj Mall, Prince Faisal...`),
2. `@lat,lng` from a dropped-pin or `/place/.../@...` URL,
3. the trimmed raw text.

A missing `https://` is added, a markdown-wrapped link is unwrapped by the same URL scan, and
blank or `triggered` messages are ignored.

## Known limitations

- **No replay of missed messages.** The ntfy bridge only runs while the dock is on screen; a
  link sent while the tablet was off, locked, or mid-split-screen-transition is simply missed.
  This is a deliberate choice, not an oversight — a `since=` catch-up window was considered and
  left out.
- **The "display over other apps" permission is manual.** It can't be requested through the
  normal runtime-permission dialog; the dock's settings sheet links straight to the right toggle.
  Without it, music links still play, the dock just won't reclaim its pane automatically
  afterwards.
- **YouTube Music is control-only.** The dock will show and drive it if you open it yourself,
  but a shared YouTube link always plays through Spotify search, by design (see above).
- Apple Music and Amazon Music links are declined outright; neither has a workable keyless path
  to a Spotify search, and Amazon Music in particular exposes no usable metadata at all without
  one.

## Security and privacy notes

- The ntfy.sh topic and the Spotify client id/secret are treated as secrets: they live only in
  `SharedPreferences` on the tablet, are never written to the log, and are not part of this
  repository (see `.gitignore`).
- Only coarse, rounded location is ever used, and only to look up a temperature; it is never
  logged or sent anywhere but Open-Meteo.
- Anyone who knows your ntfy topic name can post to it, which is why step 2 above asks for a
  long, unguessable one rather than a short word.

## License

No license yet — haven't decided on one. Until I do, treat this as "look, don't reuse".
