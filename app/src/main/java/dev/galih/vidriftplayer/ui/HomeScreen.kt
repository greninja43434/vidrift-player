package dev.galih.vidriftplayer.ui

import android.content.ClipboardManager
import android.content.pm.PackageManager
import android.content.res.Configuration
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import dev.galih.vidriftplayer.data.EmbedParseResult
import dev.galih.vidriftplayer.data.EmbedUrlParser
import dev.galih.vidriftplayer.data.MediaKind
import dev.galih.vidriftplayer.data.PlaybackTarget
import dev.galih.vidriftplayer.data.WatchEntry
import dev.galih.vidriftplayer.data.WatchRepository
import dev.galih.vidriftplayer.data.formatPlaybackTime
import dev.galih.vidriftplayer.ui.theme.Amber
import dev.galih.vidriftplayer.ui.theme.Coral
import dev.galih.vidriftplayer.ui.theme.Ink
import dev.galih.vidriftplayer.ui.theme.InkSoft
import dev.galih.vidriftplayer.ui.theme.OutlineColor
import dev.galih.vidriftplayer.ui.theme.SurfaceColor
import dev.galih.vidriftplayer.ui.theme.SurfaceHigh
import dev.galih.vidriftplayer.ui.theme.TextMuted
import dev.galih.vidriftplayer.ui.theme.TextPrimary
import dev.galih.vidriftplayer.ui.theme.TextSecondary

private enum class InputMode { LINK, BUILD }

/** Home screen state owner: reloads history whenever the player screen closes. */
@Composable
fun HomeRoute(onPlay: (PlaybackTarget, String?, Double) -> Unit) {
    val context = LocalContext.current
    val repository = remember { WatchRepository(context) }
    var entries by remember { mutableStateOf<List<WatchEntry>>(emptyList()) }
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

    val launch: (PlaybackTarget) -> Unit = { target ->
        val match = entries.firstOrNull { it.baseUrl == target.baseUrl }
            ?: target.knownKey?.let { key -> entries.firstOrNull { it.key == key } }
        onPlay(
            target,
            match?.key ?: target.knownKey,
            match?.resumeAt ?: 0.0
        )
    }

    val resumeEntry: (WatchEntry) -> Unit = { entry ->
        val parsed = EmbedUrlParser.parse(entry.baseUrl)
        if (parsed is EmbedParseResult.Success) {
            // Keep the title/subtitle captured during playback (it may describe
            // a later episode than the URL originally opened).
            val target = parsed.target.copy(
                title = entry.title,
                subtitle = entry.subtitle
            )
            onPlay(target, entry.key, entry.resumeAt)
        } else {
            repository.remove(entry.key)
            entries = repository.entries()
        }
    }

    HomeScreen(
        entries = entries.filter { it.isResumable },
        onLaunch = launch,
        onResumeEntry = resumeEntry,
        onRemoveEntry = { entry ->
            repository.remove(entry.key)
            entries = repository.entries()
        },
        onClearAll = {
            repository.clear()
            entries = repository.entries()
        }
    )
}

/** True on Android TV and on boxes that boot in normal UI mode without a touchscreen. */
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
private fun HomeScreen(
    entries: List<WatchEntry>,
    onLaunch: (PlaybackTarget) -> Unit,
    onResumeEntry: (WatchEntry) -> Unit,
    onRemoveEntry: (WatchEntry) -> Unit,
    onClearAll: () -> Unit
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current
    val remoteFirst = rememberRemoteFirst()

    // On a TV there is no useful clipboard, so start on the ID builder instead.
    var inputModeName by rememberSaveable {
        mutableStateOf(if (remoteFirst) InputMode.BUILD.name else InputMode.LINK.name)
    }
    val inputMode = InputMode.valueOf(inputModeName)
    var urlText by rememberSaveable { mutableStateOf("") }
    var idKindName by rememberSaveable { mutableStateOf(MediaKind.MOVIE.name) }
    val idKind = MediaKind.valueOf(idKindName)
    var idText by rememberSaveable { mutableStateOf("") }
    var seasonText by rememberSaveable { mutableStateOf("1") }
    var episodeText by rememberSaveable { mutableStateOf("1") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    var showClearDialog by rememberSaveable { mutableStateOf(false) }

    val inputFocus = remember { FocusRequester() }
    val quickPickFocus = remember { FocusRequester() }

    fun submit() {
        val result = when (inputMode) {
            InputMode.LINK -> EmbedUrlParser.parse(urlText)
            InputMode.BUILD -> EmbedUrlParser.fromFields(
                kind = idKind,
                idText = idText,
                seasonText = seasonText,
                episodeText = episodeText
            )
        }
        when (result) {
            is EmbedParseResult.Success -> {
                error = null
                focusManager.clearFocus()
                onLaunch(result.target)
            }

            is EmbedParseResult.Failure -> error = result.message
        }
    }

    val pasteFromClipboard: () -> Unit = {
        val clipboard = context.getSystemService(ClipboardManager::class.java)
        val pasted = clipboard?.primaryClip
            ?.takeIf { it.itemCount > 0 }
            ?.getItemAt(0)
            ?.coerceToText(context)
            ?.toString()
            ?.trim()
            .orEmpty()
        if (pasted.isEmpty()) {
            error = "Clipboard is empty."
        } else {
            urlText = pasted.take(MAX_URL_LENGTH)
            error = null
        }
    }

    val onPick: (PlaybackTarget) -> Unit = { target ->
        error = null
        focusManager.clearFocus()
        onLaunch(target)
    }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(InkSoft, Ink, Ink)))
    ) {
        // Soft amber spotlight behind the header; purely decorative.
        Box(
            modifier = Modifier
                .size(360.dp)
                .align(Alignment.TopEnd)
                .offset(x = 130.dp, y = (-180).dp)
                .background(
                    brush = Brush.radialGradient(
                        colors = listOf(Amber.copy(alpha = 0.18f), Color.Transparent)
                    ),
                    shape = CircleShape
                )
        )

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            val wideLayout = maxWidth >= 840.dp

            // Give a D-pad user a visible starting point:
            // TV/wide: first quick pick; TV/narrow: the focused ID field.
            LaunchedEffect(remoteFirst, wideLayout) {
                if (remoteFirst) {
                    withFrameNanos { }
                    runCatching {
                        if (wideLayout) quickPickFocus.requestFocus() else inputFocus.requestFocus()
                    }
                }
            }

            if (wideLayout) {
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 28.dp, vertical = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(26.dp)
                ) {
                    LazyColumn(
                        modifier = Modifier.weight(0.92f).fillMaxHeight(),
                        contentPadding = PaddingValues(bottom = 20.dp)
                    ) {
                        item(key = "header") { HeaderBlock() }
                        item(key = "input-spacer") { Spacer(Modifier.height(22.dp)) }
                        item(key = "input") {
                            PlayerInputCard(
                                mode = inputMode,
                                onModeChange = { newMode ->
                                    inputModeName = newMode.name
                                    error = null
                                },
                                urlText = urlText,
                                onUrlChange = {
                                    urlText = it.take(MAX_URL_LENGTH)
                                    error = null
                                },
                                onPaste = pasteFromClipboard,
                                onClearUrl = {
                                    urlText = ""
                                    error = null
                                },
                                idKind = idKind,
                                onIdKindChange = {
                                    idKindName = it.name
                                    error = null
                                },
                                idText = idText,
                                onIdTextChange = {
                                    idText = it.digitsOnly(12)
                                    error = null
                                },
                                seasonText = seasonText,
                                onSeasonTextChange = {
                                    seasonText = it.digitsOnly(3)
                                    error = null
                                },
                                episodeText = episodeText,
                                onEpisodeTextChange = {
                                    episodeText = it.digitsOnly(6)
                                    error = null
                                },
                                error = error,
                                focusRequester = inputFocus,
                                onSubmit = { submit() }
                            )
                        }
                        item(key = "footer-spacer") { Spacer(Modifier.height(20.dp)) }
                        item(key = "footer") { FooterBlock() }
                    }

                    LazyColumn(
                        modifier = Modifier.weight(1.08f).fillMaxHeight(),
                        contentPadding = PaddingValues(top = 4.dp, bottom = 24.dp)
                    ) {
                        item(key = "quick-picks") {
                            QuickPicksSection(
                                firstCardFocus = quickPickFocus,
                                onPick = onPick
                            )
                        }
                        item(key = "continue-spacer") { Spacer(Modifier.height(26.dp)) }
                        item(key = "continue-header") {
                            ContinueSectionHeader(
                                entries = entries,
                                onClearAll = { showClearDialog = true }
                            )
                        }
                        item(key = "continue-spacer-2") { Spacer(Modifier.height(12.dp)) }
                        if (entries.isEmpty()) {
                            item(key = "continue-empty") { EmptyContinueCard() }
                        } else {
                            items(items = entries, key = { it.key }) { entry ->
                                ContinueEntryCard(
                                    entry = entry,
                                    onResume = { onResumeEntry(entry) },
                                    onRemove = { onRemoveEntry(entry) }
                                )
                                Spacer(Modifier.height(9.dp))
                            }
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .align(Alignment.TopCenter)
                        .widthIn(max = 640.dp)
                        .fillMaxWidth()
                        .fillMaxHeight(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 18.dp, bottom = 28.dp)
                ) {
                    item(key = "header") { HeaderBlock() }
                    item(key = "input-spacer") { Spacer(Modifier.height(24.dp)) }
                    item(key = "input") {
                        PlayerInputCard(
                            mode = inputMode,
                            onModeChange = { newMode ->
                                inputModeName = newMode.name
                                error = null
                            },
                            urlText = urlText,
                            onUrlChange = {
                                urlText = it.take(MAX_URL_LENGTH)
                                error = null
                            },
                            onPaste = pasteFromClipboard,
                            onClearUrl = {
                                urlText = ""
                                error = null
                            },
                            idKind = idKind,
                            onIdKindChange = {
                                idKindName = it.name
                                error = null
                            },
                            idText = idText,
                            onIdTextChange = {
                                idText = it.digitsOnly(12)
                                error = null
                            },
                            seasonText = seasonText,
                            onSeasonTextChange = {
                                seasonText = it.digitsOnly(3)
                                error = null
                            },
                            episodeText = episodeText,
                            onEpisodeTextChange = {
                                episodeText = it.digitsOnly(6)
                                error = null
                            },
                            error = error,
                            focusRequester = inputFocus,
                            onSubmit = { submit() }
                        )
                    }
                    item(key = "quick-spacer") { Spacer(Modifier.height(28.dp)) }
                    item(key = "quick-picks") {
                        QuickPicksSection(
                            firstCardFocus = quickPickFocus,
                            onPick = onPick
                        )
                    }
                    item(key = "continue-spacer") { Spacer(Modifier.height(28.dp)) }
                    item(key = "continue-header") {
                        ContinueSectionHeader(
                            entries = entries,
                            onClearAll = { showClearDialog = true }
                        )
                    }
                    item(key = "continue-spacer-2") { Spacer(Modifier.height(12.dp)) }
                    if (entries.isEmpty()) {
                        item(key = "continue-empty") { EmptyContinueCard() }
                    } else {
                        items(items = entries, key = { it.key }) { entry ->
                            ContinueEntryCard(
                                entry = entry,
                                onResume = { onResumeEntry(entry) },
                                onRemove = { onRemoveEntry(entry) }
                            )
                            Spacer(Modifier.height(9.dp))
                        }
                    }
                    item(key = "footer-spacer") { Spacer(Modifier.height(20.dp)) }
                    item(key = "footer") { FooterBlock() }
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            containerColor = SurfaceHigh,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            title = {
                Text(
                    text = "Clear watch history?",
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "This removes the saved positions on this device. It does not change anything in the embedded player.",
                    fontSize = 14.sp,
                    lineHeight = 20.sp
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showClearDialog = false
                        onClearAll()
                    }
                ) {
                    Text("Clear history", color = Coral, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearDialog = false }) {
                    Text("Cancel", color = TextSecondary, fontWeight = FontWeight.SemiBold)
                }
            }
        )
    }
}

@Composable
private fun ContinueSectionHeader(
    entries: List<WatchEntry>,
    onClearAll: () -> Unit
) {
    SectionHeader(
        title = "Continue watching",
        subtitle = if (entries.isEmpty()) null else "Saved on this device",
        trailing = if (entries.isEmpty()) {
            null
        } else {
            {
                TextButton(
                    onClick = onClearAll,
                    contentPadding = PaddingValues(horizontal = 8.dp),
                    modifier = Modifier.heightIn(min = 36.dp)
                ) {
                    Text(
                        text = "Clear all",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }
    )
}

@Composable
private fun HeaderBlock() {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            LogoMark(42.dp)
            Spacer(Modifier.width(11.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "VIDRIFT PLAYER",
                    color = Amber,
                    fontSize = 10.5.sp,
                    fontWeight = FontWeight.ExtraBold,
                    letterSpacing = 2.1.sp
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = "Embedded media player",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Medium
                )
            }
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Transparent,
                border = BorderStroke(1.dp, OutlineColor)
            ) {
                Text(
                    text = "NO KEY",
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    color = TextSecondary,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.sp
                )
            }
        }

        Spacer(Modifier.height(24.dp))
        Text(
            text = "One link.\nPress play.",
            color = TextPrimary,
            fontSize = 36.sp,
            lineHeight = 39.sp,
            fontWeight = FontWeight.ExtraBold,
            letterSpacing = (-1).sp
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Paste a Vidrift embed link or build one from a TMDB or AniList ID. Episodes, subtitles and quality controls all run inside the embedded player.",
            color = TextSecondary,
            fontSize = 13.5.sp,
            lineHeight = 20.sp
        )
    }
}

@Composable
private fun LogoMark(size: Dp) {
    val shape = RoundedCornerShape(size * 0.31f)
    Box(
        modifier = Modifier
            .size(size)
            .shadow(
                elevation = 12.dp,
                shape = shape,
                ambientColor = Amber.copy(alpha = 0.35f),
                spotColor = Amber.copy(alpha = 0.35f)
            )
            .clip(shape)
            .background(Brush.linearGradient(listOf(Amber, Coral))),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = AppIcons.Play,
            contentDescription = null,
            tint = Ink,
            modifier = Modifier.size(size * 0.62f)
        )
    }
}

@Composable
private fun PlayerInputCard(
    mode: InputMode,
    onModeChange: (InputMode) -> Unit,
    urlText: String,
    onUrlChange: (String) -> Unit,
    onPaste: () -> Unit,
    onClearUrl: () -> Unit,
    idKind: MediaKind,
    onIdKindChange: (MediaKind) -> Unit,
    idText: String,
    onIdTextChange: (String) -> Unit,
    seasonText: String,
    onSeasonTextChange: (String) -> Unit,
    episodeText: String,
    onEpisodeTextChange: (String) -> Unit,
    error: String?,
    focusRequester: FocusRequester,
    onSubmit: () -> Unit
) {
    val focusManager = LocalFocusManager.current

    Surface(
        shape = RoundedCornerShape(26.dp),
        color = SurfaceColor,
        border = BorderStroke(1.dp, OutlineColor)
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(16.dp)) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(14.dp))
                    .background(Ink)
                    .padding(4.dp)
            ) {
                ModeTab(
                    label = "Paste link",
                    icon = AppIcons.Link,
                    selected = mode == InputMode.LINK,
                    onClick = { onModeChange(InputMode.LINK) },
                    modifier = Modifier.weight(1f)
                )
                ModeTab(
                    label = "Build from ID",
                    icon = AppIcons.Add,
                    selected = mode == InputMode.BUILD,
                    onClick = { onModeChange(InputMode.BUILD) },
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(Modifier.height(16.dp))

            when (mode) {
                InputMode.LINK -> {
                    val pasteInteraction = remember { MutableInteractionSource() }
                    val pasteFocused by pasteInteraction.collectIsFocusedAsState()
                    val pasteShape = RoundedCornerShape(10.dp)

                    OutlinedTextField(
                        value = urlText,
                        onValueChange = onUrlChange,
                        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                        singleLine = true,
                        label = { Text("Embed URL") },
                        placeholder = {
                            Text(
                                text = "https://embed.vidrift.net/embed/…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = AppIcons.Link,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (urlText.isEmpty()) {
                                Box(
                                    modifier = Modifier
                                        .padding(end = 4.dp)
                                        .clip(pasteShape)
                                        .background(
                                            if (pasteFocused) Amber.copy(alpha = 0.16f) else Color.Transparent
                                        )
                                        .border(
                                            width = 1.5.dp,
                                            color = if (pasteFocused) Amber else Color.Transparent,
                                            shape = pasteShape
                                        )
                                        .clickable(
                                            interactionSource = pasteInteraction,
                                            indication = LocalIndication.current,
                                            role = Role.Button,
                                            onClick = onPaste
                                        )
                                        .padding(horizontal = 8.dp, vertical = 8.dp)
                                ) {
                                    Text(
                                        text = "Paste",
                                        color = Amber,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            } else {
                                IconButton(onClick = onClearUrl) {
                                    Icon(
                                        imageVector = AppIcons.Close,
                                        contentDescription = "Clear URL",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = appFieldColors(),
                        textStyle = TextStyle(fontSize = 14.sp, lineHeight = 20.sp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Uri,
                            imeAction = ImeAction.Done
                        ),
                        keyboardActions = KeyboardActions(onDone = { onSubmit() })
                    )
                    Spacer(Modifier.height(9.dp))
                    HelperText("Movie, TV and AniList links are supported. Any extra player parameters are kept.")
                }

                InputMode.BUILD -> {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        IdKindChip(
                            label = "Movie",
                            icon = AppIcons.Movie,
                            selected = idKind == MediaKind.MOVIE,
                            onClick = { onIdKindChange(MediaKind.MOVIE) },
                            modifier = Modifier.weight(1f)
                        )
                        IdKindChip(
                            label = "TV",
                            icon = AppIcons.Tv,
                            selected = idKind == MediaKind.TV,
                            onClick = { onIdKindChange(MediaKind.TV) },
                            modifier = Modifier.weight(1f)
                        )
                        IdKindChip(
                            label = "Anime",
                            icon = AppIcons.Anime,
                            selected = idKind == MediaKind.ANILIST,
                            onClick = { onIdKindChange(MediaKind.ANILIST) },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    Spacer(Modifier.height(14.dp))

                    when (idKind) {
                        MediaKind.MOVIE -> {
                            IdField(
                                value = idText,
                                onValueChange = onIdTextChange,
                                label = "TMDB ID",
                                placeholder = "27205",
                                modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
                                maxLength = 12,
                                imeAction = ImeAction.Done,
                                onDone = onSubmit
                            )
                            Spacer(Modifier.height(9.dp))
                            HelperText("Find the number in a themoviedb.org/movie/… URL.")
                        }

                        MediaKind.TV -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IdField(
                                    value = idText,
                                    onValueChange = onIdTextChange,
                                    label = "TMDB ID",
                                    placeholder = "84773",
                                    modifier = Modifier.weight(1.4f).focusRequester(focusRequester),
                                    maxLength = 12,
                                    imeAction = ImeAction.Next,
                                    onNext = { focusManager.moveFocus(FocusDirection.Next) }
                                )
                                IdField(
                                    value = seasonText,
                                    onValueChange = onSeasonTextChange,
                                    label = "Season",
                                    placeholder = "1",
                                    modifier = Modifier.weight(1f),
                                    maxLength = 3,
                                    imeAction = ImeAction.Next,
                                    onNext = { focusManager.moveFocus(FocusDirection.Next) }
                                )
                                IdField(
                                    value = episodeText,
                                    onValueChange = onEpisodeTextChange,
                                    label = "Episode",
                                    placeholder = "1",
                                    modifier = Modifier.weight(1f),
                                    maxLength = 6,
                                    imeAction = ImeAction.Done,
                                    onDone = onSubmit
                                )
                            }
                            Spacer(Modifier.height(9.dp))
                            HelperText("TMDB IDs come from themoviedb.org/tv/…; episodes count from 1.")
                        }

                        MediaKind.ANILIST -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                IdField(
                                    value = idText,
                                    onValueChange = onIdTextChange,
                                    label = "AniList ID",
                                    placeholder = "16498",
                                    modifier = Modifier.weight(1.4f).focusRequester(focusRequester),
                                    maxLength = 12,
                                    imeAction = ImeAction.Next,
                                    onNext = { focusManager.moveFocus(FocusDirection.Next) }
                                )
                                IdField(
                                    value = episodeText,
                                    onValueChange = onEpisodeTextChange,
                                    label = "Episode",
                                    placeholder = "1",
                                    modifier = Modifier.weight(1f),
                                    maxLength = 6,
                                    imeAction = ImeAction.Done,
                                    onDone = onSubmit
                                )
                            }
                            Spacer(Modifier.height(9.dp))
                            HelperText("Use the number from anilist.co/anime/…; episodes count from 1.")
                        }
                    }
                }
            }

            if (error != null) {
                Spacer(Modifier.height(11.dp))
                ErrorLine(error)
            }

            Spacer(Modifier.height(16.dp))
            GradientButton(label = "Play now", icon = AppIcons.Play, onClick = onSubmit)
            Spacer(Modifier.height(10.dp))
            Text(
                text = "No API key needed — Vidrift serves the embed.",
                modifier = Modifier.fillMaxWidth(),
                color = TextMuted,
                fontSize = 11.sp,
                lineHeight = 15.sp,
                textAlign = TextAlign.Center
            )
        }
    }
}

@Composable
private fun ModeTab(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(11.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.04f else 1f, label = "modeTabFocus")
    val focusColor = when {
        focused && selected -> Color.White
        focused -> Amber
        else -> Color.Transparent
    }

    Row(
        modifier = modifier
            .height(40.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (selected) Amber else Color.Transparent)
            .border(2.dp, focusColor, shape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) Ink else TextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = if (selected) Ink else if (focused) TextPrimary else TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun IdKindChip(
    label: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(13.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.05f else 1f, label = "idKindFocus")
    val contentColor = if (selected) Amber else if (focused) TextPrimary else TextSecondary
    val borderColor = when {
        focused -> Color.White.copy(alpha = 0.92f)
        selected -> Amber.copy(alpha = 0.75f)
        else -> OutlineColor
    }

    Row(
        modifier = modifier
            .height(42.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (selected) Amber.copy(alpha = 0.14f) else Ink)
            .border(if (focused) 2.dp else 1.dp, borderColor, shape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.RadioButton,
                onClick = onClick
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = contentColor,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun IdField(
    value: String,
    onValueChange: (String) -> Unit,
    label: String,
    placeholder: String,
    modifier: Modifier = Modifier,
    maxLength: Int,
    imeAction: ImeAction,
    onDone: (() -> Unit)? = null,
    onNext: (() -> Unit)? = null
) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.digitsOnly(maxLength)) },
        modifier = modifier,
        singleLine = true,
        label = {
            Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        placeholder = {
            Text(text = placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis)
        },
        shape = RoundedCornerShape(16.dp),
        colors = appFieldColors(),
        textStyle = TextStyle(fontSize = 15.sp, lineHeight = 22.sp),
        keyboardOptions = KeyboardOptions(
            keyboardType = KeyboardType.Number,
            imeAction = imeAction
        ),
        keyboardActions = KeyboardActions(
            onDone = { onDone?.invoke() },
            onNext = { onNext?.invoke() }
        )
    )
}

@Composable
private fun appFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    errorTextColor = TextPrimary,
    focusedContainerColor = Ink.copy(alpha = 0.6f),
    unfocusedContainerColor = Ink.copy(alpha = 0.6f),
    errorContainerColor = Ink.copy(alpha = 0.6f),
    cursorColor = Amber,
    errorCursorColor = Coral,
    focusedBorderColor = Amber,
    unfocusedBorderColor = OutlineColor,
    errorBorderColor = Coral,
    focusedLabelColor = Amber,
    unfocusedLabelColor = TextSecondary,
    errorLabelColor = Coral,
    focusedPlaceholderColor = TextMuted,
    unfocusedPlaceholderColor = TextMuted,
    focusedLeadingIconColor = Amber,
    unfocusedLeadingIconColor = TextSecondary,
    focusedTrailingIconColor = Amber,
    unfocusedTrailingIconColor = TextSecondary,
    errorTrailingIconColor = Coral
)

@Composable
private fun HelperText(text: String) {
    Text(
        text = text,
        color = TextSecondary.copy(alpha = 0.85f),
        fontSize = 11.5.sp,
        lineHeight = 16.sp
    )
}

@Composable
private fun ErrorLine(message: String) {
    Row(verticalAlignment = Alignment.Top) {
        Icon(
            imageVector = AppIcons.ErrorOutline,
            contentDescription = null,
            tint = Coral,
            modifier = Modifier.padding(top = 1.dp).size(15.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = message,
            color = Coral,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            fontWeight = FontWeight.Medium
        )
    }
}

@Composable
private fun GradientButton(
    label: String,
    icon: ImageVector,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.035f else 1f, label = "playButtonFocus")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(54.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .shadow(
                elevation = 14.dp,
                shape = shape,
                ambientColor = Amber.copy(alpha = 0.25f),
                spotColor = Amber.copy(alpha = 0.25f)
            )
            .clip(shape)
            .background(Brush.horizontalGradient(listOf(Amber, Color(0xFFFF8B3D))))
            .border(2.5.dp, if (focused) Color.White else Color.Transparent, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = Ink,
                modifier = Modifier.size(22.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                color = Ink,
                fontSize = 15.sp,
                fontWeight = FontWeight.ExtraBold,
                letterSpacing = 0.2.sp
            )
        }
    }
}

@Composable
private fun QuickPicksSection(
    firstCardFocus: FocusRequester,
    onPick: (PlaybackTarget) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SectionHeader(
            title = "Quick picks",
            subtitle = "Examples straight from the Vidrift docs"
        )
        Spacer(Modifier.height(12.dp))
        LazyRow(
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            contentPadding = PaddingValues(end = 4.dp)
        ) {
            items(items = QUICK_PICKS, key = { it.target.baseUrl }) { pick ->
                val isFirst = pick.target.baseUrl == QUICK_PICKS.first().target.baseUrl
                QuickPickCard(
                    pick = pick,
                    modifier = if (isFirst) Modifier.focusRequester(firstCardFocus) else Modifier,
                    onClick = { onPick(pick.target) }
                )
            }
        }
    }
}

@Composable
private fun QuickPickCard(
    pick: QuickPick,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.04f else 1f, label = "quickPickFocus")

    Box(
        modifier = modifier
            .width(180.dp)
            .height(164.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Brush.linearGradient(listOf(pick.start, pick.end)))
            .border(
                width = if (focused) 2.5.dp else 1.dp,
                color = if (focused) Color.White else Color.White.copy(alpha = 0.08f),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClickLabel = "Play ${pick.target.title}",
                role = Role.Button,
                onClick = onClick
            )
            .padding(14.dp)
    ) {
        Icon(
            imageVector = pick.glyph,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .size(78.dp)
                .alpha(0.09f)
        )

        Column(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Surface(
                shape = RoundedCornerShape(50),
                color = Color.Black.copy(alpha = 0.34f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.12f))
            ) {
                Text(
                    text = pick.badge,
                    modifier = Modifier.padding(horizontal = 9.dp, vertical = 5.dp),
                    color = pick.accent,
                    fontSize = 9.5.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.9.sp,
                    maxLines = 1
                )
            }

            Row(verticalAlignment = Alignment.Bottom) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = pick.target.title,
                        color = Color(0xFFF8FAFC),
                        fontSize = 17.sp,
                        lineHeight = 21.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = pick.target.subtitle,
                        color = Color.White.copy(alpha = 0.68f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Spacer(Modifier.width(8.dp))
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.14f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Play,
                        contentDescription = null,
                        tint = Color.White,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeader(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                color = TextPrimary,
                fontSize = 19.sp,
                lineHeight = 24.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.2).sp
            )
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                Text(
                    text = subtitle,
                    color = TextSecondary,
                    fontSize = 11.5.sp,
                    lineHeight = 16.sp
                )
            }
        }
        if (trailing != null) trailing()
    }
}

@Composable
private fun EmptyContinueCard() {
    Surface(
        shape = RoundedCornerShape(22.dp),
        color = SurfaceColor.copy(alpha = 0.6f),
        border = BorderStroke(1.dp, OutlineColor)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth().padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(42.dp)
                    .clip(CircleShape)
                    .background(Ink),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = AppIcons.History,
                    contentDescription = null,
                    tint = Amber,
                    modifier = Modifier.size(21.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Nothing in progress yet",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(3.dp))
                Text(
                    text = "Your spot is saved automatically once a video passes the 5-second mark.",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
            }
        }
    }
}

@Composable
private fun ContinueEntryCard(
    entry: WatchEntry,
    onResume: () -> Unit,
    onRemove: () -> Unit
) {
    val shape = RoundedCornerShape(22.dp)
    val palette = POSTER_PALETTES[Math.floorMod(entry.key.hashCode(), POSTER_PALETTES.size)]
    val remaining = (entry.duration - entry.currentTime).coerceAtLeast(0.0)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.02f else 1f, label = "continueEntryFocus")

    Surface(
        modifier = Modifier.graphicsLayer {
            scaleX = scale
            scaleY = scale
        },
        shape = shape,
        color = SurfaceColor,
        border = BorderStroke(
            width = if (focused) 2.dp else 1.dp,
            color = if (focused) Amber else OutlineColor
        )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .clickable(
                    interactionSource = interactionSource,
                    indication = LocalIndication.current,
                    onClickLabel = "Resume ${entry.title}",
                    role = Role.Button,
                    onClick = onResume
                )
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(width = 52.dp, height = 66.dp)
                    .clip(RoundedCornerShape(15.dp))
                    .background(Brush.linearGradient(listOf(palette.first, palette.second))),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = posterGlyph(entry.subtitle),
                    contentDescription = null,
                    tint = Color.White.copy(alpha = 0.9f),
                    modifier = Modifier.size(26.dp)
                )
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(5.dp)
                        .size(18.dp)
                        .clip(CircleShape)
                        .background(Amber),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = AppIcons.Play,
                        contentDescription = null,
                        tint = Ink,
                        modifier = Modifier.size(12.dp)
                    )
                }
            }

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = entry.title,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    lineHeight = 20.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    text = entry.subtitle,
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 16.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(Modifier.height(9.dp))
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(4.dp)
                        .clip(CircleShape)
                        .background(Color(0xFF2A2F3D))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(entry.progress.coerceIn(0.03f, 1f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(Brush.horizontalGradient(listOf(Amber, Coral)))
                    )
                }
                Spacer(Modifier.height(6.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = "${formatPlaybackTime(entry.currentTime)} / ${formatPlaybackTime(entry.duration)}",
                        color = TextSecondary,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        text = "${formatPlaybackTime(remaining)} left",
                        color = TextMuted,
                        fontSize = 11.sp,
                        maxLines = 1
                    )
                }
            }

            Spacer(Modifier.width(4.dp))

            IconButton(
                onClick = onRemove,
                modifier = Modifier.size(34.dp)
            ) {
                Icon(
                    imageVector = AppIcons.Close,
                    contentDescription = "Remove ${entry.title} from continue watching",
                    tint = TextMuted,
                    modifier = Modifier.size(17.dp)
                )
            }
        }
    }
}

@Composable
private fun FooterBlock() {
    Column(
        modifier = Modifier.fillMaxWidth().padding(top = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(
            modifier = Modifier
                .width(36.dp)
                .height(3.dp)
                .clip(CircleShape)
                .background(Amber.copy(alpha = 0.65f))
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = "Built with Vidrift embeds · iframe + postMessage",
            color = TextSecondary,
            fontSize = 11.5.sp,
            fontWeight = FontWeight.Medium,
            textAlign = TextAlign.Center
        )
        Spacer(Modifier.height(4.dp))
        Text(
            text = "Unofficial classroom project. Video is served by the embedded player.",
            color = TextMuted,
            fontSize = 10.5.sp,
            lineHeight = 15.sp,
            textAlign = TextAlign.Center
        )
    }
}

private data class QuickPick(
    val target: PlaybackTarget,
    val badge: String,
    val start: Color,
    val end: Color,
    val accent: Color,
    val glyph: ImageVector
)

private fun quickPick(
    url: String,
    badge: String,
    start: Long,
    end: Long,
    accent: Long,
    glyph: ImageVector
): QuickPick {
    val target = (EmbedUrlParser.parse(url) as EmbedParseResult.Success).target
    return QuickPick(
        target = target,
        badge = badge,
        start = Color(start),
        end = Color(end),
        accent = Color(accent),
        glyph = glyph
    )
}

private val QUICK_PICKS: List<QuickPick> = listOf(
    quickPick(
        url = "https://embed.vidrift.net/embed/movie/27205",
        badge = "MOVIE",
        start = 0xFF20345C,
        end = 0xFF0B1326,
        accent = 0xFF9AD8FF,
        glyph = AppIcons.Movie
    ),
    quickPick(
        url = "https://embed.vidrift.net/embed/tv/84773/1/1",
        badge = "TV · S1 E1",
        start = 0xFF174A3E,
        end = 0xFF0A1E1A,
        accent = 0xFF86F0CE,
        glyph = AppIcons.Tv
    ),
    quickPick(
        url = "https://embed.vidrift.net/embed/tv/1429/1/1",
        badge = "TV · S1 E1",
        start = 0xFF5A2A1F,
        end = 0xFF24100D,
        accent = 0xFFFFAC7A,
        glyph = AppIcons.Tv
    ),
    quickPick(
        url = "https://embed.vidrift.net/embed/anilist/21/150",
        badge = "ANIME · EP 150",
        start = 0xFF143B63,
        end = 0xFF081B30,
        accent = 0xFF9BDCFF,
        glyph = AppIcons.Anime
    )
)

private val POSTER_PALETTES: List<Pair<Color, Color>> = listOf(
    Color(0xFF20345C) to Color(0xFF0B1326),
    Color(0xFF174A3E) to Color(0xFF0A1E1A),
    Color(0xFF5A2A1F) to Color(0xFF24100D),
    Color(0xFF143B63) to Color(0xFF081B30)
)

private fun posterGlyph(subtitle: String): ImageVector = when {
    subtitle.startsWith("Anime", ignoreCase = true) -> AppIcons.Anime
    subtitle.startsWith("Season", ignoreCase = true) || subtitle.startsWith("TV", ignoreCase = true) -> AppIcons.Tv
    else -> AppIcons.Movie
}

private fun String.digitsOnly(maxLength: Int): String =
    filter { it.isDigit() }.take(maxLength)

private const val MAX_URL_LENGTH = 2048
