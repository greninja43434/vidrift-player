package dev.galih.vidriftplayer.player

import android.view.KeyEvent

/** A remote/D-pad key translated into a player command, consumed, or ignored. */
sealed interface RemoteAction {
    data object TogglePlayback : RemoteAction
    data object Consume : RemoteAction
    data class Send(val type: String, val fieldsJson: String = "{}") : RemoteAction
}

/**
 * Android TV remote mapping. The player is a web iframe, so D-pad keys are
 * handled by the native host before WebView sees them:
 *
 * - OK / Enter / media play-pause: toggle playback
 * - Left / Right / rewind / fast-forward: skip by 10 seconds
 * - Media Play / Pause: explicit play or pause
 * - Other keys (Back, Up, Down, volume) keep their system/WebView behavior
 */
object RemoteKeys {
    const val SKIP_SECONDS = 10

    private val handledKeys = setOf(
        KeyEvent.KEYCODE_DPAD_CENTER,
        KeyEvent.KEYCODE_ENTER,
        KeyEvent.KEYCODE_NUMPAD_ENTER,
        KeyEvent.KEYCODE_BUTTON_A,
        KeyEvent.KEYCODE_BUTTON_START,
        KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE,
        KeyEvent.KEYCODE_MEDIA_PLAY,
        KeyEvent.KEYCODE_MEDIA_PAUSE,
        KeyEvent.KEYCODE_MEDIA_REWIND,
        KeyEvent.KEYCODE_MEDIA_FAST_FORWARD,
        KeyEvent.KEYCODE_DPAD_LEFT,
        KeyEvent.KEYCODE_DPAD_RIGHT
    )

    /** Returns null for keys the host should not intercept. */
    fun action(keyCode: Int, action: Int, repeatCount: Int): RemoteAction? {
        if (keyCode !in handledKeys) return null
        if (action == KeyEvent.ACTION_UP) return RemoteAction.Consume
        if (action != KeyEvent.ACTION_DOWN) return null
        if (repeatCount > 0) return RemoteAction.Consume

        return when (keyCode) {
            KeyEvent.KEYCODE_MEDIA_PLAY -> RemoteAction.Send("vidrift:play")
            KeyEvent.KEYCODE_MEDIA_PAUSE -> RemoteAction.Send("vidrift:pause")
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> RemoteAction.TogglePlayback

            KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.KEYCODE_MEDIA_REWIND ->
                RemoteAction.Send("vidrift:skip", """{"seconds":-10}""")

            KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.KEYCODE_MEDIA_FAST_FORWARD ->
                RemoteAction.Send("vidrift:skip", """{"seconds":10}""")

            else -> null
        }
    }
}
