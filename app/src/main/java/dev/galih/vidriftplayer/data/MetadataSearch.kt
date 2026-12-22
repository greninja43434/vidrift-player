package dev.galih.vidriftplayer.data

import androidx.annotation.DrawableRes
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.coroutineScope
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/**
 * One search result row. Local catalog hits carry a bundled backdrop; live
 * TMDB / AniList hits carry a remote image URL and a target built from their id.
 */
data class SearchItem(
    val key: String,
    val title: String,
    val meta: String,
    val imageUrl: String?,
    @param:DrawableRes val backdropRes: Int?,
    val target: PlaybackTarget,
    val initialKey: String?,
    val resumeAt: Double
)

data class SearchOutcome(
    val tmdbItems: List<SearchItem>,
    val aniListItems: List<SearchItem>,
    val tmdbSucceeded: Boolean,
    val aniListSucceeded: Boolean
) {
    val anySucceeded: Boolean get() = tmdbSucceeded || aniListSucceeded
}

/**
 * Global title search built on top of public metadata APIs:
 *
 * - TMDB `/search/multi` for movies and TV (needs a free API key).
 * - AniList GraphQL for anime (no key required).
 *
 * Playback itself still goes through the Vidrift embed URLs documented at
 * https://vidrift.net/docs — those APIs only supply metadata/artwork.
 */
object MetadataSearch {
    private const val TMDB_BASE = "https://api.themoviedb.org/3/search/multi"
    private const val TMDB_IMAGE_BASE = "https://image.tmdb.org/t/p"
    private const val ANILIST_ENDPOINT = "https://graphql.anilist.co"
    private const val USER_AGENT = "VidRiftPlayer/1.1 (Android; classroom project)"
    private const val TIMEOUT_MS = 9_000
    private const val TMDB_LIMIT = 12
    private const val ANILIST_LIMIT = 10

    private const val ANILIST_QUERY = """
        query (${'$'}search: String) {
          Page(page: 1, perPage: 12) {
            media(search: ${'$'}search, type: ANIME, sort: SEARCH_MATCH) {
              id
              title { romaji english native }
              seasonYear
              format
              isAdult
              coverImage { large }
              bannerImage
            }
          }
        }
    """

    /** Runs TMDB and AniList in parallel; failures are isolated per provider. */
    suspend fun search(query: String, tmdbApiKey: String): SearchOutcome = coroutineScope {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) {
            return@coroutineScope SearchOutcome(emptyList(), emptyList(), false, false)
        }
        val key = tmdbApiKey.trim()
        val tmdbDeferred = if (key.isEmpty()) {
            null
        } else {
            async(Dispatchers.IO) { runCatching { fetchTmdb(cleanQuery, key) } }
        }
        val anilistDeferred = async(Dispatchers.IO) {
            runCatching { fetchAniList(cleanQuery) }
        }
        val tmdbResult = tmdbDeferred?.await()
        val anilistResult = anilistDeferred.await()
        SearchOutcome(
            tmdbItems = tmdbResult?.getOrDefault(emptyList()).orEmpty(),
            aniListItems = anilistResult.getOrDefault(emptyList()),
            tmdbSucceeded = tmdbResult?.isSuccess == true,
            aniListSucceeded = anilistResult.isSuccess
        )
    }

    // ---- TMDB -------------------------------------------------------------

    internal fun fetchTmdb(query: String, apiKey: String): List<SearchItem> {
        val v3Key = Regex("^[0-9a-fA-F]{32}$").matches(apiKey)
        val url = buildString {
            append(TMDB_BASE)
            append("?query=").append(encode(query))
            append("&include_adult=false&language=en-US&page=1")
            if (v3Key) append("&api_key=").append(encode(apiKey))
        }
        val headers = if (v3Key) emptyMap() else mapOf("Authorization" to "Bearer $apiKey")
        val body = httpGet(url, headers)
        val json = runCatching { JSONObject(body) }.getOrElse { error("TMDB returned invalid JSON") }
        if (json.has("status_code") && json.optInt("status_code") !in 200..299) {
            error("TMDB error ${json.optInt("status_code")}")
        }
        return parseTmdbResults(json)
    }

    internal fun parseTmdbResults(json: JSONObject): List<SearchItem> {
        val results = json.optJSONArray("results") ?: return emptyList()
        val items = ArrayList<SearchItem>()
        for (index in 0 until results.length()) {
            if (items.size >= TMDB_LIMIT) break
            val row = results.optJSONObject(index) ?: continue
            val mediaType = row.optString("media_type").lowercase(Locale.US)
            if (mediaType != "movie" && mediaType != "tv") continue
            val id = row.optLong("id")
            if (id <= 0L) continue
            val title = (if (mediaType == "movie") row.optString("title") else row.optString("name")).trim()
            if (title.isEmpty()) continue
            val date = if (mediaType == "movie") row.optString("release_date") else row.optString("first_air_date")
            val year = date.take(4).toIntOrNull()?.takeIf { it > 1800 }
            val imageUrl = tmdbImageUrl(row.stringOrNull("backdrop_path"), "w780")
                ?: tmdbImageUrl(row.stringOrNull("poster_path"), "w500")

            val parsed = when (mediaType) {
                "movie" -> EmbedUrlParser.parse("https://embed.vidrift.net/embed/movie/$id")
                else -> EmbedUrlParser.parse("https://embed.vidrift.net/embed/tv/$id/1/1")
            } as? EmbedParseResult.Success ?: continue
            val subtitle = if (mediaType == "movie") "Movie" else "Season 1 · Episode 1"
            val target = parsed.target.copy(title = title, subtitle = subtitle)
            val kindLabel = if (mediaType == "movie") "Film" else "Series"
            items += SearchItem(
                key = "tmdb:$mediaType:$id",
                title = title,
                meta = if (year != null) "$kindLabel · $year" else kindLabel,
                imageUrl = imageUrl,
                backdropRes = null,
                target = target,
                initialKey = target.knownKey,
                resumeAt = 0.0
            )
        }
        return items
    }

    private fun tmdbImageUrl(path: String?, size: String): String? {
        val clean = path?.trim()?.takeIf { it.startsWith("/") } ?: return null
        return "$TMDB_IMAGE_BASE/$size$clean"
    }

    // ---- AniList ----------------------------------------------------------

    internal fun fetchAniList(query: String): List<SearchItem> {
        val payload = JSONObject()
            .put("query", ANILIST_QUERY)
            .put("variables", JSONObject().put("search", query))
            .toString()
        val body = httpPostJson(ANILIST_ENDPOINT, payload)
        val json = runCatching { JSONObject(body) }.getOrElse { error("AniList returned invalid JSON") }
        return parseAniListResults(json)
    }

    internal fun parseAniListResults(json: JSONObject): List<SearchItem> {
        val media = json.optJSONObject("data")
            ?.optJSONObject("Page")
            ?.optJSONArray("media")
            ?: return emptyList()
        val items = ArrayList<SearchItem>()
        for (index in 0 until media.length()) {
            if (items.size >= ANILIST_LIMIT) break
            val row = media.optJSONObject(index) ?: continue
            if (row.optBoolean("isAdult", false)) continue
            val id = row.optLong("id")
            if (id <= 0L) continue
            val titleObj = row.optJSONObject("title")
            val title = (
                titleObj?.stringOrNull("english")
                    ?: titleObj?.stringOrNull("romaji")
                    ?: titleObj?.stringOrNull("native")
                )?.trim().orEmpty()
            if (title.isEmpty()) continue
            val year = row.optInt("seasonYear").takeIf { it > 1800 }
            val isMovie = row.optString("format").equals("MOVIE", ignoreCase = true)
            val embedPath = if (isMovie) "/embed/anilist/$id" else "/embed/anilist/$id/1"
            val parsed = EmbedUrlParser.parse("https://embed.vidrift.net$embedPath") as? EmbedParseResult.Success
                ?: continue
            val subtitle = if (isMovie) "Anime film" else "Anime · Episode 1"
            val target = parsed.target.copy(title = title, subtitle = subtitle)
            val imageUrl = row.optJSONObject("coverImage")?.stringOrNull("large")
                ?: row.stringOrNull("bannerImage")
            items += SearchItem(
                key = "anilist:$id",
                title = title,
                meta = when {
                    isMovie && year != null -> "Anime film · $year"
                    isMovie -> "Anime film"
                    year != null -> "Anime · $year"
                    else -> "Anime"
                },
                imageUrl = imageUrl,
                backdropRes = null,
                target = target,
                initialKey = null,
                resumeAt = 0.0
            )
        }
        return items
    }

    // ---- Shared HTTP ------------------------------------------------------

    private fun httpGet(url: String, headers: Map<String, String>): String {
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("User-Agent", USER_AGENT)
            headers.forEach { (name, value) -> setRequestProperty(name, value) }
        }
        return connection.useAndRead()
    }

    private fun httpPostJson(url: String, jsonBody: String): String {
        val bytes = jsonBody.toByteArray(Charsets.UTF_8)
        val connection = (URL(url).openConnection() as HttpURLConnection).apply {
            requestMethod = "POST"
            doOutput = true
            connectTimeout = TIMEOUT_MS
            readTimeout = TIMEOUT_MS
            setRequestProperty("Accept", "application/json")
            setRequestProperty("Content-Type", "application/json; charset=utf-8")
            setRequestProperty("User-Agent", USER_AGENT)
            setFixedLengthStreamingMode(bytes.size)
        }
        return connection.useAndRead { output -> output.write(bytes) }
    }

    private fun HttpURLConnection.useAndRead(writeBody: ((java.io.OutputStream) -> Unit)? = null): String {
        try {
            if (writeBody != null) {
                outputStream.use(writeBody)
            }
            val code = responseCode
            val stream = if (code in 200..299) inputStream else errorStream
            val body = stream?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }.orEmpty()
            if (code !in 200..299) error("HTTP $code")
            return body
        } finally {
            disconnect()
        }
    }

    private fun encode(value: String): String = URLEncoder.encode(value, "UTF-8")

    private fun JSONObject.stringOrNull(name: String): String? {
        if (!has(name) || isNull(name)) return null
        return opt(name)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
    }
}

/**
 * Merges local catalog hits with live results, keeping local hits first and
 * removing obvious duplicates by normalised title + year.
 */
fun mergeSearchResults(
    local: List<SearchItem>,
    outcome: SearchOutcome?,
    limit: Int = 24
): List<SearchItem> {
    if (outcome == null) return local.take(limit)
    val seen = HashSet<String>()
    val merged = ArrayList<SearchItem>()
    fun add(item: SearchItem) {
        if (merged.size >= limit) return
        val key = dedupeKey(item.title, item.meta)
        if (seen.add(key)) merged += item
    }
    local.forEach(::add)
    outcome.tmdbItems.forEach(::add)
    outcome.aniListItems.forEach(::add)
    return merged
}

private val NON_ALNUM = Regex("[^a-z0-9]+")
private val YEAR = Regex("\\b(19|20)\\d{2}\\b")

private fun dedupeKey(title: String, meta: String): String {
    val normalizedTitle = title.lowercase(Locale.US).replace(NON_ALNUM, " ").trim()
    val year = YEAR.find(meta)?.value.orEmpty()
    return "$normalizedTitle|$year"
}
