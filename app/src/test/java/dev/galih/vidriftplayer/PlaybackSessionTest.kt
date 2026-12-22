package dev.galih.vidriftplayer

import dev.galih.vidriftplayer.data.MediaKind
import dev.galih.vidriftplayer.data.PlaybackSession
import dev.galih.vidriftplayer.data.PlayerEvent
import dev.galih.vidriftplayer.data.WatchEntry
import dev.galih.vidriftplayer.data.WatchStore
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PlaybackSessionTest {

    private class FakeStore : WatchStore {
        val saved = linkedMapOf<String, WatchEntry>()
        var removals = 0

        override fun record(entry: WatchEntry) {
            saved[entry.key] = entry
        }

        override fun remove(key: String) {
            if (saved.remove(key) != null) removals++
        }
    }

    private fun state(
        tmdbId: String?,
        mediaType: String?,
        season: Int? = null,
        episode: Int? = null,
        time: Double = 0.0,
        duration: Double = 600.0
    ) = PlayerEvent(
        type = "vidrift:state",
        tmdbId = tmdbId,
        mediaType = mediaType,
        season = season,
        episode = episode,
        currentTime = time,
        duration = duration,
        paused = false
    )

    private fun progress(
        tmdbId: String?,
        mediaType: String?,
        time: Double,
        duration: Double?,
        season: Int? = null,
        episode: Int? = null
    ) = PlayerEvent(
        type = "vidrift:progress",
        tmdbId = tmdbId,
        mediaType = mediaType,
        season = season,
        episode = episode,
        currentTime = time,
        duration = duration
    )

    private fun paused(
        tmdbId: String?,
        mediaType: String?,
        time: Double,
        season: Int? = null,
        episode: Int? = null
    ) = PlayerEvent(
        type = "vidrift:paused",
        tmdbId = tmdbId,
        mediaType = mediaType,
        season = season,
        episode = episode,
        currentTime = time,
        paused = true
    )

    @Test
    fun savesProgressAndPausedPositionThenClearsOnEnded() {
        val store = FakeStore()
        var now = 1_000L
        val session = PlaybackSession(
            store = store,
            initialBaseUrl = "https://embed.vidrift.net/embed/movie/27205",
            initialTitle = "Inception",
            initialSubtitle = "Movie",
            kind = MediaKind.MOVIE,
            initialKey = "tmdb:27205",
            clock = { now }
        )

        assertFalse(session.onEvent(state("27205", "movie", duration = 600.0)))
        now = 2_000L
        assertFalse(session.onEvent(progress("27205", "movie", time = 45.0, duration = 600.0)))
        store.saved["tmdb:27205"]!!.let { entry ->
            assertEquals(45.0, entry.currentTime, 0.0)
            assertEquals(600.0, entry.duration, 0.0)
            assertEquals("Inception", entry.title)
            assertEquals("Movie", entry.subtitle)
            assertEquals("https://embed.vidrift.net/embed/movie/27205", entry.baseUrl)
            assertEquals(2_000L, entry.updatedAt)
        }

        // The paused event carries currentTime only; duration is remembered from state/progress.
        now = 3_000L
        assertFalse(session.onEvent(paused("27205", "movie", time = 52.5)))
        store.saved["tmdb:27205"]!!.let { entry ->
            assertEquals(52.5, entry.currentTime, 0.0)
            assertEquals(600.0, entry.duration, 0.0)
            assertEquals(3_000L, entry.updatedAt)
        }

        assertTrue(session.onEvent(PlayerEvent(type = "vidrift:exit", tmdbId = "27205", mediaType = "movie")))
        assertEquals(52.5, store.saved["tmdb:27205"]!!.currentTime, 0.0)

        assertFalse(session.onEvent(PlayerEvent(type = "vidrift:ended", tmdbId = "27205", mediaType = "movie")))
        assertNull(store.saved["tmdb:27205"])
    }

    @Test
    fun rewindingToStartRemovesStaleResumePosition() {
        val store = FakeStore()
        val session = PlaybackSession(
            store = store,
            initialBaseUrl = "https://embed.vidrift.net/embed/movie/27205",
            initialTitle = "Inception",
            initialSubtitle = "Movie",
            kind = MediaKind.MOVIE,
            initialKey = "tmdb:27205"
        )
        session.onEvent(state("27205", "movie"))
        session.onEvent(progress("27205", "movie", time = 40.0, duration = 600.0))
        assertTrue(store.saved.containsKey("tmdb:27205"))

        session.onEvent(paused("27205", "movie", time = 1.0))
        assertFalse(store.saved.containsKey("tmdb:27205"))

        session.onEvent(progress("27205", "movie", time = 4.99, duration = 600.0))
        assertFalse(store.saved.containsKey("tmdb:27205"))

        session.onEvent(progress("27205", "movie", time = 5.0, duration = 600.0))
        assertTrue(store.saved.containsKey("tmdb:27205"))
    }

    @Test
    fun ignoresProgressUntilDurationIsKnownOrIdentityIsKnown() {
        val store = FakeStore()
        val session = PlaybackSession(
            store = store,
            initialBaseUrl = "https://embed.vidrift.net/embed/anilist/21/150",
            initialTitle = "One Piece",
            initialSubtitle = "Anime · Episode 150",
            kind = MediaKind.ANILIST
        )

        // No tmdbId yet: identity cannot be derived safely.
        session.onEvent(progress(null, null, time = 30.0, duration = 1400.0))
        assertTrue(store.saved.isEmpty())

        // Identity arrives, but a paused event cannot invent a duration.
        session.onEvent(paused("999", "tv", time = 50.0, season = 2, episode = 3))
        assertTrue(store.saved.isEmpty())
        assertEquals("tmdb:999:2:3", session.currentKey)

        // Non-finite or zero durations are ignored too.
        session.onEvent(progress("999", "tv", time = 50.0, duration = 0.0, season = 2, episode = 3))
        session.onEvent(progress("999", "tv", time = 50.0, duration = Double.NaN, season = 2, episode = 3))
        assertTrue(store.saved.isEmpty())
    }

    @Test
    fun tvEpisodeSwitchRebuildsUrlAndSavesUnderNewKey() {
        val store = FakeStore()
        val session = PlaybackSession(
            store = store,
            initialBaseUrl = "https://embed.vidrift.net/embed/tv/84773/1/1",
            initialTitle = "The Rings of Power",
            initialSubtitle = "Season 1 · Episode 1",
            kind = MediaKind.TV,
            initialKey = "tmdb:84773:1:1"
        )

        session.onEvent(state("84773", "tv", season = 1, episode = 1, duration = 3600.0))
        session.onEvent(progress("84773", "tv", season = 1, episode = 1, time = 300.0, duration = 3600.0))
        assertEquals("tmdb:84773:1:1", store.saved.keys.single())

        // Up Next / episode drawer moved on inside the same iframe.
        session.onEvent(
            PlayerEvent(
                type = "vidrift:episode",
                tmdbId = "84773",
                mediaType = "tv",
                season = 1,
                episode = 2
            )
        )
        assertEquals("tmdb:84773:1:2", session.currentKey)
        assertEquals("https://embed.vidrift.net/embed/tv/84773/1/2", session.currentBaseUrl)
        assertEquals("Season 1 · Episode 2", session.currentSubtitle)

        // Duration from episode 1 must not be reused for episode 2.
        session.onEvent(paused("84773", "tv", season = 1, episode = 2, time = 12.0))
        assertEquals("tmdb:84773:1:2" in store.saved, false)

        session.onEvent(state("84773", "tv", season = 1, episode = 2, duration = 3500.0))
        session.onEvent(progress("84773", "tv", season = 1, episode = 2, time = 42.0, duration = 3500.0))
        assertEquals(2, store.saved.size)
        store.saved["tmdb:84773:1:2"]!!.let { entry ->
            assertEquals("https://embed.vidrift.net/embed/tv/84773/1/2", entry.baseUrl)
            assertEquals("Season 1 · Episode 2", entry.subtitle)
            assertEquals(42.0, entry.currentTime, 0.0)
            assertEquals(3500.0, entry.duration, 0.0)
        }
        // The previous episode stays available at its own saved time.
        assertEquals(300.0, store.saved["tmdb:84773:1:1"]!!.currentTime, 0.0)
    }

    @Test
    fun aniListStartsOnItsOwnUrlThenRebuildsForLaterEpisodes() {
        val store = FakeStore()
        val session = PlaybackSession(
            store = store,
            initialBaseUrl = "https://embed.vidrift.net/embed/anilist/21/150?dub=1",
            initialTitle = "One Piece",
            initialSubtitle = "Anime · Episode 150",
            kind = MediaKind.ANILIST
        )

        session.onEvent(state("999", "tv", season = 2, episode = 3, duration = 1400.0))
        assertEquals("tmdb:999:2:3", session.currentKey)
        assertEquals("https://embed.vidrift.net/embed/anilist/21/150?dub=1", session.currentBaseUrl)
        assertEquals("Anime · Episode 3", session.currentSubtitle)

        session.onEvent(progress("999", "tv", season = 2, episode = 3, time = 30.0, duration = 1400.0))
        assertEquals(
            "https://embed.vidrift.net/embed/anilist/21/150?dub=1",
            store.saved["tmdb:999:2:3"]!!.baseUrl
        )

        session.onEvent(
            PlayerEvent(
                type = "vidrift:episode",
                tmdbId = "999",
                mediaType = "tv",
                season = 2,
                episode = 4
            )
        )
        assertEquals("tmdb:999:2:4", session.currentKey)
        assertEquals("https://embed.vidrift.net/embed/tv/999/2/4?dub=1", session.currentBaseUrl)
        assertEquals("Anime · Episode 4", session.currentSubtitle)

        session.onEvent(state("999", "tv", season = 2, episode = 4, duration = 1400.0))
        session.onEvent(progress("999", "tv", season = 2, episode = 4, time = 19.0, duration = 1400.0))
        assertEquals("https://embed.vidrift.net/embed/tv/999/2/4?dub=1", store.saved["tmdb:999:2:4"]!!.baseUrl)

        // Navigating back to the episode the AniList URL opened restores that URL.
        session.onEvent(
            PlayerEvent(
                type = "vidrift:episode",
                tmdbId = "999",
                mediaType = "tv",
                season = 2,
                episode = 3
            )
        )
        assertEquals("https://embed.vidrift.net/embed/anilist/21/150?dub=1", session.currentBaseUrl)

        // A direct state report for the initial episode behaves the same way.
        session.onEvent(state("999", "tv", season = 2, episode = 3, duration = 1400.0))
        assertEquals("https://embed.vidrift.net/embed/anilist/21/150?dub=1", session.currentBaseUrl)
        assertEquals("Anime · Episode 3", session.currentSubtitle)
    }

    @Test
    fun unknownOrMissingIdentityDoesNotCrashOrOverwriteAnotherTitle() {
        val store = FakeStore()
        val session = PlaybackSession(
            store = store,
            initialBaseUrl = "https://embed.vidrift.net/embed/movie/27205",
            initialTitle = "Inception",
            initialSubtitle = "Movie",
            kind = MediaKind.MOVIE,
            initialKey = "tmdb:27205"
        )
        session.onEvent(state("27205", "movie", duration = 600.0))
        session.onEvent(progress("27205", "movie", time = 20.0, duration = 600.0))
        assertEquals(20.0, store.saved["tmdb:27205"]!!.currentTime, 0.0)

        // A message without tmdbId keeps the current identity and still saves time.
        session.onEvent(progress(null, null, time = 30.0, duration = 600.0))
        assertEquals(30.0, store.saved["tmdb:27205"]!!.currentTime, 0.0)

        // An unrelated unknown message type is ignored.
        assertFalse(session.onEvent(PlayerEvent(type = "vidrift:ui-hidden")))
        assertEquals(30.0, store.saved["tmdb:27205"]!!.currentTime, 0.0)
    }

    @Test
    fun endedRemovesOnlyTheEpisodeThatFinished() {
        val store = FakeStore()
        val session = PlaybackSession(
            store = store,
            initialBaseUrl = "https://embed.vidrift.net/embed/tv/84773/1/1",
            initialTitle = "The Rings of Power",
            initialSubtitle = "Season 1 · Episode 1",
            kind = MediaKind.TV,
            initialKey = "tmdb:84773:1:1"
        )
        session.onEvent(state("84773", "tv", season = 1, episode = 1, duration = 3600.0))
        session.onEvent(progress("84773", "tv", season = 1, episode = 1, time = 3550.0, duration = 3600.0))

        session.onEvent(PlayerEvent(type = "vidrift:ended", tmdbId = "84773", mediaType = "tv", season = 1, episode = 1))
        assertFalse(store.saved.containsKey("tmdb:84773:1:1"))

        session.onEvent(PlayerEvent(type = "vidrift:episode", tmdbId = "84773", mediaType = "tv", season = 1, episode = 2))
        session.onEvent(state("84773", "tv", season = 1, episode = 2, duration = 3400.0))
        session.onEvent(progress("84773", "tv", season = 1, episode = 2, time = 25.0, duration = 3400.0))
        assertEquals(setOf("tmdb:84773:1:2"), store.saved.keys)
        assertEquals("Season 1 · Episode 2", store.saved["tmdb:84773:1:2"]!!.subtitle)
    }
}
