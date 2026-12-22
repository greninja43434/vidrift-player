# VidRift Player

An Android media-player app built around the [Vidrift embed API](https://vidrift.net/docs#quickstart). Paste an embed URL or build one from a TMDB / AniList ID, watch it in a full-screen embedded player, and pick up where you left off.

It is designed first for phones and also adapts to Android TV / TV boxes with a remote.

![VidRift Player TV banner](docs/tv-banner.png)

> Unofficial classroom project. Not affiliated with Vidrift or TMDB. Video is served by the embedded Vidrift player.

## What it does

- **Play an embed URL** — supports all three documented shapes:
  - `https://embed.vidrift.net/embed/movie/{tmdb_id}`
  - `https://embed.vidrift.net/embed/tv/{tmdb_id}/{season}/{episode}`
  - `https://embed.vidrift.net/embed/anilist/{anilist_id}/{episode}`
  - Also accepts the legacy `embed.vidrift.in` host (normalised to `.net`), links without `https://`, and AniList film links without an episode.
- **Build a link from an ID** — a little form for Movie (TMDB), TV (TMDB + season + episode), and Anime (AniList + episode). No API key is needed.
- **Quick picks** — Inception, The Rings of Power, Attack on Titan, and One Piece, all taken from the Vidrift docs.
- **Continue watching** — watches the player's `postMessage` events, saves progress on-device, and resumes the exact timestamp next time. Near-start rewind discards the stale spot, `vidrift:ended` clears it, and episode switches save under the new episode.
- **Full-screen player** — the iframe fills the whole display, system bars are hidden, the screen stays awake, and rotation does not reload the WebView. The in-player back arrow sends `vidrift:exit` and closes the player.
- **Android TV mode** — leanback launcher entry + banner, two-pane home layout on wide screens, visible D-pad focus rings, and remote-friendly playback keys.

## APK

A debug-signed, installable build is kept at:

```text
dist/VidRiftPlayer-1.0.0-debug.apk
```

It is an Android 8.0+ (API 26) app. Android System WebView must support `WebMessageListener` (WebView 88 or newer — any updated device from the last several years).

```sh
# Phone (USB debugging enabled)
adb install -r dist/VidRiftPlayer-1.0.0-debug.apk

# Android TV box (accept the debugging prompt on the TV first)
adb connect <box-ip>:5555
adb install -r dist/VidRiftPlayer-1.0.0-debug.apk
adb shell am start -n dev.galih.vidriftplayer/.MainActivity
```

On Android TV the app also appears in the leanback launcher under its banner.

## Build

Requirements: JDK 17+ (JDK 21 was used here), Android SDK platform 36, build-tools 35.0.0, and the Gradle wrapper (8.13).

```sh
export JAVA_HOME=/path/to/jdk
export ANDROID_HOME=/path/to/android-sdk
./gradlew --max-workers=2 :app:testDebugUnitTest :app:assembleDebug :app:lintDebug
```

On this machine specifically, `local.properties` points at the private SDK under `Projects/Tools/hyprdeck/android/.tools/sdk`, and the same folder has a JDK at `.tools/jdk`. That path is intentionally gitignored; change `local.properties` for another machine.

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`. For distribution, build a release variant signed with your own keystore.

## How it works

```text
MainActivity (Jetpack Compose home)
      │  selected PlaybackTarget + resume timestamp
      ▼
PlayerActivity (full-screen WebView)
      │  loads trusted local asset over an HTTPS origin
      ▼
https://appassets.androidplatform.net/assets/player.html
      │  <iframe src="https://embed.vidrift.net/embed/...">
      ▼
Vidrift player iframe
      │  postMessage("vidrift:*")            ▲ postMessage commands
      ▼                                      │
player.html ── WebMessageListener ──► PlayerActivity
                                      │
                                      ▼
                           PlaybackSession → WatchRepository
```

### The embed shell (`app/src/main/assets/player.html`)

- Loads `src` from a query parameter, after checking it is an exact `https://embed.vidrift.net` or `https://embed.vidrift.in` origin with an `/embed/` path.
- Adds `exit=1` and merges `fullscreen` into `hide` through `PlaybackUrls.forPlayer()`. The app window is already the full player surface, so the in-player fullscreen button is hidden and the player's own back arrow closes the Activity.
- Accepts only messages whose `event.origin` is the loaded embed origin and whose type starts with `vidrift:`.
- Sends `vidrift:resume` once on the first iframe load. Further iframe loads (the player swaps itself when changing episodes) only ask for fresh state, so an old resume point never jumps a new episode backwards.
- Keeps the iframe attributes from the docs: `allow="autoplay; fullscreen"`, `allowfullscreen`, `referrerpolicy="strict-origin-when-cross-origin"`, and **no `sandbox`**.
- Uses a restrictive CSP that only allows framing the two embed origins.

### Native bridge and security

- The bridge is a `WebViewCompat.addWebMessageListener` named `VidRiftBridge`, allowed **only** for the local asset origin `https://appassets.androidplatform.net`. The third-party iframe and its ads never receive a JavaScript bridge object.
- Incoming messages are also checked for `isMainFrame` and the exact source origin.
- The local page is served by `WebViewAssetLoader`; the rest of the WebView has file access disabled, cleartext traffic disallowed, mixed content blocked, and Safe Browsing enabled.
- Main-frame navigations away from the local page open in the device browser; non-HTTP schemes are ignored.

### Resume / episode state machine (`PlaybackSession`)

The rules live in plain Kotlin, outside Android, so they are unit tested:

| Player event | What the app does |
| --- | --- |
| `vidrift:state` | Learns identity (`tmdbId`, season, episode), duration, and pause state. |
| `vidrift:progress` | Saves current time + duration under `tmdb:<id>` or `tmdb:<id>:<season>:<episode>`. |
| `vidrift:paused` | Saves current time using the last known duration. Rewinding below 5 seconds removes the saved entry instead of keeping a stale one. |
| `vidrift:ended` | Removes that episode's saved position. |
| `vidrift:episode` | Switches to the new episode's key and rebuilds a canonical `/embed/tv/{id}/{season}/{episode}` base URL (keeping any custom query parameters), so **Continue watching** reopens the right episode. |
| `vidrift:exit` | Closes the player. |
| `vidrift:wont-play`, `vidrift:unreleased` | The iframe shows its own screen; no special handling is needed. |

For an AniList URL, the first episode keeps the AniList base URL. If the player moves to a later episode, the saved URL is rebuilt under TMDB so resume works for that episode too.

Android's Back gesture asks the player to pause first (`window.vidRiftPause()`), waits a short grace period for the paused event to arrive, and then closes.

### Continue watching storage

`WatchRepository` keeps at most 20 entries as one JSON array in a private `SharedPreferences` file (`vidrift_watch_history`). History is excluded from Android cloud backup and device transfer. The home screen filters out entries with less than 10 seconds remaining.

## Android TV adaptation

The same APK runs on phones and TVs:

- Manifest declares `android.software.leanback` and `android.hardware.touchscreen` as **not required**, adds `LEANBACK_LAUNCHER`, and ships a 320×180 dp banner in all common densities.
- A device counts as "remote-first" when its UI mode is television **or** it reports no touchscreen (some generic TV boxes boot in normal UI mode).
- Wide screens (≥ 840 dp) get a two-pane home: hero + link builder on the left, quick picks + continue watching on the right.
- All custom controls show a white/amber focus ring and scale slightly when focused. On TV, initial focus lands on the first quick pick; the home defaults to **Build from ID** because a TV has no useful clipboard.
- TV player keys are handled natively before WebView consumes them:

| Remote key | Action |
| --- | --- |
| OK / Enter / gamepad A / Start / Play-Pause | Toggle play/pause (`vidrift:play` / `vidrift:pause`) |
| Left / Right / Rewind / Fast-forward | Skip −10 s / +10 s (`vidrift:skip`) |
| Media Play / Media Pause | Explicit play / pause |
| Back | Pause, save, close the player |
| Up / Down / volume | Passed through to the system / WebView |

Because the in-player controls are a cross-origin web UI, D-pad OK/arrows are reserved for playback control. To use the in-player settings, quality, subtitle, or episode menus on a TV, use a mouse/air-mouse or touch; the player's own menus open normally.

## Vidrift API coverage

| Docs feature | Where it is used |
| --- | --- |
| Iframe quick start | `player.html` |
| Three URL shapes + legacy host | `EmbedUrlParser` |
| `title`, `brandColor`, `sub`, `autoplay`, `dub`, etc. | Kept when present in a pasted URL; numeric builder uses canonical defaults |
| `exit=1` | Added by `PlaybackUrls.forPlayer()` |
| `hide=fullscreen` | Merged into any existing `hide` list |
| `vidrift:get-state` | Sent on every iframe load |
| `vidrift:state` | Tracked by `PlaybackSession`; pause state also drives remote toggle |
| `vidrift:progress` / `paused` / `unpaused` | Saved / tracked |
| `vidrift:ended` | Clears saved position |
| `vidrift:episode` | Updates key + base URL and subtitle |
| `vidrift:resume` | Sent once on first iframe load when a resumable entry exists |
| `vidrift:exit` | Closes the player |
| `vidrift:play` / `pause` / `skip` | Sent from TV remote keys |

The app intentionally does not add `download=1`: new-tab downloads make little sense inside a single-screen WebView player.

## Verification

What has been checked on this machine:

- **30 JVM unit tests pass** (`:app:testDebugUnitTest`):
  - `EmbedUrlTest` (10) — all URL shapes, legacy host, scheme-less input, bad inputs, ID builder, playback URL merging, episode URL rebuild, key rules.
  - `PlaybackSessionTest` (7) — progress, pause, rewind reset, ended, duration reset across episodes, AniList initial URL vs rebuilt later episodes, missing identity, per-episode completion.
  - `PlayerEventTest` (6) — full state payload, numeric/string fields, nulls, garbage values, unknown types.
  - `RemoteKeysTest` (4) — TV remote mapping, repeats, pass-through keys.
  - `TimeFormatTest` (3) — time formatting and resume thresholds.
- **`:app:assembleDebug` succeeds**; APK is about 11 MB. `aapt2 dump badging` confirms the leanback launcher entry, TV banner, and optional touchscreen/leanback features.
- **`:app:lintDebug` reports 0 errors**; the only remaining warnings are newer-version suggestions for Gradle/Compose/AndroidX/test libraries.
- **Live browser smoke test of `player.html`** in headless Chromium via Playwright at 390×844 and 844×390:
  - the iframe loaded, the player UI rendered, and state/autoplay messages flowed;
  - `resume=45` was applied (playback started at 45 s, then progress arrived at 50 s, 55 s, …);
  - pausing produced `vidrift:paused` with a timestamp;
  - the TV command hook (`vidRiftCommand('vidrift:skip', {seconds: 10})`) skipped forward as expected.
- **Physical phone check:** installed over ADB on a Xiaomi phone (model `2412DPC0AG`, Android 16, Android System WebView 159). The home screen rendered correctly, and the embedded playback was manually confirmed working on the phone.

**Still pending on a physical device:** the Android TV layout, D-pad focus, and remote keys have not yet been exercised on the ZTE ZXV10 B860H TV box because ADB reports it as `unauthorized` and its firmware version is unknown. An automated on-device resume test was tried but not completed because this Xiaomi build blocks simulated ADB input; the resume logic is covered by JVM tests and the browser smoke test instead. If the TV box firmware is older than Android 8.0 / WebView 88, installation will be rejected; the APK targets Android 8+ phones.

## Project layout

```text
app/src/main/
  AndroidManifest.xml                  phone + TV declarations
  assets/player.html                   trusted local iframe shell
  java/dev/galih/vidriftplayer/
    MainActivity.kt                    Compose entry point
    data/EmbedUrl.kt                   parser, target model, URL transforms, keys
    data/PlayerEvent.kt               vidrift:* JSON parsing
    data/PlaybackSession.kt            resume/episode/ended state machine
    data/WatchRepository.kt            SharedPreferences history
    data/TimeFormat.kt                 m:ss / h:mm:ss formatting
    player/PlayerActivity.kt           full-screen WebView + secure bridge
    player/RemoteControl.kt            TV remote key mapping
    ui/HomeScreen.kt                   Compose home (phone + TV layouts)
    ui/AppIcons.kt                     small vector icon set
    ui/theme/Theme.kt                  dark cinematic theme
  res/                                 launcher icon, TV banners, theme
app/src/test/java/...                  30 unit tests
docs/tv-banner.png                     banner preview
dist/VidRiftPlayer-1.0.0-debug.apk     installable debug build (gitignored)
```

## Known limitations

- No offline download, PiP, cast, or native ExoPlayer controls: the Vidrift iframe is the player.
- Unknown titles without a `title` parameter or a built-in catalog match show a readable fallback such as `Movie #999999`; the app does not scrape TMDB metadata.
- Continue Watching can show multiple episodes of the same show, each with its own position.
- In-player menus on Android TV need a pointer/air-mouse; only playback transport keys are mapped to the D-pad.
- Public Vidrift embeds carry one ad per the docs; this app does not block or modify it.
- Content availability, regional restrictions, and usage rights are governed by Vidrift and the sources it embeds. Check with your school/teacher before submitting third-party content.

## Credits

- [Vidrift documentation](https://vidrift.net/docs) for the embed API and message protocol.
- Material Design icon path data (Apache 2.0) for the small hand-picked icon set in `AppIcons.kt`.
- Jetpack Compose, AndroidX WebKit, and Kotlin.
