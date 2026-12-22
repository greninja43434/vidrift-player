package dev.galih.vidriftplayer.data

import android.content.Context
import androidx.core.content.edit
import org.json.JSONArray
import org.json.JSONObject

object WatchRules {
    /** Matches Vidrift's first progress message; shorter sessions are not worth resuming. */
    const val MIN_PROGRESS_SECONDS = 5.0

    /** Do not resume if only the credits are left; the home screen hides such entries. */
    const val MIN_REMAINING_SECONDS = 10.0

    fun resumeAt(currentTime: Double, duration: Double): Double {
        if (!currentTime.isFinite() || !duration.isFinite()) return 0.0
        if (currentTime < MIN_PROGRESS_SECONDS || duration <= 0.0) return 0.0
        return if (duration - currentTime >= MIN_REMAINING_SECONDS) currentTime else 0.0
    }
}

data class WatchEntry(
    val key: String,
    val baseUrl: String,
    val title: String,
    val subtitle: String,
    val currentTime: Double,
    val duration: Double,
    val updatedAt: Long
) {
    val resumeAt: Double get() = WatchRules.resumeAt(currentTime, duration)
    val isResumable: Boolean get() = resumeAt > 0.0
    val progress: Float
        get() = if (duration > 0.0) (currentTime / duration).toFloat().coerceIn(0f, 1f) else 0f
}

interface WatchStore {
    fun record(entry: WatchEntry)
    fun remove(key: String)
}

/**
 * Tiny SharedPreferences-backed watch history. A single JSON array keeps the
 * storage dependency-free and easy to inspect on-device.
 */
class WatchRepository(context: Context) : WatchStore {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    @Synchronized
    fun entries(): List<WatchEntry> {
        val raw = prefs.getString(KEY_ENTRIES, null) ?: return emptyList()
        return try {
            val array = JSONArray(raw)
            buildList {
                for (index in 0 until array.length()) {
                    val item = array.optJSONObject(index) ?: continue
                    val entry = item.toEntry() ?: continue
                    add(entry)
                }
            }.sortedByDescending { it.updatedAt }
        } catch (_: Exception) {
            emptyList()
        }
    }

    @Synchronized
    fun find(key: String): WatchEntry? = entries().firstOrNull { it.key == key }

    @Synchronized
    fun latestForBaseUrl(baseUrl: String): WatchEntry? =
        entries().firstOrNull { it.baseUrl == baseUrl && it.isResumable }

    @Synchronized
    override fun record(entry: WatchEntry) {
        if (entry.key.isBlank() || entry.baseUrl.isBlank()) return
        val updated = buildList {
            add(entry)
            entries().forEach { existing -> if (existing.key != entry.key) add(existing) }
        }.sortedByDescending { it.updatedAt }.take(MAX_ENTRIES)
        write(updated)
    }

    @Synchronized
    override fun remove(key: String) {
        val current = entries()
        val remaining = current.filterNot { it.key == key }
        if (remaining.size != current.size) write(remaining)
    }

    @Synchronized
    fun clear() {
        prefs.edit { remove(KEY_ENTRIES) }
    }

    private fun write(entries: List<WatchEntry>) {
        val array = JSONArray()
        entries.forEach { array.put(it.toJson()) }
        prefs.edit { putString(KEY_ENTRIES, array.toString()) }
    }

    private fun WatchEntry.toJson(): JSONObject = JSONObject().apply {
        put("key", key)
        put("baseUrl", baseUrl)
        put("title", title)
        put("subtitle", subtitle)
        put("currentTime", currentTime)
        put("duration", duration)
        put("updatedAt", updatedAt)
    }

    private fun JSONObject.toEntry(): WatchEntry? {
        val key = optString("key", "").takeIf { it.isNotBlank() } ?: return null
        val baseUrl = optString("baseUrl", "").takeIf { it.isNotBlank() } ?: return null
        val currentTime = optDouble("currentTime").takeIf { it.isFinite() && it >= 0.0 } ?: return null
        val duration = optDouble("duration").takeIf { it.isFinite() && it > 0.0 } ?: return null
        return WatchEntry(
            key = key,
            baseUrl = baseUrl,
            title = optString("title", "").ifBlank { "Untitled" },
            subtitle = optString("subtitle", "").ifBlank { "Video" },
            currentTime = currentTime.coerceAtMost(duration),
            duration = duration,
            updatedAt = optLong("updatedAt", 0L)
        )
    }

    private companion object {
        const val PREFS_NAME = "vidrift_watch_history"
        const val KEY_ENTRIES = "entries_v1"
        const val MAX_ENTRIES = 20
    }
}
