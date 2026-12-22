package dev.galih.vidriftplayer.data

import org.json.JSONObject

/**
 * The subset of a `vidrift:*` message the app actually uses. Unknown message
 * types still parse so they can pass through harmlessly.
 */
data class PlayerEvent(
    val type: String,
    val tmdbId: String? = null,
    val mediaType: String? = null,
    val season: Int? = null,
    val episode: Int? = null,
    val currentTime: Double? = null,
    val duration: Double? = null,
    val paused: Boolean? = null
) {
    companion object {
        fun fromJson(json: JSONObject): PlayerEvent? {
            val rawType = json.opt("type") as? String ?: return null
            val type = rawType.trim()
            if (type.isEmpty()) return null

            return PlayerEvent(
                type = type,
                tmdbId = json.stringOrNull("tmdbId"),
                mediaType = json.stringOrNull("mediaType")?.lowercase(),
                season = json.intOrNull("season"),
                episode = json.intOrNull("episode"),
                currentTime = json.doubleOrNull("currentTime"),
                duration = json.doubleOrNull("duration"),
                paused = json.booleanOrNull("paused")
            )
        }
    }
}

private fun JSONObject.stringOrNull(name: String): String? {
    if (!has(name) || isNull(name)) return null
    return opt(name)?.toString()?.trim()?.takeIf { it.isNotEmpty() }
}

private fun JSONObject.intOrNull(name: String): Int? {
    if (!has(name) || isNull(name)) return null
    return when (val value = opt(name)) {
        is Number -> value.toInt()
        is String -> value.trim().toIntOrNull()
        else -> null
    }
}

private fun JSONObject.doubleOrNull(name: String): Double? {
    if (!has(name) || isNull(name)) return null
    val parsed = when (val value = opt(name)) {
        is Number -> value.toDouble()
        is String -> value.trim().toDoubleOrNull()
        else -> null
    }
    return parsed?.takeIf { it.isFinite() }
}

private fun JSONObject.booleanOrNull(name: String): Boolean? {
    if (!has(name) || isNull(name)) return null
    return when (val value = opt(name)) {
        is Boolean -> value
        is String -> when (value.trim().lowercase()) {
            "true" -> true
            "false" -> false
            else -> null
        }

        else -> null
    }
}
