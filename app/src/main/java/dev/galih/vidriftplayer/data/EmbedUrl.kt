package dev.galih.vidriftplayer.data

import java.net.URI
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

enum class MediaKind { MOVIE, TV, ANILIST }

/**
 * Everything needed to launch and describe one embeddable title.
 *
 * [baseUrl] is the canonical, clean source URL. App-managed player parameters
 * (`exit`, `hide`) are added only when the player screen is opened.
 */
data class PlaybackTarget(
    val baseUrl: String,
    val title: String,
    val subtitle: String,
    val kind: MediaKind,
    val externalId: String,
    val season: Int? = null,
    val episode: Int? = null,
    val knownKey: String? = null
)

sealed interface EmbedParseResult {
    data class Success(val target: PlaybackTarget) : EmbedParseResult
    data class Failure(val message: String) : EmbedParseResult
}

/**
 * Parses the three documented Vidrift embed URL shapes:
 *
 * - https://embed.vidrift.net/embed/movie/{tmdb_id}
 * - https://embed.vidrift.net/embed/tv/{tmdb_id}/{season}/{episode}
 * - https://embed.vidrift.net/embed/anilist/{anilist_id}/{episode}
 *
 * The legacy `embed.vidrift.in` host is accepted and normalised to `.net`, so
 * the app always talks to one postMessage origin.
 */
object EmbedUrlParser {
    const val PUBLIC_HOST = "embed.vidrift.net"
    private const val LEGACY_HOST = "embed.vidrift.in"
    private val HOSTS = setOf(PUBLIC_HOST, LEGACY_HOST)
    private val ID_PATTERN = Regex("^[0-9]{1,12}$")
    private val MAX_ID = 2_000_000_000L

    fun parse(raw: String): EmbedParseResult {
        val input = raw.trim()
        if (input.isEmpty()) return EmbedParseResult.Failure("Paste a Vidrift embed URL first.")

        val candidate = when {
            input.startsWith("//") -> "https:$input"
            !input.contains("://") -> "https://$input"
            else -> input
        }

        val uri = try {
            URI(candidate)
        } catch (_: Exception) {
            return EmbedParseResult.Failure(INVALID_URL_MESSAGE)
        }

        val scheme = uri.scheme?.lowercase(Locale.US)
        if (scheme != "https" && scheme != "http") {
            return EmbedParseResult.Failure("Use an https:// Vidrift embed URL.")
        }
        val host = uri.host?.lowercase(Locale.US)
        if (host == null || host !in HOSTS) {
            return EmbedParseResult.Failure("Use an embed.vidrift.net link (embed.vidrift.in also works).")
        }
        if (uri.userInfo != null || (uri.port != -1 && uri.port != 443)) {
            return EmbedParseResult.Failure(INVALID_URL_MESSAGE)
        }

        val rawPath = uri.rawPath.orEmpty()
        val segments = rawPath.split('/').filter { it.isNotEmpty() }
        if (segments.firstOrNull() != "embed") {
            return EmbedParseResult.Failure("That is not a Vidrift embed path. Try /embed/movie/27205.")
        }

        val kind = when (segments.getOrNull(1)?.lowercase(Locale.US)) {
            "movie" -> MediaKind.MOVIE
            "tv" -> MediaKind.TV
            "anilist" -> MediaKind.ANILIST
            else -> return EmbedParseResult.Failure("Unsupported embed type. Use movie, tv, or anilist.")
        }

        val externalId: Long
        val season: Int?
        val episode: Int?
        val canonicalPath: String

        when (kind) {
            MediaKind.MOVIE -> {
                if (segments.size != 3) {
                    return EmbedParseResult.Failure("Movie links look like /embed/movie/{tmdb_id}.")
                }
                externalId = parseId(segments[2])
                    ?: return EmbedParseResult.Failure("The movie's TMDB ID must be a number.")
                season = null
                episode = null
                canonicalPath = "/embed/movie/$externalId"
            }

            MediaKind.TV -> {
                if (segments.size != 5) {
                    return EmbedParseResult.Failure("TV links look like /embed/tv/{tmdb_id}/{season}/{episode}.")
                }
                externalId = parseId(segments[2])
                    ?: return EmbedParseResult.Failure("The show's TMDB ID must be a number.")
                val parsedSeason = parseNumber(segments[3], min = 0, max = 999)
                    ?: return EmbedParseResult.Failure("Season must be a whole number from 0 to 999.")
                val parsedEpisode = parseNumber(segments[4], min = 1, max = 100_000)
                    ?: return EmbedParseResult.Failure("Episode must be a whole number from 1 to 100000.")
                season = parsedSeason
                episode = parsedEpisode
                canonicalPath = "/embed/tv/$externalId/$season/$episode"
            }

            MediaKind.ANILIST -> {
                if (segments.size != 3 && segments.size != 4) {
                    return EmbedParseResult.Failure("AniList links look like /embed/anilist/{id}/{episode}.")
                }
                externalId = parseId(segments[2])
                    ?: return EmbedParseResult.Failure("The AniList ID must be a number.")
                if (segments.size == 4) {
                    episode = parseNumber(segments[3], min = 1, max = 100_000)
                        ?: return EmbedParseResult.Failure("Episode must be a whole number from 1 to 100000.")
                } else {
                    // AniList anime films need no episode segment.
                    episode = null
                }
                season = null
                canonicalPath = if (episode == null) {
                    "/embed/anilist/$externalId"
                } else {
                    "/embed/anilist/$externalId/$episode"
                }
            }
        }

        val id = externalId.toString()
        val keptQuery = mutableListOf<String>()
        var explicitTitle: String? = null
        uri.rawQuery?.split('&')?.forEach { part ->
            if (part.isEmpty()) return@forEach
            val rawKey = part.substringBefore('=')
            val key = decode(rawKey)
            // These two are owned by the app shell and added by PlaybackUrls.forPlayer.
            if (key.equals("exit", ignoreCase = true) || key.equals("hide", ignoreCase = true)) {
                return@forEach
            }
            if (key.equals("title", ignoreCase = true)) {
                explicitTitle = decode(part.substringAfter('=', ""))
            }
            keptQuery += part
        }
        val query = keptQuery.joinToString("&")
        val baseUrl = buildString {
            append("https://").append(PUBLIC_HOST).append(canonicalPath)
            if (query.isNotEmpty()) append('?').append(query)
        }

        val catalogs = catalogTitle(kind, id)
        val title = explicitTitle
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(80)
            ?: catalogs
            ?: fallbackTitle(kind, id)

        val subtitle = when (kind) {
            MediaKind.MOVIE -> "Movie"
            MediaKind.TV -> "Season $season · Episode $episode"
            MediaKind.ANILIST -> if (episode == null) "Anime film" else "Anime · Episode $episode"
        }

        val knownKey = when (kind) {
            MediaKind.MOVIE -> "tmdb:$id"
            MediaKind.TV -> "tmdb:$id:$season:$episode"
            MediaKind.ANILIST -> null
        }

        return EmbedParseResult.Success(
            PlaybackTarget(
                baseUrl = baseUrl,
                title = title,
                subtitle = subtitle,
                kind = kind,
                externalId = id,
                season = season,
                episode = episode,
                knownKey = knownKey
            )
        )
    }

    /** Builds a URL from the "Build from ID" form and validates it through [parse]. */
    fun fromFields(
        kind: MediaKind,
        idText: String,
        seasonText: String = "",
        episodeText: String = ""
    ): EmbedParseResult {
        val id = idText.trim()
        val idLabel = when (kind) {
            MediaKind.MOVIE, MediaKind.TV -> "TMDB"
            MediaKind.ANILIST -> "AniList"
        }
        val parsedId = parseId(id)
            ?: return EmbedParseResult.Failure("$idLabel ID must be a positive number.")

        val url = when (kind) {
            MediaKind.MOVIE -> "https://$PUBLIC_HOST/embed/movie/$parsedId"
            MediaKind.TV -> {
                val season = parseNumber(seasonText.trim(), min = 0, max = 999)
                    ?: return EmbedParseResult.Failure("Season must be a whole number from 0 to 999.")
                val episode = parseNumber(episodeText.trim(), min = 1, max = 100_000)
                    ?: return EmbedParseResult.Failure("Episode must be a whole number from 1 to 100000.")
                "https://$PUBLIC_HOST/embed/tv/$parsedId/$season/$episode"
            }

            MediaKind.ANILIST -> {
                val episode = parseNumber(episodeText.trim(), min = 1, max = 100_000)
                    ?: return EmbedParseResult.Failure("Episode must be a whole number from 1 to 100000.")
                "https://$PUBLIC_HOST/embed/anilist/$parsedId/$episode"
            }
        }
        return parse(url)
    }

    private fun parseId(raw: String): Long? {
        if (!ID_PATTERN.matches(raw)) return null
        val value = raw.toLongOrNull() ?: return null
        return value.takeIf { it in 1..MAX_ID }
    }

    private fun parseNumber(raw: String, min: Int, max: Int): Int? {
        if (!ID_PATTERN.matches(raw)) return null
        val value = raw.toLongOrNull() ?: return null
        return value.takeIf { it in min.toLong()..max.toLong() }?.toInt()
    }

    private fun catalogTitle(kind: MediaKind, id: String): String? = when (kind) {
        MediaKind.MOVIE -> if (id == "27205") "Inception" else null
        MediaKind.TV -> when (id) {
            "84773" -> "The Rings of Power"
            "1429" -> "Attack on Titan"
            else -> null
        }

        MediaKind.ANILIST -> when (id) {
            "16498" -> "Attack on Titan"
            "21" -> "One Piece"
            else -> null
        }
    }

    private fun fallbackTitle(kind: MediaKind, id: String): String = when (kind) {
        MediaKind.MOVIE -> "Movie #$id"
        MediaKind.TV -> "TV series #$id"
        MediaKind.ANILIST -> "Anime #$id"
    }

    private const val INVALID_URL_MESSAGE =
        "That doesn't look like a valid URL. Try https://embed.vidrift.net/embed/movie/27205."
}

/** URL transformations applied only when handing a URL to the embedded player. */
object PlaybackUrls {
    /**
     * Adds the two parameters the full-screen app shell relies on:
     * `exit=1` (the in-player back arrow sends `vidrift:exit`) and
     * `hide=fullscreen` (the app window is already the full player surface).
     * Any controls the pasted URL already hid stay hidden.
     */
    fun forPlayer(baseUrl: String): String {
        val uri = runCatching { URI(baseUrl) }.getOrNull() ?: return baseUrl
        val kept = mutableListOf<String>()
        val hidden = linkedSetOf<String>()
        uri.rawQuery?.split('&')?.forEach { part ->
            if (part.isEmpty()) return@forEach
            val key = decode(part.substringBefore('='))
            when {
                key.equals("exit", ignoreCase = true) -> Unit
                key.equals("hide", ignoreCase = true) -> {
                    decode(part.substringAfter('=', ""))
                        .split(',')
                        .map { it.trim() }
                        .filter { it.isNotEmpty() }
                        .forEach { hidden += it }
                }

                else -> kept += part
            }
        }
        hidden += "fullscreen"
        kept += "exit=1"
        kept += "hide=" + encodeQueryValue(hidden.joinToString(","))
        val path = uri.rawPath.orEmpty().ifEmpty { "/" }
        return "https://${EmbedUrlParser.PUBLIC_HOST}$path?${kept.joinToString("&")}"
    }

    /**
     * When the in-player episode drawer or Up Next moves to another episode,
     * the iframe changes itself without changing its URL. Rebuild a canonical
     * TMDB episode URL for resume/history, keeping custom appearance params.
     */
    fun rebuildEpisodeUrl(originalBaseUrl: String, tmdbId: String, season: Int, episode: Int): String {
        val uri = runCatching { URI(originalBaseUrl) }.getOrNull()
        val path = "/embed/tv/$tmdbId/$season/$episode"
        val query = uri?.rawQuery?.takeIf { it.isNotEmpty() }
        return buildString {
            append("https://").append(EmbedUrlParser.PUBLIC_HOST).append(path)
            if (query != null) append('?').append(query)
        }
    }
}

/** Derives the stable continue-watching key used by the app from a player event. */
fun watchKeyFromEvent(
    tmdbId: String?,
    mediaType: String?,
    season: Int?,
    episode: Int?
): String? {
    val id = tmdbId?.trim()?.takeIf { it.isNotEmpty() } ?: return null
    return if (mediaType != "movie" && season != null && episode != null) {
        "tmdb:$id:$season:$episode"
    } else {
        "tmdb:$id"
    }
}

internal fun encodeQueryValue(value: String): String =
    URLEncoder.encode(value, "UTF-8")
        .replace("+", "%20")
        .replace("%2C", ",")

internal fun decode(value: String): String =
    runCatching { URLDecoder.decode(value, "UTF-8") }.getOrDefault(value)
