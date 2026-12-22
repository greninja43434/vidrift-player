package dev.galih.vidriftplayer

import android.view.KeyEvent
import dev.galih.vidriftplayer.player.RemoteAction
import dev.galih.vidriftplayer.player.RemoteKeys
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class RemoteKeysTest {

    @Test
    fun centerAndEnterTogglePlaybackOncePerPress() {
        val toggleKeys = listOf(
            KeyEvent.KEYCODE_DPAD_CENTER,
            KeyEvent.KEYCODE_ENTER,
            KeyEvent.KEYCODE_NUMPAD_ENTER,
            KeyEvent.KEYCODE_BUTTON_A,
            KeyEvent.KEYCODE_BUTTON_START,
            KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE
        )
        toggleKeys.forEach { key ->
            assertEquals(
                "key $key down",
                RemoteAction.TogglePlayback,
                RemoteKeys.action(key, KeyEvent.ACTION_DOWN, repeatCount = 0)
            )
            assertEquals(
                "key $key repeat",
                RemoteAction.Consume,
                RemoteKeys.action(key, KeyEvent.ACTION_DOWN, repeatCount = 1)
            )
            assertEquals(
                "key $key up",
                RemoteAction.Consume,
                RemoteKeys.action(key, KeyEvent.ACTION_UP, repeatCount = 0)
            )
        }
    }

    @Test
    fun leftAndRightSeekTenSeconds() {
        assertEquals(
            RemoteAction.Send("vidrift:skip", """{"seconds":-10}"""),
            RemoteKeys.action(KeyEvent.KEYCODE_DPAD_LEFT, KeyEvent.ACTION_DOWN, 0)
        )
        assertEquals(
            RemoteAction.Send("vidrift:skip", """{"seconds":10}"""),
            RemoteKeys.action(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, 0)
        )
        assertEquals(
            RemoteAction.Send("vidrift:skip", """{"seconds":-10}"""),
            RemoteKeys.action(KeyEvent.KEYCODE_MEDIA_REWIND, KeyEvent.ACTION_DOWN, 0)
        )
        assertEquals(
            RemoteAction.Send("vidrift:skip", """{"seconds":10}"""),
            RemoteKeys.action(KeyEvent.KEYCODE_MEDIA_FAST_FORWARD, KeyEvent.ACTION_DOWN, 0)
        )
        // Held seek keys do not queue a burst of skips.
        assertEquals(
            RemoteAction.Consume,
            RemoteKeys.action(KeyEvent.KEYCODE_DPAD_RIGHT, KeyEvent.ACTION_DOWN, 3)
        )
    }

    @Test
    fun explicitMediaPlayAndPauseCommands() {
        assertEquals(
            RemoteAction.Send("vidrift:play"),
            RemoteKeys.action(KeyEvent.KEYCODE_MEDIA_PLAY, KeyEvent.ACTION_DOWN, 0)
        )
        assertEquals(
            RemoteAction.Send("vidrift:pause"),
            RemoteKeys.action(KeyEvent.KEYCODE_MEDIA_PAUSE, KeyEvent.ACTION_DOWN, 0)
        )
    }

    @Test
    fun leavesNavigationBackAndVolumeKeysAlone() {
        val passthrough = listOf(
            KeyEvent.KEYCODE_BACK,
            KeyEvent.KEYCODE_DPAD_UP,
            KeyEvent.KEYCODE_DPAD_DOWN,
            KeyEvent.KEYCODE_VOLUME_UP,
            KeyEvent.KEYCODE_VOLUME_DOWN,
            KeyEvent.KEYCODE_MENU,
            KeyEvent.KEYCODE_A
        )
        passthrough.forEach { key ->
            assertNull("key $key", RemoteKeys.action(key, KeyEvent.ACTION_DOWN, 0))
            assertNull("key $key up", RemoteKeys.action(key, KeyEvent.ACTION_UP, 0))
        }
        assertNull(RemoteKeys.action(KeyEvent.KEYCODE_DPAD_CENTER, KeyEvent.ACTION_MULTIPLE, 0))
    }
}
