package dev.galih.vidriftplayer.ui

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
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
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
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import dev.galih.vidriftplayer.data.WatchEntry
import dev.galih.vidriftplayer.ui.theme.Blue
import dev.galih.vidriftplayer.ui.theme.Ink
import dev.galih.vidriftplayer.ui.theme.OutlineColor
import dev.galih.vidriftplayer.ui.theme.SurfaceColor
import dev.galih.vidriftplayer.ui.theme.SurfaceHigh
import dev.galih.vidriftplayer.ui.theme.TextMuted
import dev.galih.vidriftplayer.ui.theme.TextPrimary
import dev.galih.vidriftplayer.ui.theme.TextSecondary

/**
 * Movie/show search by title, shared by phone and Android TV.
 *
 * Vidrift's docs expose playback URLs and player events, not a title-search
 * endpoint, so the search index is the curated on-device catalog. The direct
 * "link or ID" entry stays one tap away at the bottom for arbitrary embeds.
 */
@Composable
fun SearchDialog(
    entries: List<WatchEntry>,
    onDismiss: () -> Unit,
    onPlayCard: (HomeCard) -> Unit,
    onOpenDirectLink: () -> Unit,
    autoFocus: Boolean = false
) {
    val focusManager = LocalFocusManager.current
    var query by rememberSaveable { mutableStateOf("") }
    val results = remember(query) { Catalog.search(query) }
    val fieldFocus = remember { FocusRequester() }

    LaunchedEffect(autoFocus) {
        if (autoFocus) {
            withFrameNanos { }
            runCatching { fieldFocus.requestFocus() }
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
                .padding(horizontal = 16.dp, vertical = 20.dp),
            contentAlignment = Alignment.Center
        ) {
            Surface(
                modifier = Modifier
                    .widthIn(max = 600.dp)
                    .fillMaxWidth()
                    .heightIn(max = 640.dp),
                shape = RoundedCornerShape(24.dp),
                color = SurfaceColor,
                border = BorderStroke(1.dp, OutlineColor)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Row(verticalAlignment = Alignment.Top) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Search",
                                color = TextPrimary,
                                fontSize = 20.sp,
                                lineHeight = 25.sp,
                                fontWeight = FontWeight.Bold
                            )
                            Spacer(Modifier.height(3.dp))
                            Text(
                                text = "Find a movie or show by name.",
                                color = TextSecondary,
                                fontSize = 14.sp,
                                lineHeight = 19.sp
                            )
                        }
                        IconButton(onClick = onDismiss) {
                            Icon(
                                imageVector = AppIcons.Close,
                                contentDescription = "Close search",
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    OutlinedTextField(
                        value = query,
                        onValueChange = { query = it.take(60) },
                        modifier = Modifier.fillMaxWidth().focusRequester(fieldFocus),
                        singleLine = true,
                        placeholder = {
                            Text(
                                text = "Search movies and shows…",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = AppIcons.Search,
                                contentDescription = null,
                                tint = TextSecondary,
                                modifier = Modifier.size(20.dp)
                            )
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                IconButton(onClick = { query = "" }) {
                                    Icon(
                                        imageVector = AppIcons.Close,
                                        contentDescription = "Clear search",
                                        tint = TextSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        },
                        shape = RoundedCornerShape(16.dp),
                        colors = searchFieldColors(),
                        textStyle = TextStyle(fontSize = 15.sp, lineHeight = 21.sp),
                        keyboardOptions = KeyboardOptions(
                            keyboardType = KeyboardType.Text,
                            imeAction = ImeAction.Search
                        ),
                        keyboardActions = KeyboardActions(onSearch = { focusManager.clearFocus() })
                    )

                    Text(
                        text = when {
                            query.isBlank() -> "All titles"
                            results.size == 1 -> "1 result"
                            else -> "${results.size} results"
                        },
                        color = TextSecondary,
                        fontSize = 14.sp,
                        lineHeight = 18.sp
                    )

                    if (results.isEmpty()) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = "No titles match “${query.trim()}”.",
                                color = TextPrimary,
                                fontSize = 16.sp,
                                lineHeight = 21.sp,
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Try another movie or show name, or play a direct link or ID below.",
                                color = TextSecondary,
                                fontSize = 14.sp,
                                lineHeight = 19.sp
                            )
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            results.forEach { item ->
                                key(item.id) {
                                    SearchResultRow(
                                        item = item,
                                        onClick = {
                                            onPlayCard(HomeFeed.cardForItem(item, entries))
                                        }
                                    )
                                }
                            }
                        }
                    }

                    DirectLinkRow(onClick = onOpenDirectLink)
                }
            }
        }
    }
}

@Composable
private fun SearchResultRow(
    item: CatalogItem,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(16.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.015f else 1f, label = "searchRowFocus")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (focused) SurfaceHigh else Ink.copy(alpha = 0.55f))
            .border(2.dp, if (focused) Blue else Color.Transparent, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = "Play ${item.title}",
                onClick = onClick
            )
            .padding(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(
            modifier = Modifier
                .width(104.dp)
                .height(58.dp)
                .clip(RoundedCornerShape(12.dp))
        ) {
            ArtworkImage(
                backdropRes = item.backdropRes,
                title = item.title,
                modifier = Modifier.fillMaxWidth().height(58.dp),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                color = TextPrimary,
                fontSize = 16.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "${kindLabel(item)} · ${item.year}",
                color = TextSecondary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                maxLines = 1
            )
        }
        Spacer(Modifier.width(10.dp))
        Box(
            modifier = Modifier
                .size(34.dp)
                .clip(CircleShape)
                .background(Blue),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = AppIcons.Play,
                contentDescription = null,
                tint = Color.White,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun DirectLinkRow(onClick: () -> Unit) {
    val shape = RoundedCornerShape(14.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(48.dp)
            .clip(shape)
            .background(if (focused) Blue.copy(alpha = 0.2f) else Blue.copy(alpha = 0.1f))
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Blue else Blue.copy(alpha = 0.35f),
                shape = shape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = "Play from a direct link or ID",
                onClick = onClick
            )
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = AppIcons.Link,
            contentDescription = null,
            tint = Blue,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "Have a direct link or ID? Play from a link",
            color = Blue,
            fontSize = 14.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        Icon(
            imageVector = AppIcons.ChevronRight,
            contentDescription = null,
            tint = Blue,
            modifier = Modifier.size(18.dp)
        )
    }
}

private fun kindLabel(item: CatalogItem): String = when (item.kind) {
    CatalogKind.MOVIE -> "Film"
    CatalogKind.SERIES -> "Series"
    CatalogKind.ANIME -> "Anime"
}

@Composable
private fun searchFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedContainerColor = Ink.copy(alpha = 0.65f),
    unfocusedContainerColor = Ink.copy(alpha = 0.65f),
    cursorColor = Blue,
    focusedBorderColor = Blue,
    unfocusedBorderColor = OutlineColor,
    focusedLabelColor = Blue,
    unfocusedLabelColor = TextSecondary,
    focusedPlaceholderColor = TextMuted,
    unfocusedPlaceholderColor = TextMuted,
    focusedLeadingIconColor = Blue,
    unfocusedLeadingIconColor = TextSecondary,
    focusedTrailingIconColor = TextSecondary,
    unfocusedTrailingIconColor = TextSecondary
)
