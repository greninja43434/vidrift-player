package dev.galih.vidriftplayer

import android.graphics.Color
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import dev.galih.vidriftplayer.player.PlayerActivity
import dev.galih.vidriftplayer.ui.HomeRoute
import dev.galih.vidriftplayer.ui.theme.VidRiftTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent {
            VidRiftTheme {
                HomeRoute { target, initialKey, resumeAt ->
                    startActivity(PlayerActivity.createIntent(this, target, initialKey, resumeAt))
                }
            }
        }
    }
}
