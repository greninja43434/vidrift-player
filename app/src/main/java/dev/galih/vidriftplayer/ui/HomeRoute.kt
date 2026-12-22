package dev.galih.vidriftplayer.ui

import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.galih.vidriftplayer.data.PlaybackTarget
import dev.galih.vidriftplayer.data.WatchEntry
import dev.galih.vidriftplayer.data.WatchRepository
import dev.galih.vidriftplayer.ui.theme.Blue
import dev.galih.vidriftplayer.ui.theme.ErrorRed
import dev.galih.vidriftplayer.ui.theme.Ink
import dev.galih.vidriftplayer.ui.theme.SurfaceColor
import dev.galih.vidriftplayer.ui.theme.TextPrimary
import dev.galih.vidriftplayer.ui.theme.TextSecondary

/**
 * State owner for both homes. It reloads watch history whenever the player
 * closes, builds artwork cards via HomeFeed, and switches between the phone
 * layout and the TV layout (TV mode or a device without a touchscreen).
 */
@Composable
fun HomeRoute(onPlay: (PlaybackTarget, String?, Double) -> Unit) {
    val context = LocalContext.current
    val repository = remember { WatchRepository(context) }
    var entries by remember { mutableStateOf<List<WatchEntry>>(emptyList()) }
    var selectedChipName by rememberSaveable { mutableStateOf(HomeChip.TRENDING.name) }
    val selectedChip = HomeChip.valueOf(selectedChipName)
    var showPlayDialog by rememberSaveable { mutableStateOf(false) }
    var showSearchDialog by rememberSaveable { mutableStateOf(false) }
    var showProfileDialog by rememberSaveable { mutableStateOf(false) }

    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, repository) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                entries = repository.entries()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        entries = repository.entries()
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    val remoteFirst = rememberRemoteFirst()
    val heroCards = remember(entries) { HomeFeed.heroCards(entries) }
    val phoneContinue = remember(entries) { HomeFeed.phoneContinue(entries) }
    val phoneMore = remember(entries, selectedChip, phoneContinue.usedCatalogIds) {
        HomeFeed.phoneMore(selectedChip, entries, phoneContinue.usedCatalogIds)
    }
    val tvRows = remember(entries) { HomeFeed.tvRows(entries) }

    val playCard: (HomeCard) -> Unit = { card ->
        // Live search results (TMDB/AniList) are not in the bundled catalog, so
        // resolve any saved position by URL or key before launching the player.
        val savedMatch = if (card.resumeAt <= 0.0) {
            entries.firstOrNull { it.baseUrl == card.target.baseUrl }
                ?: card.initialKey?.let { key -> entries.firstOrNull { it.key == key } }
        } else {
            null
        }
        onPlay(
            card.target,
            savedMatch?.key ?: card.initialKey,
            savedMatch?.resumeAt ?: card.resumeAt
        )
    }

    val playFromDialog: (PlaybackTarget) -> Unit = { target ->
        val match = entries.firstOrNull { it.baseUrl == target.baseUrl }
            ?: target.knownKey?.let { key -> entries.firstOrNull { it.key == key } }
            ?: entries.firstOrNull { it.title.trim().equals(target.title.trim(), ignoreCase = true) }
        showPlayDialog = false
        onPlay(target, match?.key ?: target.knownKey, match?.resumeAt ?: 0.0)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Ink)
    ) {
        if (remoteFirst) {
            TvHomeScreen(
                continueTitle = tvRows.continueTitle,
                continueCards = tvRows.continueCards,
                moreCards = tvRows.moreCards,
                onPlayCard = playCard,
                onOpenSearch = { showSearchDialog = true },
                modifier = Modifier.fillMaxSize()
            )
        } else {
            PhoneHomeScreen(
                heroCards = heroCards,
                continueTitle = phoneContinue.title,
                continueCards = phoneContinue.cards,
                moreCards = phoneMore,
                selectedChip = selectedChip,
                onChipSelected = { selectedChipName = it.name },
                onPlayCard = playCard,
                onOpenPlayDialog = { showPlayDialog = true },
                onOpenSearchDialog = { showSearchDialog = true },
                onOpenProfile = { showProfileDialog = true },
                modifier = Modifier.fillMaxSize()
            )
        }

        if (showPlayDialog) {
            PlayLinkDialog(
                onDismiss = { showPlayDialog = false },
                onSubmit = playFromDialog,
                autoFocus = remoteFirst
            )
        }

        if (showSearchDialog) {
            SearchDialog(
                entries = entries,
                onDismiss = { showSearchDialog = false },
                onPlayCard = { card ->
                    showSearchDialog = false
                    playCard(card)
                },
                onOpenDirectLink = {
                    showSearchDialog = false
                    showPlayDialog = true
                },
                autoFocus = remoteFirst
            )
        }
    }

    if (showProfileDialog) {
        ProfileDialog(
            resumableCount = entries.count { it.isResumable },
            onDismiss = { showProfileDialog = false },
            onClearHistory = {
                repository.clear()
                entries = repository.entries()
                showProfileDialog = false
            }
        )
    }
}

@Composable
private fun rememberRemoteFirst(): Boolean {
    val context = LocalContext.current
    val configuration = LocalConfiguration.current
    return remember(configuration.uiMode, context) {
        val isTelevision =
            (configuration.uiMode and Configuration.UI_MODE_TYPE_MASK) ==
                Configuration.UI_MODE_TYPE_TELEVISION
        isTelevision || !context.packageManager.hasSystemFeature(PackageManager.FEATURE_TOUCHSCREEN)
    }
}

@Composable
private fun ProfileDialog(
    resumableCount: Int,
    onDismiss: () -> Unit,
    onClearHistory: () -> Unit
) {
    val savedLine = if (resumableCount == 1) {
        "1 title is saved in Continue Watching."
    } else {
        "$resumableCount titles are saved in Continue Watching."
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceColor,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        title = {
            Text(
                text = "Local profile",
                fontSize = 19.sp,
                fontWeight = FontWeight.Bold
            )
        },
        text = {
            Text(
                text = "You're watching as Galih on this device. No account, no sign-in — your progress stays on this phone.\n\n$savedLine\n\nMetadata and artwork from TMDB and AniList. This product uses the TMDB API but is not endorsed or certified by TMDB.",
                fontSize = 14.sp,
                lineHeight = 20.sp
            )
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Done", color = Blue, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = if (resumableCount > 0) {
            {
                TextButton(onClick = onClearHistory) {
                    Text("Clear history", color = ErrorRed, fontWeight = FontWeight.SemiBold)
                }
            }
        } else {
            null
        }
    )
}
