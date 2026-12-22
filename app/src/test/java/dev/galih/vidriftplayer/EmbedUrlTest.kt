package dev.galih.vidriftplayer

import dev.galih.vidriftplayer.data.EmbedParseResult
import dev.galih.vidriftplayer.data.EmbedUrlParser
import dev.galih.vidriftplayer.data.MediaKind
import dev.galih.vidriftplayer.data.PlaybackUrls
import dev.galih.vidriftplayer.data.watchKeyFromEvent
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class EmbedUrlTest {

    private fun success(raw: String) =
        (EmbedUrlParser.parse(raw) as EmbedParseResult.Success).target

    private fun failure(raw: String) =
        EmbedUrlParser.parse(raw) as EmbedParseResult.Failure

    @Test
    fun parsesMovieAndNormalisesLegacyHost() {
        val fromNet = success("https://embed.vidrift.net/embed/movie/27205")
        assertEquals("https://embed.vidrift.net/embed/movie/27205", fromNet.baseUrl)
        assertEquals("Inception", fromNet.title)
        assertEquals("Movie", fromNet.subtitle)
        assertEquals(MediaKind.MOVIE, fromNet.kind)
        assertEquals("27205", fromNet.externalId)
        assertEquals("tmdb:27205", fromNet.knownKey)

        val fromLegacy = success("http://embed.vidrift.in/embed/movie/27205?autoplay=0&title=My%20Movie#ignored")
        assertEquals("https://embed.vidrift.net/embed/movie/27205?autoplay=0&title=My%20Movie", fromLegacy.baseUrl)
        assertEquals("My Movie", fromLegacy.title)
    }

    @Test
    fun acceptsMissingSchemeAndTrimsWhitespace() {
        val target = success("  embed.vidrift.net/embed/tv/84773/1/1  ")
        assertEquals("https://embed.vidrift.net/embed/tv/84773/1/1", target.baseUrl)
        assertEquals("The Rings of Power", target.title)
        assertEquals("Season 1 · Episode 1", target.subtitle)
        assertEquals("tmdb:84773:1:1", target.knownKey)
    }

    @Test
    fun stripsAppManagedParametersButKeepsCustomOnes() {
        val target = success(
            "https://embed.vidrift.net/embed/tv/84773/1/1?exit=1&hide=cast,pip&sub=es&brandColor=%2300d1b2"
        )
        assertEquals(
            "https://embed.vidrift.net/embed/tv/84773/1/1?sub=es&brandColor=%2300d1b2",
            target.baseUrl
        )
        assertEquals(1, target.season)
        assertEquals(1, target.episode)
        assertEquals("Attack on Titan", success("https://embed.vidrift.net/embed/tv/1429/1/1").title)
    }

    @Test
    fun parsesAniListWithEpisodeAndAnimeFilmWithoutEpisode() {
        val anime = success("https://embed.vidrift.net/embed/anilist/21/150")
        assertEquals("https://embed.vidrift.net/embed/anilist/21/150", anime.baseUrl)
        assertEquals("One Piece", anime.title)
        assertEquals("Anime · Episode 150", anime.subtitle)
        assertEquals(MediaKind.ANILIST, anime.kind)
        assertEquals(150, anime.episode)
        assertNull(anime.season)
        assertNull(anime.knownKey)

        val film = success("https://embed.vidrift.net/embed/anilist/16498")
        assertEquals("https://embed.vidrift.net/embed/anilist/16498", film.baseUrl)
        assertEquals("Attack on Titan", film.title)
        assertEquals("Anime film", film.subtitle)
        assertNull(film.episode)
    }

    @Test
    fun fallsBackToReadableNamesForUnknownTitles() {
        assertEquals("Movie #999999", success("https://embed.vidrift.net/embed/movie/999999").title)
        assertEquals("TV series #999999", success("https://embed.vidrift.net/embed/tv/999999/2/3").title)
        assertEquals("Anime #999999", success("https://embed.vidrift.net/embed/anilist/999999/4").title)
    }

    @Test
    fun rejectsBadInputWithHelpfulFailures() {
        val badInputs = listOf(
            "",
            "   ",
            "https://vidrift.net/embed/movie/27205",
            "https://evil.example/embed/movie/27205",
            "https://embed.vidrift.net/watch/movie/27205",
            "https://embed.vidrift.net/embed/movie/abc",
            "https://embed.vidrift.net/embed/movie/0",
            "https://embed.vidrift.net/embed/movie/27205/extra",
            "https://embed.vidrift.net/embed/tv/84773/1",
            "https://embed.vidrift.net/embed/tv/84773/x/1",
            "https://embed.vidrift.net/embed/tv/84773/1/0",
            "https://embed.vidrift.net/embed/anilist/21/1/extra",
            "ftp://embed.vidrift.net/embed/movie/27205"
        )
        badInputs.forEach { input ->
            val result = EmbedUrlParser.parse(input)
            assertTrue("Expected failure for '$input', got $result", result is EmbedParseResult.Failure)
            assertTrue((result as EmbedParseResult.Failure).message.isNotBlank())
        }
        assertTrue(failure("").message.contains("Paste"))
        assertTrue(failure("https://vidrift.net/embed/movie/27205").message.contains("embed.vidrift.net"))
    }

    @Test
    fun buildsTargetsFromIdFields() {
        val movie = EmbedUrlParser.fromFields(MediaKind.MOVIE, "27205")
        assertEquals(
            "https://embed.vidrift.net/embed/movie/27205",
            (movie as EmbedParseResult.Success).target.baseUrl
        )

        val tv = EmbedUrlParser.fromFields(MediaKind.TV, "84773", seasonText = "2", episodeText = "3")
        val tvTarget = (tv as EmbedParseResult.Success).target
        assertEquals("https://embed.vidrift.net/embed/tv/84773/2/3", tvTarget.baseUrl)
        assertEquals("Season 2 · Episode 3", tvTarget.subtitle)

        val seasonZero = EmbedUrlParser.fromFields(MediaKind.TV, "84773", seasonText = "0", episodeText = "1")
        assertTrue(seasonZero is EmbedParseResult.Success)

        val anime = EmbedUrlParser.fromFields(MediaKind.ANILIST, "21", episodeText = "150")
        assertEquals(
            "https://embed.vidrift.net/embed/anilist/21/150",
            (anime as EmbedParseResult.Success).target.baseUrl
        )

        assertTrue(EmbedUrlParser.fromFields(MediaKind.MOVIE, "") is EmbedParseResult.Failure)
        assertTrue(EmbedUrlParser.fromFields(MediaKind.MOVIE, "abc") is EmbedParseResult.Failure)
        assertTrue(EmbedUrlParser.fromFields(MediaKind.TV, "84773", seasonText = "", episodeText = "1") is EmbedParseResult.Failure)
        assertTrue(EmbedUrlParser.fromFields(MediaKind.ANILIST, "21", episodeText = "0") is EmbedParseResult.Failure)
    }

    @Test
    fun playbackUrlAddsExitAndHidesFullscreenWhileMergingExistingHideList() {
        assertEquals(
            "https://embed.vidrift.net/embed/anilist/21/150?dub=1&exit=1&hide=cast,fullscreen",
            PlaybackUrls.forPlayer("https://embed.vidrift.net/embed/anilist/21/150?dub=1&hide=cast")
        )
        val once = PlaybackUrls.forPlayer("https://embed.vidrift.net/embed/movie/27205")
        assertEquals("https://embed.vidrift.net/embed/movie/27205?exit=1&hide=fullscreen", once)
        assertEquals(once, PlaybackUrls.forPlayer("https://embed.vidrift.net/embed/movie/27205?hide=fullscreen&exit=1"))
    }

    @Test
    fun rebuildsEpisodeUrlWithCanonicalPathAndKeepsQuery() {
        assertEquals(
            "https://embed.vidrift.net/embed/tv/84773/2/3?sub=es",
            PlaybackUrls.rebuildEpisodeUrl(
                "https://embed.vidrift.net/embed/anilist/21/150?sub=es",
                "84773",
                2,
                3
            )
        )
    }

    @Test
    fun watchKeyFollowsDocumentedEventShape() {
        assertEquals("tmdb:27205", watchKeyFromEvent("27205", "movie", null, null))
        assertEquals("tmdb:84773:1:2", watchKeyFromEvent("84773", "tv", 1, 2))
        assertEquals("tmdb:999", watchKeyFromEvent("999", "tv", null, null))
        assertNull(watchKeyFromEvent(null, "tv", 1, 2))
        assertNull(watchKeyFromEvent("  ", "tv", 1, 2))
    }
}
