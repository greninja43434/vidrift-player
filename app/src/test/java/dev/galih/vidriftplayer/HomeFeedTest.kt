package dev.galih.vidriftplayer

import dev.galih.vidriftplayer.data.WatchEntry
import dev.galih.vidriftplayer.ui.Catalog
import dev.galih.vidriftplayer.ui.HomeChip
import dev.galih.vidriftplayer.ui.HomeFeed
import dev.galih.vidriftplayer.ui.continueCaption
import dev.galih.vidriftplayer.ui.continueOverlay
import dev.galih.vidriftplayer.ui.episodeNumber
import dev.galih.vidriftplayer.ui.remainingShort
import dev.galih.vidriftplayer.ui.watchedShort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class HomeFeedTest {

    private fun entry(
        key: String,
        baseUrl: String,
        title: String,
        subtitle: String,
        currentTime: Double,
        duration: Double,
        updatedAt: Long = 1L
    ) = WatchEntry(
        key = key,
        baseUrl = baseUrl,
        title = title,
        subtitle = subtitle,
        currentTime = currentTime,
        duration = duration,
        updatedAt = updatedAt
    )

    @Test
    fun catalogHasTenPlayableCuratedTitles() {
        assertEquals(10, Catalog.items.size)
        assertEquals(10, Catalog.items.map { it.id }.toSet().size)
        assertEquals(10, Catalog.items.map { it.target.baseUrl }.toSet().size)
        assertEquals(
            "https://embed.vidrift.net/embed/movie/27205",
            Catalog.find("inception")!!.target.baseUrl
        )
        assertEquals(
            "https://embed.vidrift.net/embed/anilist/21/150",
            Catalog.find("one_piece")!!.target.baseUrl
        )
        // Vidrift homepage picks added to the recommendations and search index.
        assertEquals("https://embed.vidrift.net/embed/movie/550", Catalog.find("fight_club")!!.target.baseUrl)
        assertEquals("https://embed.vidrift.net/embed/tv/85937/1/1", Catalog.find("demon_slayer")!!.target.baseUrl)
        assertEquals("https://embed.vidrift.net/embed/movie/45745", Catalog.find("sintel")!!.target.baseUrl)
        assertEquals(
            "https://embed.vidrift.net/embed/tv/100088/1/1",
            Catalog.find("the_last_of_us")!!.target.baseUrl
        )
        assertEquals("Inception", Catalog.find("inception")!!.target.title)
        assertEquals("Film", Catalog.find("inception")!!.meta)
        assertEquals(2010, Catalog.find("inception")!!.year)
        assertEquals("Anime · Ep 150", Catalog.find("one_piece")!!.meta)
        // Dune left Vidrift's homepage picks after the 2026-12-16 blocklist change.
        assertNull(Catalog.find("dune_part_two"))
        assertEquals(4, Catalog.featuredIds.size)
        assertEquals(4, Catalog.tvTopRowIds.size)
    }

    @Test
    fun labelHelpersMatchTheCardCopy() {
        assertEquals("1h 02m left", remainingShort(3720.0))
        assertEquals("53m left", remainingShort(53.0 * 60.0))
        assertEquals("19m left", remainingShort(18.2 * 60.0))
        assertEquals("<1m left", remainingShort(0.0))
        assertEquals("18m in", watchedShort(18.0 * 60.0))
        assertEquals("1h 02m in", watchedShort(62.0 * 60.0))
        assertEquals(1, episodeNumber("Season 1 · Episode 1"))
        assertEquals(150, episodeNumber("Anime · Episode 150"))
        assertNull(episodeNumber("Movie"))
        assertNull(episodeNumber("Anime film"))
    }

    @Test
    fun emptyPhoneHomeStartsWithStartWatchingAndMockOrder() {
        val continueFeed = HomeFeed.phoneContinue(emptyList())
        assertEquals("Start watching", continueFeed.title)
        assertEquals(listOf("rings_of_power", "inception"), continueFeed.cards.map { it.catalogId })
        assertEquals(listOf("Series · S1 E1", "Film"), continueFeed.cards.map { it.overlayLabel })
        assertTrue(continueFeed.cards.all { it.progress == null })
        assertTrue(continueFeed.cards.all { it.meta.isNotBlank() })

        val more = HomeFeed.phoneMore(HomeChip.TRENDING, emptyList(), continueFeed.usedCatalogIds)
        assertEquals(
            listOf(
                "attack_on_titan", "one_piece", "fight_club", "demon_slayer", "sintel",
                "interstellar", "stranger_things", "the_last_of_us"
            ),
            more.map { it.id.removePrefix("catalog:") }
        )
        assertNotNull(more.first().backdropRes)
    }

    @Test
    fun phoneChipsFilterMoreForYouWithNonEmptyFallback() {
        val used = setOf("rings_of_power", "inception")
        assertEquals(
            listOf("fight_club", "sintel", "interstellar"),
            HomeFeed.phoneMore(HomeChip.MOVIES, emptyList(), used).map { it.catalogId }
        )
        assertEquals(
            listOf("attack_on_titan", "stranger_things", "the_last_of_us"),
            HomeFeed.phoneMore(HomeChip.SERIES, emptyList(), used).map { it.catalogId }
        )
        assertEquals(
            listOf("one_piece", "demon_slayer"),
            HomeFeed.phoneMore(HomeChip.ANIME, emptyList(), used).map { it.catalogId }
        )
        // Titles already in the top row are not repeated; if every anime is used, fall back.
        assertEquals(
            listOf("demon_slayer"),
            HomeFeed.phoneMore(HomeChip.ANIME, emptyList(), used + "one_piece").map { it.catalogId }
        )
        assertEquals(
            listOf("one_piece", "demon_slayer"),
            HomeFeed.phoneMore(HomeChip.ANIME, emptyList(), used + "one_piece" + "demon_slayer").map { it.catalogId }
        )
    }

    @Test
    fun emptyTvHomeFillsBothRowsInMockOrder() {
        val rows = HomeFeed.tvRows(emptyList())
        assertEquals("Start watching", rows.continueTitle)
        assertEquals(
            listOf("rings_of_power", "inception", "attack_on_titan", "one_piece"),
            rows.continueCards.map { it.catalogId }
        )
        assertEquals(
            listOf("fight_club", "demon_slayer", "sintel", "interstellar"),
            rows.moreCards.map { it.catalogId }
        )
        assertTrue(rows.continueCards.all { it.progress == null })
    }

    @Test
    fun savedEntriesBecomeContinueCardsWithResumeData() {
        val saved = entry(
            key = "tmdb:84773:1:1",
            baseUrl = "https://embed.vidrift.net/embed/tv/84773/1/1",
            title = "The Rings of Power",
            subtitle = "Season 1 · Episode 1",
            currentTime = 600.0,
            duration = 3600.0,
            updatedAt = 10L
        )
        val feed = HomeFeed.phoneContinue(listOf(saved))
        assertEquals("Continue Watching", feed.title)
        assertEquals(1, feed.cards.size)
        val card = feed.cards.single()
        assertEquals("entry:tmdb:84773:1:1", card.id)
        assertEquals("rings_of_power", card.catalogId)
        assertEquals("Episode 1 · 50m left", card.meta)
        assertEquals("Episode 1 · 10m in", card.overlayLabel)
        assertEquals(600.0, card.resumeAt, 0.0)
        assertEquals("tmdb:84773:1:1", card.initialKey)
        assertEquals(600f / 3600f, card.progress!!, 0.0001f)
        assertNotNull(card.backdropRes)
        assertEquals(saved.key, card.target.knownKey)

        val hero = HomeFeed.heroCards(listOf(saved)).first { it.catalogId == "rings_of_power" }
        assertEquals(600.0, hero.resumeAt, 0.0)
        assertEquals("tmdb:84773:1:1", hero.initialKey)
    }

    @Test
    fun tvRowsPutSavedCardsFirstAndFillWithoutDuplicates() {
        val rings = entry(
            key = "tmdb:84773:1:1",
            baseUrl = "https://embed.vidrift.net/embed/tv/84773/1/1",
            title = "The Rings of Power",
            subtitle = "Season 1 · Episode 1",
            currentTime = 1800.0,
            duration = 3600.0,
            updatedAt = 20L
        )
        val inception = entry(
            key = "tmdb:27205",
            baseUrl = "https://embed.vidrift.net/embed/movie/27205",
            title = "Inception",
            subtitle = "Movie",
            currentTime = 3000.0,
            duration = 6000.0,
            updatedAt = 10L
        )
        val rows = HomeFeed.tvRows(listOf(rings, inception))
        assertEquals("Continue Watching", rows.continueTitle)
        assertEquals(4, rows.continueCards.size)
        assertEquals("entry:tmdb:84773:1:1", rows.continueCards[0].id)
        assertEquals("entry:tmdb:27205", rows.continueCards[1].id)
        assertEquals("rings_of_power", rows.continueCards[0].catalogId)
        assertEquals("inception", rows.continueCards[1].catalogId)
        assertEquals(listOf("attack_on_titan", "one_piece"), rows.continueCards.drop(2).map { it.catalogId })
        assertEquals(
            listOf("fight_club", "demon_slayer", "sintel", "interstellar"),
            rows.moreCards.map { it.catalogId }
        )
        assertEquals("Episode 1 · 30m left", rows.continueCards[0].meta)
        assertEquals("Film · 50m left", rows.continueCards[1].meta)
        assertEquals(0.5f, rows.continueCards[0].progress!!, 0.0001f)
        assertNull(rows.continueCards[2].progress)
        // No title appears in both rows.
        val topIds = rows.continueCards.mapNotNull { it.catalogId }.toSet()
        assertTrue(rows.moreCards.none { it.catalogId in topIds })
    }

    @Test
    fun arbitrarySavedLinksGetFallbackArtAndStillFillTheTvRows() {
        val custom = entry(
            key = "tmdb:999999",
            baseUrl = "https://embed.vidrift.net/embed/movie/999999",
            title = "Custom Film",
            subtitle = "Movie",
            currentTime = 300.0,
            duration = 6000.0
        )
        val feed = HomeFeed.phoneContinue(listOf(custom))
        val card = feed.cards.single()
        assertNull(card.catalogId)
        assertNull(card.backdropRes)
        assertEquals("Film · 1h 35m left", card.meta)
        assertEquals("1h 35m left", card.overlayLabel)
        assertTrue(feed.usedCatalogIds.isEmpty())

        val rows = HomeFeed.tvRows(listOf(custom))
        assertEquals("entry:tmdb:999999", rows.continueCards.first().id)
        assertNull(rows.continueCards.first().backdropRes)
        assertEquals(
            listOf("rings_of_power", "inception", "attack_on_titan"),
            rows.continueCards.drop(1).map { it.catalogId }
        )
        assertEquals(listOf("one_piece", "fight_club", "demon_slayer", "sintel"), rows.moreCards.map { it.catalogId })
        assertFalse(rows.moreCards.any { it.catalogId == "rings_of_power" })
    }

    @Test
    fun laterEpisodesAndAniListRedirectsKeepTheCatalogArtwork() {
        val ringsEpisode2 = entry(
            key = "tmdb:84773:1:2",
            baseUrl = "https://embed.vidrift.net/embed/tv/84773/1/2",
            title = "The Rings of Power",
            subtitle = "Season 1 · Episode 2",
            currentTime = 120.0,
            duration = 3500.0
        )
        val onePiece = entry(
            key = "tmdb:37854:2:4",
            baseUrl = "https://embed.vidrift.net/embed/tv/37854/2/4?dub=1",
            title = "One Piece",
            subtitle = "Anime · Episode 4",
            currentTime = 60.0,
            duration = 1400.0
        )
        val feed = HomeFeed.phoneContinue(listOf(ringsEpisode2, onePiece))
        assertEquals("rings_of_power", feed.cards[0].catalogId)
        assertNotNull(feed.cards[0].backdropRes)
        assertEquals("Episode 2 · 57m left", feed.cards[0].meta)
        assertEquals("one_piece", feed.cards[1].catalogId)
        assertNotNull(feed.cards[1].backdropRes)
        assertEquals("Episode 4 · 23m left", feed.cards[1].meta)
        assertEquals("Episode 4 · 1m in", feed.cards[1].overlayLabel)
    }

    @Test
    fun twoSavedEpisodesOfTheSameShowStayDistinct() {
        val ep1 = entry(
            key = "tmdb:84773:1:1",
            baseUrl = "https://embed.vidrift.net/embed/tv/84773/1/1",
            title = "The Rings of Power",
            subtitle = "Season 1 · Episode 1",
            currentTime = 100.0,
            duration = 3600.0,
            updatedAt = 2L
        )
        val ep2 = entry(
            key = "tmdb:84773:1:2",
            baseUrl = "https://embed.vidrift.net/embed/tv/84773/1/2",
            title = "The Rings of Power",
            subtitle = "Season 1 · Episode 2",
            currentTime = 200.0,
            duration = 3500.0,
            updatedAt = 3L
        )
        val rows = HomeFeed.tvRows(listOf(ep2, ep1))
        assertEquals(listOf("entry:tmdb:84773:1:2", "entry:tmdb:84773:1:1"), rows.continueCards.take(2).map { it.id })
        assertEquals(listOf("rings_of_power", "rings_of_power"), rows.continueCards.take(2).map { it.catalogId })
        assertFalse(rows.continueCards.drop(2).any { it.catalogId == "rings_of_power" })
        assertFalse(rows.moreCards.any { it.catalogId == "rings_of_power" })
    }

    @Test
    fun searchMatchesTitlesByNameNotUrls() {
        assertEquals(10, Catalog.search("").size)
        assertEquals(10, Catalog.search("   ").size)
        assertEquals(listOf("inception"), Catalog.search("inception").map { it.id })
        assertEquals(listOf("inception"), Catalog.search("  INCEP ").map { it.id })
        assertEquals(listOf("attack_on_titan"), Catalog.search("attack").map { it.id })
        assertEquals(listOf("rings_of_power"), Catalog.search("rings power").map { it.id })
        assertEquals(listOf("fight_club"), Catalog.search("FIGHT").map { it.id })
        assertEquals(listOf("demon_slayer"), Catalog.search("demon").map { it.id })
        assertEquals(
            listOf("rings_of_power", "the_last_of_us"),
            Catalog.search("the").map { it.id }
        )
        assertTrue(Catalog.search("movie/27205").isEmpty())
        assertTrue(Catalog.search("dune").isEmpty())
        assertTrue(Catalog.search("zzzz").isEmpty())
    }

    @Test
    fun cardForItemCarriesSavedResumePosition() {
        val saved = entry(
            key = "tmdb:84773:1:1",
            baseUrl = "https://embed.vidrift.net/embed/tv/84773/1/1",
            title = "The Rings of Power",
            subtitle = "Season 1 · Episode 1",
            currentTime = 420.0,
            duration = 3600.0
        )
        val card = HomeFeed.cardForItem(Catalog.find("rings_of_power")!!, listOf(saved))
        assertEquals("catalog:rings_of_power", card.id)
        assertEquals(420.0, card.resumeAt, 0.0)
        assertEquals("tmdb:84773:1:1", card.initialKey)
        // Search rows keep the catalog caption; resume data and overlay still reflect progress.
        assertEquals("Series · S1 E1", card.meta)
        assertEquals("Episode 1 · 7m in", card.overlayLabel)
    }
}
