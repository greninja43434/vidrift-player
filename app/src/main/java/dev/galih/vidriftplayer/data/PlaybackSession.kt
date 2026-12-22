package dev.galih.vidriftplayer.data

/**
 * Translates Vidrift player events into watch-history updates.
 *
 * The class is deliberately free of Android types so the resume, episode-swap,
 * and completion rules can be unit tested on the JVM.
 */
class PlaybackSession(
    private val store: WatchStore,
    private val initialBaseUrl: String,
    private val initialTitle: String,
    initialSubtitle: String,
    private val kind: MediaKind,
    initialKey: String? = null,
    initialDuration: Double = 0.0,
    private val clock: () -> Long = System::currentTimeMillis
) {
    var currentKey: String? = initialKey
        private set
    var currentBaseUrl: String = initialBaseUrl
        private set
    var currentTitle: String = initialTitle
        private set
    var currentSubtitle: String = initialSubtitle
        private set

    /** Event key of the episode the URL originally loaded. */
    private var baseEventKey: String? = null

    /** Last known duration; `vidrift:paused` does not carry one. */
    private var duration: Double = initialDuration.takeIf { it.isFinite() && it > 0.0 } ?: 0.0

    /** Returns true when the player asked the app to close. */
    fun onEvent(event: PlayerEvent): Boolean {
        when (event.type) {
            TYPE_EXIT -> return true

            TYPE_STATE -> {
                applyIdentity(event)
                val reportedDuration = event.duration
                if (reportedDuration != null && reportedDuration > 0.0) duration = reportedDuration
            }

            TYPE_PROGRESS -> {
                val identityChanged = applyIdentity(event)
                val reportedDuration = event.duration
                if (reportedDuration != null && reportedDuration > 0.0) {
                    duration = reportedDuration
                } else if (identityChanged) {
                    duration = 0.0
                }
                persist(event.currentTime, duration)
            }

            TYPE_PAUSED -> {
                val identityChanged = applyIdentity(event)
                if (identityChanged) duration = 0.0
                persist(event.currentTime, duration)
            }

            TYPE_UNPAUSED -> {
                val identityChanged = applyIdentity(event)
                if (identityChanged) duration = 0.0
            }

            TYPE_EPISODE -> {
                val identityChanged = applyIdentity(event)
                if (identityChanged) duration = 0.0
            }

            TYPE_ENDED -> {
                applyIdentity(event)
                currentKey?.let(store::remove)
                duration = 0.0
            }
        }
        return false
    }

    /**
     * Keeps identity in sync with what is actually playing. Season 1 episode 1
     * of an AniList URL keeps its original URL; switching via the episode drawer
     * or Up Next rebuilds a canonical TMDB episode URL so Continue Watching can
     * reopen the right episode later.
     */
    private fun applyIdentity(event: PlayerEvent): Boolean {
        val tmdbId = event.tmdbId?.takeIf { it.isNotBlank() } ?: return false
        val mediaType = event.mediaType ?: inferMediaType(event) ?: return false
        val eventKey = watchKeyFromEvent(tmdbId, mediaType, event.season, event.episode) ?: return false
        if (baseEventKey == null) baseEventKey = eventKey

        val isEpisode = mediaType != "movie" && event.season != null && event.episode != null
        val eventSeason = event.season
        val eventEpisode = event.episode

        val nextBaseUrl = when {
            eventKey == baseEventKey -> initialBaseUrl
            isEpisode -> PlaybackUrls.rebuildEpisodeUrl(initialBaseUrl, tmdbId, eventSeason!!, eventEpisode!!)
            else -> initialBaseUrl
        }

        val nextSubtitle = when {
            isEpisode && kind == MediaKind.ANILIST -> "Anime · Episode $eventEpisode"
            isEpisode -> "Season $eventSeason · Episode $eventEpisode"
            kind == MediaKind.ANILIST && mediaType == "movie" -> "Anime film"
            mediaType == "movie" -> "Movie"
            else -> currentSubtitle
        }

        val changed = currentKey != eventKey
        currentKey = eventKey
        currentBaseUrl = nextBaseUrl
        currentSubtitle = nextSubtitle
        return changed
    }

    private fun inferMediaType(event: PlayerEvent): String? = when {
        event.mediaType != null -> event.mediaType
        event.season != null && event.episode != null -> "tv"
        event.duration != null || event.currentTime != null -> null
        else -> null
    }

    private fun persist(time: Double?, knownDuration: Double) {
        val key = currentKey ?: return
        if (time == null || !time.isFinite() || time < 0.0) return
        if (!knownDuration.isFinite() || knownDuration <= 0.0) return

        if (time < WatchRules.MIN_PROGRESS_SECONDS) {
            // Rewound to the beginning: do not resurrect an older saved position.
            store.remove(key)
            return
        }

        val clampedTime = time.coerceAtMost(knownDuration)
        store.record(
            WatchEntry(
                key = key,
                baseUrl = currentBaseUrl,
                title = currentTitle,
                subtitle = currentSubtitle,
                currentTime = clampedTime,
                duration = knownDuration,
                updatedAt = clock()
            )
        )
    }

    private companion object {
        const val TYPE_STATE = "vidrift:state"
        const val TYPE_PROGRESS = "vidrift:progress"
        const val TYPE_PAUSED = "vidrift:paused"
        const val TYPE_UNPAUSED = "vidrift:unpaused"
        const val TYPE_EPISODE = "vidrift:episode"
        const val TYPE_ENDED = "vidrift:ended"
        const val TYPE_EXIT = "vidrift:exit"
    }
}
