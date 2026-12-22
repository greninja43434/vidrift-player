# VidRift Player

A Netflix-style Android media player built around the [Vidrift embed API](https://vidrift.net/docs#quickstart). Search movies and TV shows by name — live via TMDB + AniList, or from the bundled catalog when offline — watch in a full-screen embedded player, and pick up where you left off. No login, no account.

It is designed first for phones and also adapts to Android TV / TV boxes with a remote.

![VidRift Player TV banner](docs/tv-banner.png)

> Unofficial classroom project. Not affiliated with Vidrift or TMDB. Video is served by the embedded Vidrift player.

## What it does

- **Global search by movie or show name** — a real search dialog (phone & TV) shows instant local matches, then live **TMDB** (movies + TV) and **AniList** (anime, no key) results with remote posters. Tapping a result builds the matching Vidrift embed URL and plays it. Arbitrary links stay one tap away under **“Have a direct link or ID? Play from a link.”**
- **Netflix-style phone home** — greeting, blue filter chips (Trending / Movies / Series / Anime), a looping backdrop carousel with side peeks and dots, Continue Watching cards with progress and labels, More for you, and a floating bottom dock. No login or account surface.
- **Android TV home** — the approved 4×2 grid: greeting top-left, search pill top-right, Continue Watching row with captions, More for you artwork tiles with in-card captions, a clear blue D-pad focus ring, and remote transport keys.
- **Real movie artwork** — ten bundled 780×439 TMDB backdrops (Inception, The Rings of Power, Attack on Titan, One Piece, Fight Club, Demon Slayer, Sintel, Interstellar, Stranger Things, The Last of Us). Unknown pasted links get a calm branded gradient fallback.
- **Play any Vidrift embed** — direct-link mode supports all three documented shapes:
  - `https://embed.vidrift.net/embed/movie/{tmdb_id}`
  - `https://embed.vidrift.net/embed/tv/{tmdb_id}/{season}/{episode}`
  - `https://embed.vidrift.net/embed/anilist/{anilist_id}/{episode}`
  - Also accepts the legacy `embed.vidrift.in` host (normalised to `.net`), links without `https://`, and AniList film links without an episode.
- **Build a link from an ID** — Movie (TMDB), TV (TMDB + season + episode), and Anime (AniList + episode). No API key needed.
- **Continue watching** — watches the player's `postMessage` events, saves progress on-device, and resumes the exact timestamp next time. Near-start rewind discards the stale spot, `vidrift:ended` clears it, and episode switches save under the new episode.
- **Full-screen player** — the iframe fills the whole display, system bars are hidden, the screen stays awake, and rotation does not reload the WebView. The in-player back arrow sends `vidrift:exit` and closes the player.

## APK

A debug-signed, installable build is kept at:

```text
dist/VidRiftPlayer-1.2.0-debug.apk
```

It is an Android 8.0+ (API 26) app. Android System WebView must support `WebMessageListener` (WebView 88 or newer — any updated device from the last several years).

```sh
# Phone (USB debugging enabled)
adb install -r dist/VidRiftPlayer-1.2.0-debug.apk

# Android TV box (accept the debugging prompt on the TV first)
adb connect <box-ip>:5555
adb install -r dist/VidRiftPlayer-1.2.0-debug.apk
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

## Catalog, search & recommendations

Vidrift's public API is **only** the iframe URL plus `postMessage` events; the docs expose no title-search or catalog endpoint. After re-reading the docs and inspecting Vidrift's homepage:

- “Finding TMDB ids” in the docs says IDs come from TMDB or the TMDB API. The homepage builds URLs from a hand-picked list (`PICKS`) of ids it knows the embed serves — currently **Inception, Fight Club, Sintel (open film), The Rings of Power, Attack on Titan, Demon Slayer**.
- The homepage's own `/api/tmdb?path=…` proxy only answers `tv/{id}` with season/episode counts; search, popular, and trending paths return HTTP 400. It is not a general TMDB proxy.
- The homepage notes **Dune left its picks on 2026-12-16** after a takedown/blocklist change, so Dune was removed from this app's recommendations.

The app therefore ships a **10-title on-device catalog**:

| Title | Type | Catalog source | Embed URL |
| --- | --- | --- | --- |
| Inception | Film | Vidrift docs + homepage | `/embed/movie/27205` |
| The Rings of Power | Series | Vidrift docs + homepage | `/embed/tv/84773/1/1` |
| Attack on Titan | Series | Vidrift docs + homepage | `/embed/tv/1429/1/1` |
| One Piece | Anime | Vidrift docs (AniList example) | `/embed/anilist/21/150` |
| Fight Club | Film | Vidrift homepage pick | `/embed/movie/550` |
| Demon Slayer | Anime | Vidrift homepage pick | `/embed/tv/85937/1/1` |
| Sintel | Film | Vidrift homepage pick (open film) | `/embed/movie/45745` |
| Interstellar | Film | Extra TMDB catalog title | `/embed/movie/157336` |
| Stranger Things | Series | Extra TMDB catalog title | `/embed/tv/66732/1/1` |
| The Last of Us | Series | Extra TMDB catalog title | `/embed/tv/100088/1/1` |

**Global search (TMDB + AniList):** from two characters onward, `SearchDialog` debounces typing and queries two metadata providers in parallel through `data/MetadataSearch.kt`:

- **TMDB `/search/multi`** for movies and TV — needs a free TMDB API key. Results map to `/embed/movie/{id}` or `/embed/tv/{id}/1/1` with a `w780` backdrop (or `w500` poster) from `image.tmdb.org`.
- **AniList GraphQL** for anime — public, no key. TV/series map to `/embed/anilist/{id}/1`; anime films map to `/embed/anilist/{id}` (no episode) as the docs specify.

Local catalog matches appear first (and instantly), then merged live results, de-duplicated by title + year. Remote posters load with Coil; saved resume positions are resolved by URL or key before playback. If either provider fails the other still shows; if both fail the dialog says live search is offline and keeps local matches. With no query, the 10-title local catalog is shown.

The TMDB key is read from the gitignored `local.properties` (`TMDB_API_KEY=...`) or the `TMDB_API_KEY` environment variable and baked into `BuildConfig` at build time. It is never committed. For a public production app, proxy TMDB through a small backend so the key is not extractable from the APK. This is the same metadata → search → Vidrift-embed pattern large streaming frontends use, without copying their catalogs or stream resolvers.

**Recommendations:** `HomeFeed` derives rows from saved history + catalog order; nothing is hardcoded as “in progress”.
- Phone: “Start watching” shows Rings of Power + Inception until something is played; after that, **Continue Watching** shows real saved entries. “More for you” holds the remaining catalog titles, filtered by the selected chip, and scrolls horizontally.
- TV: row 1 is saved entries first, filled out to four slots with the featured picks; row 2 is the next four catalog titles. Empty history shows “Start watching” instead of pretending there is progress.

## How it works

```text
MainActivity (Jetpack Compose)
      │
      ├─ HomeRoute ── PhoneHomeScreen / TvHomeScreen (artwork-led homes)
      │       │  tap/OK a card, or pick a SearchDialog result
      │       ▼
      │  PlaybackTarget + initial key + resume timestamp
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

### Home / UI layer

- `ui/HomeRoute.kt` — loads watch history on every `ON_RESUME`, builds feed rows, switches phone vs TV (TV UI mode or no touchscreen), hosts the search, direct-link and local-profile dialogs.
- `ui/HomeModels.kt` — `Catalog`, `HomeCard`, `HomeFeed`, label helpers and `Catalog.search()`. Pure logic, unit-tested.
- `ui/PhoneHomeScreen.kt` — looping `HorizontalPager` hero (both side peeks visible), chips, Continue Watching cards with runtime-generated labels + progress, More for you, floating dock.
- `ui/TvHomeScreen.kt` — 960×540 dp-style 4×2 grid, focus requester on the first Continue card, blue focus rings + 1.04 scale, search pill.
- `ui/SearchDialog.kt` — title search, focusable result rows, direct-link escape hatch.
- `ui/PlayLinkDialog.kt` — arbitrary embed URL / TMDB / AniList ID builder.
- `ui/ArtworkImage.kt` — bundled backdrop or fallback gradient with title initial.

### The embed shell (`app/src/main/assets/player.html`)

- Loads `src` from a query parameter after checking it is an exact `https://embed.vidrift.net` or `https://embed.vidrift.in` origin with an `/embed/` path.
- Adds `exit=1` and merges `fullscreen` into `hide` via `PlaybackUrls.forPlayer()`. The app window is already the full player surface, so the in-player fullscreen button is hidden and the player's own back arrow closes the Activity.
- Accepts only messages whose `event.origin` is the loaded embed origin and whose type starts with `vidrift:`.
- Sends `vidrift:resume` once on the first iframe load. Further iframe loads (the player swaps itself when changing episodes) only ask for fresh state, so an old resume point never jumps a new episode backwards.
- Keeps the documented iframe attributes: `allow="autoplay; fullscreen"`, `allowfullscreen`, `referrerpolicy="strict-origin-when-cross-origin"`, **no `sandbox`**, and a restrictive CSP allowing only the two embed origins in frames.

### Native bridge and security

- The bridge is a `WebViewCompat.addWebMessageListener` named `VidRiftBridge`, allowed **only** for `https://appassets.androidplatform.net`. The third-party iframe and its ads never receive a JavaScript bridge object.
- Incoming messages are also checked for `isMainFrame` and exact source origin.
- The local page is served by `WebViewAssetLoader`; file access is disabled, cleartext traffic disallowed, mixed content blocked, and Safe Browsing enabled.
- Main-frame navigations away from the local page open in the device browser; non-HTTP schemes are ignored.

### Resume / episode state machine (`PlaybackSession`)

| Player event | What the app does |
| --- | --- |
| `vidrift:state` | Learns identity (`tmdbId`, season, episode), duration, and pause state. |
| `vidrift:progress` | Saves current time + duration under `tmdb:<id>` or `tmdb:<id>:<season>:<episode>`. |
| `vidrift:paused` | Saves current time using the last known duration. Rewinding below 5 seconds removes the saved entry. |
| `vidrift:ended` | Removes that episode's saved position. |
| `vidrift:episode` | Switches key and rebuilds a canonical `/embed/tv/{id}/{season}/{episode}` URL (keeping custom query params), so Continue Watching reopens the right episode. |
| `vidrift:exit` | Closes the player. |

Android's Back gesture asks the player to pause first (`window.vidRiftPause()`), waits a short grace period for the paused event, and closes.

### Continue watching storage

`WatchRepository` keeps at most 20 entries as one JSON array in a private `SharedPreferences` file (`vidrift_watch_history`). History is excluded from Android cloud backup and device transfer. The home screen filters out entries with less than 10 seconds remaining.

## Android TV adaptation

The same APK runs on phones and TVs:

- Manifest declares `android.software.leanback` and `android.hardware.touchscreen` as **not required**, adds `LEANBACK_LAUNCHER`, and ships a blue/black 320×180 dp banner in all common densities.
- A device counts as “remote-first” when its UI mode is television **or** it reports no touchscreen (some generic TV boxes boot in normal UI mode).
- TV home layout: top bar (brand + greeting left, blue focusable search pill right), “Continue Watching”/“Start watching” row of four artwork cards with captions and blue progress bars, “More for you” row of four artwork tiles with in-tile captions, no login or bottom nav.
- Focus: initial focus lands on the first card in row 1; D-pad moves across cards and up to the search pill; cards and search pill scale and get a blue ring when focused. OK opens the card or the title search; Back returns.
- TV player keys are handled natively before WebView consumes them:

| Remote key | Action |
| --- | --- |
| OK / Enter / gamepad A / Start / Play-Pause | Toggle play/pause (`vidrift:play` / `vidrift:pause`) |
| Left / Right / Rewind / Fast-forward | Skip −10 s / +10 s (`vidrift:skip`) |
| Media Play / Media Pause | Explicit play / pause |
| Back | Pause, save, close the player |
| Up / Down / volume | Passed through to the system / WebView |

Because the in-player controls are a cross-origin web UI, D-pad OK/arrows are reserved for playback control once in the player. To use the in-player settings, quality, subtitle, or episode menus on a TV, use a mouse/air-mouse or touch; the player's own menus open normally.

## Vidrift API coverage

| Docs feature | Where it is used |
| --- | --- |
| Iframe quick start | `player.html` |
| Three URL shapes + legacy host | `EmbedUrlParser` |
| `title` etc. parameters | Kept when present in a pasted URL; catalog titles set their own title |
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

- **45 JVM unit tests pass** (`:app:testDebugUnitTest`):
  - `EmbedUrlTest` (10) — URL shapes, legacy host, scheme-less input, bad inputs, ID builder, playback URL merging, episode URL rebuild, key rules.
  - `HomeFeedTest` (12) — 10-title catalog, chip filters, Start watching fallback, saved Continue cards, TV 4×2 row filling without duplicates, arbitrary links fallback, later-episode/AniList artwork matching, title search (`Catalog.search`), resume data in search results, label helpers.
  - `MetadataSearchTest` (3) — TMDB movie/TV result parsing (ignoring people), AniList TV/film parsing with adult filter and title fallback, local-first merge/de-duplication.
  - `PlaybackSessionTest` (7) — progress, pause, rewind reset, ended, duration reset across episodes, AniList initial URL vs rebuilt later episodes, missing identity, per-episode completion.
  - `PlayerEventTest` (6) — payload parsing, numeric/string fields, nulls, garbage values.
  - `RemoteKeysTest` (4) — TV remote mapping, repeats, pass-through keys.
  - `TimeFormatTest` (3) — time formatting and resume thresholds.
- **`:app:assembleDebug` succeeds** (APK ~12 MB with ten bundled backdrops + Coil for live posters). `aapt2 dump badging` confirms the leanback launcher entry, TV banner, and optional touchscreen/leanback features.
- **Live metadata check:** the configured TMDB key returned HTTP 200 for `/search/multi?query=interstellar` (first result: Interstellar, movie 157336) and AniList GraphQL returned anime results for “demon slayer”; a temporary JVM live test exercised `MetadataSearch.search()` end to end and produced playable embed URLs.
- **`:app:lintDebug` reports 0 errors**; only newer-version suggestions for Gradle/Compose/AndroidX/test libraries remain.
- **Live browser smoke test of `player.html`** in headless Chromium via Playwright at 390×844 and 844×390: iframe loaded, state/autoplay flowed, `resume=45` applied, pause event carried a timestamp, and `vidRiftCommand('vidrift:skip', {seconds: 10})` skipped forward.
- **Physical phone check:** the artwork-led phone home (real backdrops, chips, hero, Continue/More rows) was installed over ADB and screenshot-checked on a Xiaomi phone (model `2412DPC0AG`, Android 16, Android System WebView 159). Embedded playback was manually confirmed working on the phone.

**Not yet checked on hardware:**
- The **1.2.0** build (global TMDB + AniList search, remote posters, local fallback) passes JVM tests, builds and lints, and both metadata APIs were exercised live from the build machine — but it has **not been installed on the phone yet** (the phone was unplugged). The live search dialog still needs a physical screenshot/tap review.
- The Android TV layout, D-pad focus, and remote keys have not been exercised on the ZTE ZXV10 B860H TV box because ADB reports it as `unauthorized` and its firmware version is unknown. If its firmware is older than Android 8.0 / WebView 88, installation will be rejected.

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
    data/MetadataSearch.kt             live TMDB + AniList search, parsers, merge
    player/PlayerActivity.kt           full-screen WebView + secure bridge
    player/RemoteControl.kt            TV remote key mapping
    ui/HomeRoute.kt                    state owner, phone/TV switch, dialogs
    ui/HomeModels.kt                   Catalog (10 titles), HomeFeed, search, labels
    ui/PhoneHomeScreen.kt              Netflix-style phone home
    ui/TvHomeScreen.kt                 4x2 Android TV home + D-pad focus
    ui/SearchDialog.kt                 search by movie/show name
    ui/PlayLinkDialog.kt               play arbitrary URL / build from ID
    ui/ArtworkImage.kt                 backdrop or gradient fallback
    ui/AppIcons.kt                     small vector icon set
    ui/theme/Theme.kt                  streaming-black + blue theme
  res/drawable-nodpi/art_*.jpg         ten TMDB backdrops (780x439)
  res/                                 launcher icon, TV banners, theme
app/src/test/java/...                  45 unit tests
docs/tv-banner.png                     banner preview
dist/VidRiftPlayer-1.2.0-debug.apk     installable debug build (gitignored)
```

## Known limitations

- **Live search depends on network + a TMDB key.** Without a key, TMDB results are skipped; AniList (anime) still works keyless and local matches always appear. Vidrift itself has no search API.
- Search returns a single movie result or a TV/anime **episode 1** target (AniList films use the film URL); the in-player episode drawer handles later episodes. AniList ids with no TMDB mapping can still 404 inside the embed, as the docs note.
- Remote artwork is used in search rows. Continue Watching / home rows for titles outside the 10-title catalog fall back to the gradient/title-initial artwork (the saved entry does not yet persist a remote image URL).
- The TMDB key is compiled into the debug APK via `BuildConfig`; fine for a personal/classroom build, but use a backend proxy before distributing publicly.
- Artwork is bundled for the ten catalog titles. Arbitrary pasted links use a gradient/title-initial fallback; the app does not scrape TMDB.
- The three extra catalog titles (Interstellar, Stranger Things, The Last of Us) are valid TMDB pages but were not on Vidrift's verified homepage picks; if a title fails to play in the embed, remove it from `Catalog.items`. Dune was deliberately left out after Vidrift's blocklist note.
- No offline download, PiP, cast, or native ExoPlayer controls: the Vidrift iframe is the player.
- Continue Watching can show multiple episodes of the same show, each with its own position.
- In-player menus on Android TV need a pointer/air-mouse; only playback transport keys are mapped to the D-pad.
- Public Vidrift embeds carry one ad per the docs; this app does not block or modify it.
- Content availability, regional restrictions, and usage rights are governed by Vidrift and the sources it embeds. Check with your school/teacher before submitting third-party content.

## Credits

- [Vidrift documentation](https://vidrift.net/docs) and Vidrift homepage picks for the embed API, message protocol and verified title IDs.
- TMDB for metadata and artwork. This product uses the TMDB API but is not endorsed or certified by TMDB.
- [AniList GraphQL](https://anilist.gitbook.io/anilist-apiv2-docs/) for keyless anime search.
- [Coil](https://coil-kt.github.io/coil/) for loading remote posters.
- Material Design icon path data (Apache 2.0) for the hand-picked icon set in `AppIcons.kt`.
- Jetpack Compose, AndroidX WebKit, and Kotlin.
