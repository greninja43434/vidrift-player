package dev.galih.vidriftplayer

import dev.galih.vidriftplayer.data.WatchEntry
import dev.galih.vidriftplayer.data.WatchRules
import dev.galih.vidriftplayer.data.formatPlaybackTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class TimeFormatTest {

    @Test
    fun formatsMinutesAndHoursLikeThePlayer() {
        assertEquals("0:00", formatPlaybackTime(0.0))
        assertEquals("0:05", formatPlaybackTime(5.0))
        assertEquals("1:05", formatPlaybackTime(65.0))
        assertEquals("59:59", formatPlaybackTime(3599.0))
        assertEquals("1:00:00", formatPlaybackTime(3600.0))
        assertEquals("2:28:08", formatPlaybackTime(8888.0))
        assertEquals("0:00", formatPlaybackTime(-10.0))
        assertEquals("0:00", formatPlaybackTime(Double.NaN))
    }

    @Test
    fun resumeRulesSkipTrivialProgressAndCredits() {
        assertEquals(0.0, WatchRules.resumeAt(4.9, 600.0), 0.0)
        assertEquals(5.0, WatchRules.resumeAt(5.0, 600.0), 0.0)
        assertEquals(0.0, WatchRules.resumeAt(591.0, 600.0), 0.0) // only 9s left
        assertEquals(590.0, WatchRules.resumeAt(590.0, 600.0), 0.0)
        assertEquals(0.0, WatchRules.resumeAt(30.0, 0.0), 0.0)
        assertEquals(0.0, WatchRules.resumeAt(Double.NaN, 600.0), 0.0)
    }

    @Test
    fun watchEntryExposesClampedProgress() {
        val entry = WatchEntry(
            key = "tmdb:27205",
            baseUrl = "https://embed.vidrift.net/embed/movie/27205",
            title = "Inception",
            subtitle = "Movie",
            currentTime = 300.0,
            duration = 600.0,
            updatedAt = 1L
        )
        assertEquals(0.5f, entry.progress, 0.0001f)
        assertTrue(entry.isResumable)
        assertEquals(300.0, entry.resumeAt, 0.0)

        val finished = entry.copy(currentTime = 598.0)
        assertFalse(finished.isResumable)
        assertEquals(0.0, finished.resumeAt, 0.0)
    }
}
