package dev.galih.vidriftplayer.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.galih.vidriftplayer.ui.theme.Blue
import dev.galih.vidriftplayer.ui.theme.Ink
import dev.galih.vidriftplayer.ui.theme.InkSoft
import dev.galih.vidriftplayer.ui.theme.OutlineColor
import dev.galih.vidriftplayer.ui.theme.SurfaceColor
import dev.galih.vidriftplayer.ui.theme.TextPrimary
import dev.galih.vidriftplayer.ui.theme.TextSecondary

private const val TV_ROW_SLOTS = 4
private const val TV_CONTINUE_TITLE = "Continue Watching"

private val TvCardShape = RoundedCornerShape(16.dp)
private val TvPillShape = RoundedCornerShape(50)

private const val FOCUS_ANIM_MS = 140
private const val FOCUS_SCALE = 1.04f
private const val MINI_FOCUS_SCALE = 1.03f

/**
 * Android TV home screen (10-foot UI, designed for a 960x540 dp viewport).
 *
 * One comfortable row of actions at the top (brand + greeting on the left, a
 * single search/paste pill on the right), then two rows of four equal-width
 * artwork cards. Everything that can be pressed is a real focus target so the
 * D-pad moves naturally; focus starts on the first Continue Watching card (or
 * the search pill when that row is empty). The content scrolls vertically on
 * shorter viewports so nothing gets clipped.
 */
@Composable
fun TvHomeScreen(
    continueTitle: String,
    continueCards: List<HomeCard>,
    moreCards: List<HomeCard>,
    onPlayCard: (HomeCard) -> Unit,
    onOpenSearch: () -> Unit,
    modifier: Modifier = Modifier
) {
    val topCards = remember(continueCards) { continueCards.take(TV_ROW_SLOTS) }
    val picks = remember(moreCards) { moreCards.take(TV_ROW_SLOTS) }

    val firstCardFocus = remember { FocusRequester() }
    val searchFocus = remember { FocusRequester() }

    LaunchedEffect(Unit) {
        // Let the first layout pass attach the focus targets, then land focus
        // on the first card; fall back to search when the first row is empty.
        withFrameNanos { }
        runCatching {
            if (topCards.isNotEmpty()) {
                firstCardFocus.requestFocus()
            } else {
                searchFocus.requestFocus()
            }
        }
    }

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(InkSoft, Color(0xFF07090C), Ink)
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 30.dp, vertical = 22.dp)
        ) {
            TvTopBar(
                onOpenSearch = onOpenSearch,
                searchFocus = searchFocus
            )

            Spacer(Modifier.height(14.dp))

            TvSectionHeader(
                title = continueTitle,
                note = if (continueTitle == TV_CONTINUE_TITLE) "Saved on this device" else null
            )
            Spacer(Modifier.height(8.dp))

            if (topCards.isEmpty()) {
                TvEmptyRow("Nothing to continue yet. Search or paste a link to start watching.")
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(17.dp)
                ) {
                    for (slot in 0 until TV_ROW_SLOTS) {
                        val card = topCards.getOrNull(slot)
                        if (card == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            key(card.id) {
                                TvContinueCard(
                                    card = card,
                                    onClick = { onPlayCard(card) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .then(
                                            if (slot == 0) {
                                                Modifier.focusRequester(firstCardFocus)
                                            } else {
                                                Modifier
                                            }
                                        )
                                )
                            }
                        }
                    }
                }
            }

            Spacer(Modifier.height(14.dp))

            TvSectionHeader(title = "More for you", showChevron = true)
            Spacer(Modifier.height(8.dp))

            if (picks.isEmpty()) {
                TvEmptyRow("More titles will show up here.")
            } else {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(17.dp)
                ) {
                    for (slot in 0 until TV_ROW_SLOTS) {
                        val card = picks.getOrNull(slot)
                        if (card == null) {
                            Spacer(Modifier.weight(1f))
                        } else {
                            key(card.id) {
                                TvPickCard(
                                    card = card,
                                    onClick = { onPlayCard(card) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TvTopBar(
    onOpenSearch: () -> Unit,
    searchFocus: FocusRequester
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "VIDRIFT PLAYER",
                color = Blue,
                fontSize = 14.sp,
                lineHeight = 17.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.6.sp,
                maxLines = 1
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Good evening, Galih.",
                color = TextPrimary,
                fontSize = 28.sp,
                lineHeight = 33.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(20.dp))
        TvSearchPill(
            onClick = onOpenSearch,
            modifier = Modifier.focusRequester(searchFocus)
        )
    }
}

@Composable
private fun TvSearchPill(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused) MINI_FOCUS_SCALE else 1f,
        animationSpec = tween(durationMillis = FOCUS_ANIM_MS),
        label = "tvSearchPillScale"
    )
    val contentColor = if (focused) TextPrimary else TextSecondary

    Row(
        modifier = modifier
            .width(330.dp)
            .height(44.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(TvPillShape)
            .background(SurfaceColor)
            .border(
                width = if (focused) 2.dp else 1.dp,
                color = if (focused) Blue else OutlineColor,
                shape = TvPillShape
            )
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = "Search movies and shows",
                role = Role.Button,
                onClick = onClick
            )
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = AppIcons.Search,
            contentDescription = null,
            tint = contentColor,
            modifier = Modifier.size(20.dp)
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = "Search movies and shows…",
            color = contentColor,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun TvSectionHeader(
    title: String,
    note: String? = null,
    showChevron: Boolean = false
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = title,
            color = TextPrimary,
            fontSize = 18.sp,
            lineHeight = 23.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f)
        )
        if (note != null) {
            Spacer(Modifier.width(12.dp))
            Text(
                text = note,
                color = TextSecondary,
                fontSize = 14.sp,
                lineHeight = 18.sp,
                maxLines = 1
            )
        }
        if (showChevron) {
            // Decorative affordance for the quick-picks rail; never focusable.
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = null,
                tint = Blue,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

/**
 * Row 1 card: artwork with an optional progress bar, captions underneath and
 * the blue focus ring drawn on the artwork so the caption never shifts.
 */
@Composable
private fun TvContinueCard(
    card: HomeCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused) FOCUS_SCALE else 1f,
        animationSpec = tween(durationMillis = FOCUS_ANIM_MS),
        label = "tvContinueCardScale"
    )

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = "Play ${card.title}",
                role = Role.Button,
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(214f / 136f)
                .clip(TvCardShape)
                .then(if (focused) Modifier.border(3.dp, Blue, TvCardShape) else Modifier)
        ) {
            ArtworkImage(
                backdropRes = card.backdropRes,
                title = card.title,
                modifier = Modifier.matchParentSize(),
                contentScale = ContentScale.Crop
            )
            if (focused) {
                Box(
                    modifier = Modifier
                        .matchParentSize()
                        .background(Blue.copy(alpha = 0.12f))
                )
            }
            val progress = card.progress
            if (progress != null) {
                TvProgressBar(
                    progress = progress,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(start = 10.dp, end = 10.dp, bottom = 8.dp)
                        .fillMaxWidth()
                        .height(4.dp)
                )
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            text = card.title,
            color = TextPrimary,
            fontSize = 16.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = card.meta,
            color = TextSecondary,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp)
        )
    }
}

@Composable
private fun TvProgressBar(
    progress: Float,
    modifier: Modifier = Modifier
) {
    val fraction = progress.coerceIn(0f, 1f)
    Box(
        modifier = modifier
            .clip(TvPillShape)
            .background(Color.White.copy(alpha = 0.28f))
    ) {
        Box(
            modifier = Modifier
                .fillMaxHeight()
                .fillMaxWidth(fraction)
                .clip(TvPillShape)
                .background(Blue)
        )
    }
}

/**
 * Row 2 tile: artwork with a bottom scrim and the title/meta inside the tile.
 * The whole tile is one focus/click target.
 */
@Composable
private fun TvPickCard(
    card: HomeCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(
        targetValue = if (focused) FOCUS_SCALE else 1f,
        animationSpec = tween(durationMillis = FOCUS_ANIM_MS),
        label = "tvPickCardScale"
    )

    Box(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .aspectRatio(214f / 150f)
            .clip(TvCardShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClickLabel = "Play ${card.title}",
                role = Role.Button,
                onClick = onClick
            )
            .then(if (focused) Modifier.border(3.dp, Blue, TvCardShape) else Modifier)
    ) {
        ArtworkImage(
            backdropRes = card.backdropRes,
            title = card.title,
            modifier = Modifier.matchParentSize(),
            contentScale = ContentScale.Crop
        )
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .fillMaxHeight(0.62f)
                .background(
                    Brush.verticalGradient(
                        listOf(
                            Color.Transparent,
                            Color.Black.copy(alpha = 0.55f),
                            Color.Black.copy(alpha = 0.88f)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .align(Alignment.BottomStart)
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 11.dp)
        ) {
            Text(
                text = card.title,
                color = Color.White,
                fontSize = 17.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = card.meta,
                color = Color(0xFFC6CDD8),
                fontSize = 14.sp,
                lineHeight = 18.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

/** Quiet placeholder used only when a row receives no cards. */
@Composable
private fun TvEmptyRow(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .clip(TvCardShape)
            .background(SurfaceColor)
            .border(1.dp, OutlineColor, TvCardShape)
            .padding(horizontal = 20.dp),
        contentAlignment = Alignment.CenterStart
    ) {
        Text(
            text = text,
            color = TextSecondary,
            fontSize = 15.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Medium
        )
    }
}
