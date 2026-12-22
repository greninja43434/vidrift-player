package dev.galih.vidriftplayer.ui

import android.content.ClipboardManager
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
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusDirection
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.galih.vidriftplayer.data.EmbedParseResult
import dev.galih.vidriftplayer.data.EmbedUrlParser
import dev.galih.vidriftplayer.data.MediaKind
import dev.galih.vidriftplayer.data.PlaybackTarget
import dev.galih.vidriftplayer.ui.theme.Blue
import dev.galih.vidriftplayer.ui.theme.ErrorRed
import dev.galih.vidriftplayer.ui.theme.Ink
import dev.galih.vidriftplayer.ui.theme.OutlineColor
import dev.galih.vidriftplayer.ui.theme.SurfaceColor
import dev.galih.vidriftplayer.ui.theme.TextMuted
import dev.galih.vidriftplayer.ui.theme.TextPrimary
import dev.galih.vidriftplayer.ui.theme.TextSecondary

private enum class LinkInputMode { LINK, BUILD }

/**
 * Shared by phone (search / link buttons) and Android TV (search pill).
 * The home screens are deliberately artwork-led, so arbitrary Vidrift URLs and
 * ID-built links live in this focused "Play from a link or ID" dialog.
 */
@Composable
fun PlayLinkDialog(
    onDismiss: () -> Unit,
    onSubmit: (PlaybackTarget) -> Unit,
    autoFocus: Boolean = false
) {
    val context = LocalContext.current
    val focusManager = LocalFocusManager.current

    var modeName by rememberSaveable { mutableStateOf(LinkInputMode.LINK.name) }
    val mode = LinkInputMode.valueOf(modeName)
    var urlText by rememberSaveable { mutableStateOf("") }
    var idKindName by rememberSaveable { mutableStateOf(MediaKind.MOVIE.name) }
    val idKind = MediaKind.valueOf(idKindName)
    var idText by rememberSaveable { mutableStateOf("") }
    var seasonText by rememberSaveable { mutableStateOf("1") }
    var episodeText by rememberSaveable { mutableStateOf("1") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }

    val initialFocus = remember { FocusRequester() }

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            withFrameNanos { }
            runCatching { initialFocus.requestFocus() }
        }
    }

    fun submit() {
        val result = when (mode) {
            LinkInputMode.LINK -> EmbedUrlParser.parse(urlText)
            LinkInputMode.BUILD -> EmbedUrlParser.fromFields(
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
                onSubmit(result.target)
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
            urlText = pasted.take(2048)
            error = null
        }
    }

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            dismissOnClickOutside = true
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .imePadding()
                .padding(horizontal = 16.dp, vertical = 24.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier.widthIn(max = 560.dp).fillMaxWidth(),
                shape = RoundedCornerShape(24.dp),
                color = SurfaceColor,
                border = BorderStroke(1.dp, OutlineColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Play from a link or ID",
                                color = TextPrimary,
                                fontSize = 20.sp,
                                fontWeight = FontWeight.Bold,
                                lineHeight = 25.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Paste a Vidrift embed URL, or build one from a TMDB or AniList ID.",
                                color = TextSecondary,
                                fontSize = 14.sp,
                                lineHeight = 19.sp
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "Close",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(Ink, RoundedCornerShape(14.dp))
                            .padding(4.dp)
                    ) {
                        LinkModeTab(
                            label = "Paste link",
                            icon = AppIcons.Link,
                            selected = mode == LinkInputMode.LINK,
                            onClick = {
                                modeName = LinkInputMode.LINK.name
                                error = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                        LinkModeTab(
                            label = "Build from ID",
                            icon = AppIcons.Add,
                            selected = mode == LinkInputMode.BUILD,
                            onClick = {
                                modeName = LinkInputMode.BUILD.name
                                error = null
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    when (mode) {
                        LinkInputMode.LINK -> {
                            val pasteInteraction = remember { MutableInteractionSource() }
                            val pasteFocused by pasteInteraction.collectIsFocusedAsState()
                            val pasteShape = RoundedCornerShape(10.dp)
                            OutlinedTextField(
                                value = urlText,
                                onValueChange = {
                                    urlText = it.take(2048)
                                    error = null
                                },
                                modifier = Modifier.fillMaxWidth().focusRequester(initialFocus),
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
                                                    if (pasteFocused) Blue.copy(alpha = 0.18f) else Color.Transparent
                                                )
                                                .border(
                                                    width = 1.5.dp,
                                                    color = if (pasteFocused) Blue else Color.Transparent,
                                                    shape = pasteShape
                                                )
                                                .clickable(
                                                    interactionSource = pasteInteraction,
                                                    indication = LocalIndication.current,
                                                    role = Role.Button,
                                                    onClick = pasteFromClipboard
                                                )
                                                .padding(horizontal = 8.dp, vertical = 8.dp)
                                        ) {
                                            Text(
                                                text = "Paste",
                                                color = Blue,
                                                fontSize = 14.sp,
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    } else {
                                        IconButton(
                                            onClick = {
                                                urlText = ""
                                                error = null
                                            }
                                        ) {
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
                                colors = linkFieldColors(),
                                textStyle = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
                                keyboardOptions = KeyboardOptions(
                                    keyboardType = KeyboardType.Uri,
                                    imeAction = ImeAction.Done
                                ),
                                keyboardActions = KeyboardActions(onDone = { submit() })
                            )
                            Text(
                                text = "Movie, TV and AniList links are supported. Extra player parameters are kept.",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                lineHeight = 16.sp
                            )
                        }

                        LinkInputMode.BUILD -> {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                LinkKindChip(
                                    label = "Movie",
                                    icon = AppIcons.Movie,
                                    selected = idKind == MediaKind.MOVIE,
                                    onClick = {
                                        idKindName = MediaKind.MOVIE.name
                                        error = null
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                LinkKindChip(
                                    label = "TV",
                                    icon = AppIcons.Tv,
                                    selected = idKind == MediaKind.TV,
                                    onClick = {
                                        idKindName = MediaKind.TV.name
                                        error = null
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                                LinkKindChip(
                                    label = "Anime",
                                    icon = AppIcons.Anime,
                                    selected = idKind == MediaKind.ANILIST,
                                    onClick = {
                                        idKindName = MediaKind.ANILIST.name
                                        error = null
                                    },
                                    modifier = Modifier.weight(1f)
                                )
                            }

                            when (idKind) {
                                MediaKind.MOVIE -> {
                                    LinkIdField(
                                        value = idText,
                                        onValueChange = {
                                            idText = it.digitsOnly(12)
                                            error = null
                                        },
                                        label = "TMDB ID",
                                        placeholder = "27205",
                                        modifier = Modifier.fillMaxWidth().focusRequester(initialFocus),
                                        maxLength = 12,
                                        imeAction = ImeAction.Done,
                                        onDone = { submit() }
                                    )
                                    Text(
                                        text = "Find the number in a themoviedb.org/movie/… URL.",
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )
                                }

                                MediaKind.TV -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        LinkIdField(
                                            value = idText,
                                            onValueChange = {
                                                idText = it.digitsOnly(12)
                                                error = null
                                            },
                                            label = "TMDB ID",
                                            placeholder = "84773",
                                            modifier = Modifier.weight(1.4f).focusRequester(initialFocus),
                                            maxLength = 12,
                                            imeAction = ImeAction.Next,
                                            onNext = { focusManager.moveFocus(FocusDirection.Next) }
                                        )
                                        LinkIdField(
                                            value = seasonText,
                                            onValueChange = {
                                                seasonText = it.digitsOnly(3)
                                                error = null
                                            },
                                            label = "Season",
                                            placeholder = "1",
                                            modifier = Modifier.weight(1f),
                                            maxLength = 3,
                                            imeAction = ImeAction.Next,
                                            onNext = { focusManager.moveFocus(FocusDirection.Next) }
                                        )
                                        LinkIdField(
                                            value = episodeText,
                                            onValueChange = {
                                                episodeText = it.digitsOnly(6)
                                                error = null
                                            },
                                            label = "Episode",
                                            placeholder = "1",
                                            modifier = Modifier.weight(1f),
                                            maxLength = 6,
                                            imeAction = ImeAction.Done,
                                            onDone = { submit() }
                                        )
                                    }
                                    Text(
                                        text = "TMDB IDs come from themoviedb.org/tv/…; episodes count from 1.",
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )
                                }

                                MediaKind.ANILIST -> {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        LinkIdField(
                                            value = idText,
                                            onValueChange = {
                                                idText = it.digitsOnly(12)
                                                error = null
                                            },
                                            label = "AniList ID",
                                            placeholder = "16498",
                                            modifier = Modifier.weight(1.4f).focusRequester(initialFocus),
                                            maxLength = 12,
                                            imeAction = ImeAction.Next,
                                            onNext = { focusManager.moveFocus(FocusDirection.Next) }
                                        )
                                        LinkIdField(
                                            value = episodeText,
                                            onValueChange = {
                                                episodeText = it.digitsOnly(6)
                                                error = null
                                            },
                                            label = "Episode",
                                            placeholder = "1",
                                            modifier = Modifier.weight(1f),
                                            maxLength = 6,
                                            imeAction = ImeAction.Done,
                                            onDone = { submit() }
                                        )
                                    }
                                    Text(
                                        text = "Use the number from anilist.co/anime/…; episodes count from 1.",
                                        color = TextSecondary,
                                        fontSize = 12.sp,
                                        lineHeight = 16.sp
                                    )
                                }
                            }
                        }
                    }

                    if (error != null) {
                        Row(verticalAlignment = Alignment.Top) {
                            Icon(
                                imageVector = AppIcons.ErrorOutline,
                                contentDescription = null,
                                tint = ErrorRed,
                                modifier = Modifier.padding(top = 1.dp).size(16.dp)
                            )
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = error.orEmpty(),
                                color = ErrorRed,
                                fontSize = 13.sp,
                                lineHeight = 18.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }

                    BlueActionButton(
                        label = "Play now",
                        icon = AppIcons.Play,
                        onClick = { submit() }
                    )

                    Text(
                        text = "No API key needed — Vidrift serves the embed.",
                        modifier = Modifier.fillMaxWidth(),
                        color = TextMuted,
                        fontSize = 12.sp,
                        lineHeight = 16.sp,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun LinkModeTab(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(11.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.04f else 1f, label = "linkTabFocus")
    val focusColor = when {
        focused && selected -> Color.White
        focused -> Blue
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
            .background(if (selected) Blue else Color.Transparent)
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
            tint = if (selected) Color.White else TextSecondary,
            modifier = Modifier.size(16.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = label,
            color = if (selected) Color.White else if (focused) TextPrimary else TextSecondary,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
        )
    }
}

@Composable
private fun LinkKindChip(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val shape = RoundedCornerShape(13.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val contentColor = if (selected) Blue else if (focused) TextPrimary else TextSecondary
    val borderColor = when {
        focused -> Color.White.copy(alpha = 0.92f)
        selected -> Blue.copy(alpha = 0.8f)
        else -> OutlineColor
    }

    Row(
        modifier = modifier
            .height(42.dp)
            .clip(shape)
            .background(if (selected) Blue.copy(alpha = 0.16f) else Ink)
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
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1
        )
    }
}

@Composable
private fun LinkIdField(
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
        label = { Text(text = label, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        placeholder = { Text(text = placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) },
        shape = RoundedCornerShape(16.dp),
        colors = linkFieldColors(),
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
private fun linkFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    errorTextColor = TextPrimary,
    focusedContainerColor = Ink.copy(alpha = 0.65f),
    unfocusedContainerColor = Ink.copy(alpha = 0.65f),
    errorContainerColor = Ink.copy(alpha = 0.65f),
    cursorColor = Blue,
    errorCursorColor = ErrorRed,
    focusedBorderColor = Blue,
    unfocusedBorderColor = OutlineColor,
    errorBorderColor = ErrorRed,
    focusedLabelColor = Blue,
    unfocusedLabelColor = TextSecondary,
    errorLabelColor = ErrorRed,
    focusedPlaceholderColor = TextMuted,
    unfocusedPlaceholderColor = TextMuted,
    focusedLeadingIconColor = Blue,
    unfocusedLeadingIconColor = TextSecondary,
    focusedTrailingIconColor = Blue,
    unfocusedTrailingIconColor = TextSecondary,
    errorTrailingIconColor = ErrorRed
)

@Composable
private fun BlueActionButton(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(14.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.03f else 1f, label = "blueActionFocus")

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(Blue)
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
                tint = Color.White,
                modifier = Modifier.size(20.dp)
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = label,
                color = Color.White,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold
            )
        }
    }
}

private fun String.digitsOnly(maxLength: Int): String = filter { it.isDigit() }.take(maxLength)
