package dev.galih.vidriftplayer.ui

import androidx.annotation.DrawableRes
import dev.galih.vidriftplayer.R
import dev.galih.vidriftplayer.data.EmbedParseResult
import dev.galih.vidriftplayer.data.EmbedUrlParser
import dev.galih.vidriftplayer.data.PlaybackTarget
import dev.galih.vidriftplayer.data.WatchEntry
import java.util.Locale
import kotlin.math.ceil
import kotlin.math.floor

enum class HomeChip(val label: String) {
    TRENDING("Trending"),
    MOVIES("Movies"),
    SERIES("Series"),
    ANIME("Anime")
}

enum class CatalogKind { MOVIE, SERIES, ANIME }

/**
 * A curated title that can be played straight from the home screen. Backdrops
 * are bundled with the APK, so the artwork-led rows work immediately and offline.
 */
data class CatalogItem(
    val id: String,
    val title: String,
    val meta: String,
    val year: Int,
    val kind: CatalogKind,
    @param:DrawableRes val backdropRes: Int,
    val target: PlaybackTarget
)

object Catalog {
    private fun item(
        id: String,
        title: String,
        meta: String,
        year: Int,
        kind: CatalogKind,
        @DrawableRes backdropRes: Int,
        embedUrl: String,
        playerSubtitle: String
    ): CatalogItem {
        val parsed = EmbedUrlParser.parse(embedUrl)
        check(parsed is EmbedParseResult.Success) { "Invalid catalog embed URL: $embedUrl" }
        return CatalogItem(
            id = id,
            title = title,
            meta = meta,
            year = year,
            kind = kind,
            backdropRes = backdropRes,
            target = parsed.target.copy(title = title, subtitle = playerSubtitle)
        )
    }

    /**
     * Ten curated, searchable titles. The first block is taken from the
     * Vidrift docs/homepage picks (the homepage list is deliberately limited to
     * ids the embed's BigBang server is known to hold); the last three are
     * additional well-known TMDB titles for a fuller "More for you" rail.
     * Dune was removed because Vidrift's homepage notes it left their picks on
     * 2026-12-16 after a takedown/blocklist change.
     */
    val items: List<CatalogItem> = listOf(
        item(
            id = "inception",
            title = "Inception",
            meta = "Film",
            year = 2010,
            kind = CatalogKind.MOVIE,
            backdropRes = R.drawable.art_inception,
            embedUrl = "https://embed.vidrift.net/embed/movie/27205",
            playerSubtitle = "Movie"
        ),
        item(
            id = "rings_of_power",
            title = "The Rings of Power",
            meta = "Series · S1 E1",
            year = 2022,
            kind = CatalogKind.SERIES,
            backdropRes = R.drawable.art_rings_of_power,
            embedUrl = "https://embed.vidrift.net/embed/tv/84773/1/1",
            playerSubtitle = "Season 1 · Episode 1"
        ),
        item(
            id = "attack_on_titan",
            title = "Attack on Titan",
            meta = "Series · S1 E1",
            year = 2013,
            kind = CatalogKind.SERIES,
            backdropRes = R.drawable.art_attack_on_titan,
            embedUrl = "https://embed.vidrift.net/embed/tv/1429/1/1",
            playerSubtitle = "Season 1 · Episode 1"
        ),
        item(
            id = "one_piece",
            title = "One Piece",
            meta = "Anime · Ep 150",
            year = 1999,
            kind = CatalogKind.ANIME,
            backdropRes = R.drawable.art_one_piece,
            embedUrl = "https://embed.vidrift.net/embed/anilist/21/150",
            playerSubtitle = "Anime · Episode 150"
        ),
        item(
            id = "fight_club",
            title = "Fight Club",
            meta = "Film",
            year = 1999,
            kind = CatalogKind.MOVIE,
            backdropRes = R.drawable.art_fight_club,
            embedUrl = "https://embed.vidrift.net/embed/movie/550",
            playerSubtitle = "Movie"
        ),
        item(
            id = "demon_slayer",
            title = "Demon Slayer",
            meta = "Anime · S1 E1",
            year = 2019,
            kind = CatalogKind.ANIME,
            backdropRes = R.drawable.art_demon_slayer,
            embedUrl = "https://embed.vidrift.net/embed/tv/85937/1/1",
            playerSubtitle = "Season 1 · Episode 1"
        ),
        item(
            id = "sintel",
            title = "Sintel",
            meta = "Film",
            year = 2010,
            kind = CatalogKind.MOVIE,
            backdropRes = R.drawable.art_sintel,
            embedUrl = "https://embed.vidrift.net/embed/movie/45745",
            playerSubtitle = "Movie"
        ),
        item(
            id = "interstellar",
            title = "Interstellar",
            meta = "Film",
            year = 2014,
            kind = CatalogKind.MOVIE,
            backdropRes = R.drawable.art_interstellar,
            embedUrl = "https://embed.vidrift.net/embed/movie/157336",
            playerSubtitle = "Movie"
        ),
        item(
            id = "stranger_things",
            title = "Stranger Things",
            meta = "Series · S1 E1",
            year = 2016,
            kind = CatalogKind.SERIES,
            backdropRes = R.drawable.art_stranger_things,
            embedUrl = "https://embed.vidrift.net/embed/tv/66732/1/1",
            playerSubtitle = "Season 1 · Episode 1"
        ),
        item(
            id = "the_last_of_us",
            title = "The Last of Us",
            meta = "Series · S1 E1",
            year = 2023,
            kind = CatalogKind.SERIES,
            backdropRes = R.drawable.art_last_of_us,
            embedUrl = "https://embed.vidrift.net/embed/tv/100088/1/1",
            playerSubtitle = "Season 1 · Episode 1"
        )
    )

    private val byId: Map<String, CatalogItem> = items.associateBy { it.id }

    /** Case-insensitive title search; every whitespace-separated token must match. */
    fun search(query: String, items: List<CatalogItem> = this.items): List<CatalogItem> {
        val tokens = query.trim().lowercase().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (tokens.isEmpty()) return items
        return items.filter { item ->
            val title = item.title.lowercase()
            tokens.all { token -> title.contains(token) }
        }
    }

    fun find(id: String): CatalogItem? = byId[id]

    val featuredIds: List<String> = listOf("inception", "rings_of_power", "attack_on_titan", "one_piece")

    /** Default top-row order on the TV home (matches the approved TV mock). */
    val tvTopRowIds: List<String> = listOf("rings_of_power", "inception", "attack_on_titan", "one_piece")

    /** Graceful "Start watching" fallback before anything has been played. */
    val startWatchingIds: List<String> = listOf("rings_of_power", "inception")
}

/**
 * One ready-to-render card. [id] is unique inside a row; [catalogId] links a
 * saved Continue Watching entry (possibly a later episode) back to its artwork.
 */
data class HomeCard(
    val id: String,
    val catalogId: String?,
    val title: String,
    val meta: String,
    @param:DrawableRes val backdropRes: Int?,
    val progress: Float?,
    val overlayLabel: String?,
    val target: PlaybackTarget,
    val initialKey: String?,
    val resumeAt: Double
)

data class ContinueFeed(
    val title: String,
    val cards: List<HomeCard>,
    val usedCatalogIds: Set<String>
)

data class TvRows(
    val continueTitle: String,
    val continueCards: List<HomeCard>,
    val moreCards: List<HomeCard>
)

/**
 * Pure feed builder for both the phone and TV homes. It turns saved history
 * into finished cards, falls back to curated art for untouched titles, and
 * keeps the two layouts consistent without duplicating selection rules.
 */
object HomeFeed {

    fun heroCards(entries: List<WatchEntry>, items: List<CatalogItem> = Catalog.items): List<HomeCard> =
        Catalog.featuredIds.mapNotNull { id ->
            items.firstOrNull { it.id == id }?.let { fromCatalog(it, entryForCatalog(it, entries)) }
        }

    fun phoneContinue(entries: List<WatchEntry>, items: List<CatalogItem> = Catalog.items): ContinueFeed {
        val saved = entries.filter { it.isResumable }.mapNotNull { fromEntry(it, items) }
        if (saved.isNotEmpty()) {
            return ContinueFeed(
                title = "Continue Watching",
                cards = saved,
                usedCatalogIds = saved.mapNotNull { it.catalogId }.toSet()
            )
        }
        val fallback = Catalog.startWatchingIds.mapNotNull { id ->
            items.firstOrNull { it.id == id }?.let { fromCatalog(it, entryForCatalog(it, entries), startCard = true) }
        }
        return ContinueFeed(
            title = "Start watching",
            cards = fallback,
            usedCatalogIds = fallback.mapNotNull { it.catalogId }.toSet()
        )
    }

    fun phoneMore(
        chip: HomeChip,
        entries: List<WatchEntry>,
        usedCatalogIds: Set<String>,
        items: List<CatalogItem> = Catalog.items
    ): List<HomeCard> {
        val available = items.filter { it.id !in usedCatalogIds }
        val filtered = available.filter { it.matchesChip(chip) }
        val chosen = filtered.ifEmpty { items.filter { it.matchesChip(chip) } }
        return chosen.map { fromCatalog(it, entryForCatalog(it, entries)) }
    }

    fun tvRows(entries: List<WatchEntry>, items: List<CatalogItem> = Catalog.items): TvRows {
        val saved = entries.filter { it.isResumable }.mapNotNull { fromEntry(it, items) }
        val row1 = saved.take(4).toMutableList()
        val used = row1.mapNotNull { it.catalogId }.toMutableSet()

        val fillOrder = (Catalog.tvTopRowIds + items.map { it.id }).distinct()
        for (id in fillOrder) {
            if (row1.size >= 4) break
            val item = items.firstOrNull { it.id == id } ?: continue
            if (item.id in used) continue
            row1 += fromCatalog(item, entryForCatalog(item, entries))
            used += item.id
        }

        val more = items.filter { it.id !in used }.take(4).map { item ->
            fromCatalog(item, entryForCatalog(item, entries))
        }
        return TvRows(
            continueTitle = if (saved.isEmpty()) "Start watching" else "Continue Watching",
            continueCards = row1,
            moreCards = more
        )
    }

    private fun CatalogItem.matchesChip(chip: HomeChip): Boolean = when (chip) {
        HomeChip.TRENDING -> true
        HomeChip.MOVIES -> kind == CatalogKind.MOVIE
        HomeChip.SERIES -> kind == CatalogKind.SERIES
        HomeChip.ANIME -> kind == CatalogKind.ANIME
    }

    /** A single catalog card with resume data, used by title search results. */
    fun cardForItem(item: CatalogItem, entries: List<WatchEntry>): HomeCard =
        fromCatalog(item, entryForCatalog(item, entries))

    private fun fromEntry(entry: WatchEntry, items: List<CatalogItem>): HomeCard? {
        val parsed = EmbedUrlParser.parse(entry.baseUrl) as? EmbedParseResult.Success ?: return null
        val match = items.firstOrNull { entryMatches(it, entry) }
        return HomeCard(
            id = "entry:${entry.key}",
            catalogId = match?.id,
            title = entry.title,
            meta = continueCaption(entry),
            backdropRes = match?.backdropRes,
            progress = entry.progress,
            overlayLabel = continueOverlay(entry),
            target = parsed.target.copy(title = entry.title, subtitle = entry.subtitle),
            initialKey = entry.key,
            resumeAt = entry.resumeAt
        )
    }

    private fun fromCatalog(
        item: CatalogItem,
        entry: WatchEntry?,
        startCard: Boolean = false
    ): HomeCard = HomeCard(
        id = "catalog:${item.id}",
        catalogId = item.id,
        title = item.title,
        meta = item.meta,
        backdropRes = item.backdropRes,
        progress = entry?.progress,
        overlayLabel = when {
            entry != null -> continueOverlay(entry)
            startCard -> item.meta
            else -> null
        },
        target = item.target,
        initialKey = entry?.key ?: item.target.knownKey,
        resumeAt = entry?.resumeAt ?: 0.0
    )

    private fun entryForCatalog(item: CatalogItem, entries: List<WatchEntry>): WatchEntry? =
        entries.firstOrNull { entryMatches(item, it) }

    private fun entryMatches(item: CatalogItem, entry: WatchEntry): Boolean {
        val cleanBase = entry.baseUrl.substringBefore('?')
        if (cleanBase == item.target.baseUrl) return true
        return entry.title.trim().equals(item.title, ignoreCase = true)
    }
}

// ---- Pure card-label helpers -------------------------------------------------

private val EPISODE_REGEX = Regex("""Episode\s+(\d+)""", RegexOption.IGNORE_CASE)

internal fun episodeNumber(subtitle: String): Int? =
    EPISODE_REGEX.find(subtitle)?.groupValues?.getOrNull(1)?.toIntOrNull()

internal fun remainingShort(seconds: Double): String {
    val totalMinutes = ceil(seconds.coerceAtLeast(0.0) / 60.0).toInt()
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 -> String.format(Locale.US, "%dh %02dm left", hours, minutes)
        totalMinutes > 0 -> "${totalMinutes}m left"
        else -> "<1m left"
    }
}

internal fun watchedShort(seconds: Double): String {
    val totalMinutes = floor(seconds.coerceAtLeast(0.0) / 60.0).toInt().coerceAtLeast(1)
    val hours = totalMinutes / 60
    val minutes = totalMinutes % 60
    return when {
        hours > 0 -> String.format(Locale.US, "%dh %02dm in", hours, minutes)
        else -> "${totalMinutes}m in"
    }
}

/** Label shown inside the phone Continue Watching thumbnail. */
internal fun continueOverlay(entry: WatchEntry): String {
    val episode = episodeNumber(entry.subtitle)
    return if (episode != null) {
        "Episode $episode · ${watchedShort(entry.currentTime)}"
    } else {
        remainingShort(entry.duration - entry.currentTime)
    }
}

/** One-line caption below Continue Watching / TV cards. */
internal fun continueCaption(entry: WatchEntry): String {
    val episode = episodeNumber(entry.subtitle)
    val remaining = remainingShort(entry.duration - entry.currentTime)
    return if (episode != null) "Episode $episode · $remaining" else "Film · $remaining"
}
