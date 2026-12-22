package dev.galih.vidriftplayer.data

import java.util.Locale
import kotlin.math.roundToLong

/** Formats seconds as m:ss or h:mm:ss, matching the player's time display. */
fun formatPlaybackTime(seconds: Double): String {
    val total = seconds.takeIf { it.isFinite() && it > 0.0 }?.roundToLong() ?: 0L
    val hours = total / 3600L
    val minutes = (total % 3600L) / 60L
    val secs = total % 60L
    return if (hours > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", hours, minutes, secs)
    } else {
        String.format(Locale.US, "%d:%02d", minutes, secs)
    }
}
