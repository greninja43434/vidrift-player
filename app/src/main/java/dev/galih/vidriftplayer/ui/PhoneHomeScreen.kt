package dev.galih.vidriftplayer.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsFocusedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import dev.galih.vidriftplayer.ui.theme.Blue
import dev.galih.vidriftplayer.ui.theme.Ink
import dev.galih.vidriftplayer.ui.theme.OutlineColor
import dev.galih.vidriftplayer.ui.theme.SurfaceColor
import dev.galih.vidriftplayer.ui.theme.TextMuted
import dev.galih.vidriftplayer.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import kotlin.math.abs

/**
 * Phone home rebuilt from the approved Netflix-style mock: greeting, blue
 * filter chips, swipeable backdrop carousel, Continue Watching, More for you
 * and a floating bottom dock. No login or account surface.
 */
@Composable
fun PhoneHomeScreen(
    heroCards: List<HomeCard>,
    continueTitle: String,
    continueCards: List<HomeCard>,
    moreCards: List<HomeCard>,
    selectedChip: HomeChip,
    onChipSelected: (HomeChip) -> Unit,
    onPlayCard: (HomeCard) -> Unit,
    onOpenPlayDialog: () -> Unit,
    onOpenSearchDialog: () -> Unit,
    onOpenProfile: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val continueIndex = if (heroCards.isNotEmpty()) 3 else 2

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    listOf(Color(0xFF0D1118), Color(0xFF07090C), Ink, Ink)
                )
            )
    ) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "greeting") {
                GreetingRow(
                    onOpenPlayDialog = onOpenPlayDialog,
                    onOpenSearchDialog = onOpenSearchDialog
                )
            }
            item(key = "chips") {
                HomeChipsRow(
                    selectedChip = selectedChip,
                    onChipSelected = onChipSelected
                )
            }
            if (heroCards.isNotEmpty()) {
                item(key = "hero") {
                    HeroCarousel(heroCards = heroCards, onPlayCard = onPlayCard)
                }
            }
            item(key = "continue") {
                ContinueSection(
                    title = continueTitle,
                    cards = continueCards,
                    onPlayCard = onPlayCard
                )
            }
            item(key = "more") {
                MoreSection(cards = moreCards, onPlayCard = onPlayCard)
            }
        }

        // Scrim so content scrolls under the floating dock gracefully.
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .fillMaxWidth()
                .height(88.dp)
                .background(
                    Brush.verticalGradient(
                        listOf(Color.Transparent, Ink.copy(alpha = 0.96f))
                    )
                )
        )

        BottomNavDock(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 4.dp),
            onHome = { scope.launch { listState.animateScrollToItem(0) } },
            onSearch = onOpenSearchDialog,
            onSaved = { scope.launch { listState.animateScrollToItem(continueIndex) } },
            onProfile = onOpenProfile
        )
    }
}

@Composable
private fun GreetingRow(
    onOpenPlayDialog: () -> Unit,
    onOpenSearchDialog: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = "Good evening!",
                color = TextSecondary,
                fontSize = 14.sp,
                lineHeight = 17.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = "Galih",
                color = Color.White,
                fontSize = 24.sp,
                lineHeight = 28.sp,
                fontWeight = FontWeight.Bold
            )
        }
        CircleIconButton(
            icon = AppIcons.Link,
            contentDescription = "Play from a link or ID",
            showBadge = true,
            onClick = onOpenPlayDialog
        )
        Spacer(Modifier.width(8.dp))
        CircleIconButton(
            icon = AppIcons.Search,
            contentDescription = "Search movies and shows",
            showBadge = false,
            onClick = onOpenSearchDialog
        )
    }
}

@Composable
private fun CircleIconButton(
    icon: ImageVector,
    contentDescription: String,
    showBadge: Boolean,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Box(
        modifier = Modifier
            .size(36.dp)
            .clip(CircleShape)
            .background(SurfaceColor)
            .border(1.dp, OutlineColor, CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = Color.White,
            modifier = Modifier.size(19.dp)
        )
        if (showBadge) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(top = 7.dp, end = 7.dp)
                    .size(6.dp)
                    .clip(CircleShape)
                    .background(Blue)
            )
        }
    }
}

@Composable
private fun HomeChipsRow(
    selectedChip: HomeChip,
    onChipSelected: (HomeChip) -> Unit
) {
    Row(
        modifier = Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        HomeChip.entries.forEach { chip ->
            HomeChipPill(
                chip = chip,
                selected = chip == selectedChip,
                onClick = { onChipSelected(chip) }
            )
        }
    }
}

@Composable
private fun HomeChipPill(
    chip: HomeChip,
    selected: Boolean,
    onClick: () -> Unit
) {
    val shape = RoundedCornerShape(50)
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val scale by animateFloatAsState(if (focused) 1.04f else 1f, label = "chipFocus")
    val borderColor = when {
        focused -> Color.White
        selected -> Color.Transparent
        else -> OutlineColor
    }

    Box(
        modifier = Modifier
            .height(34.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
            }
            .clip(shape)
            .background(if (selected) Blue else SurfaceColor)
            .border(if (focused) 2.dp else 1.dp, borderColor, shape)
            .selectable(
                selected = selected,
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Tab,
                onClick = onClick
            )
            .padding(horizontal = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(
            text = chip.label,
            color = Color.White,
            fontSize = 14.sp,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal,
            maxLines = 1
        )
    }
}

@Composable
private fun HeroCarousel(
    heroCards: List<HomeCard>,
    onPlayCard: (HomeCard) -> Unit
) {
    if (heroCards.isEmpty()) return

    // Virtual paging loops the carousel so both side peeks are visible from page 0.
    val virtualCount = heroCards.size * 1000
    val startPage = remember(heroCards.size) {
        (virtualCount / 2) - ((virtualCount / 2) % heroCards.size)
    }
    val pagerState = rememberPagerState(initialPage = startPage, pageCount = { virtualCount })
    val currentIndex = pagerState.currentPage % heroCards.size
    val currentCard = heroCards.getOrNull(currentIndex)

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        HorizontalPager(
            state = pagerState,
            contentPadding = PaddingValues(horizontal = 42.dp),
            pageSpacing = 8.dp,
            modifier = Modifier
                .fillMaxWidth()
                .height(194.dp)
        ) { page ->
            val card = heroCards[page % heroCards.size]
            val pageInteraction = remember(page) { MutableInteractionSource() }
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        val offset = abs(
                            (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                        ).coerceIn(0f, 1f)
                        val scale = 1f - 0.12f * offset
                        scaleX = scale
                        scaleY = scale
                    }
                    .clip(RoundedCornerShape(26.dp))
                    .clickable(
                        interactionSource = pageInteraction,
                        indication = LocalIndication.current,
                        role = Role.Button,
                        onClickLabel = "Play ${card.title}",
                        onClick = { onPlayCard(card) }
                    )
            ) {
                ArtworkImage(
                    backdropRes = card.backdropRes,
                    title = card.title,
                    modifier = Modifier.fillMaxSize(),
                    contentScale = ContentScale.Crop
                )
            }
        }

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = currentCard?.title.orEmpty(),
                color = Color.White,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.width(8.dp))
            Text(
                text = "Featured today",
                color = TextSecondary,
                fontSize = 14.sp,
                maxLines = 1,
                modifier = Modifier.weight(1f)
            )
            Row(
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                heroCards.indices.forEach { index ->
                    val active = index == currentIndex
                    Box(
                        modifier = Modifier
                            .height(4.dp)
                            .width(if (active) 18.dp else 4.dp)
                            .clip(CircleShape)
                            .background(if (active) Blue else Color(0xFF3B414C))
                    )
                }
            }
        }
    }
}

@Composable
private fun ContinueSection(
    title: String,
    cards: List<HomeCard>,
    onPlayCard: (HomeCard) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            text = title,
            color = Color.White,
            fontSize = 17.sp,
            lineHeight = 22.sp,
            fontWeight = FontWeight.Bold
        )
        if (cards.isEmpty()) {
            Text(
                text = "Nothing in progress yet — start a title and your spot will show up here.",
                color = TextSecondary,
                fontSize = 14.sp,
                lineHeight = 19.sp
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(items = cards, key = { it.id }) { card ->
                    ContinueCard(card = card, onClick = { onPlayCard(card) })
                }
            }
        }
    }
}

@Composable
private fun ContinueCard(
    card: HomeCard,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .width(172.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = "Resume ${card.title}",
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .width(172.dp)
                .height(82.dp)
                .clip(RoundedCornerShape(16.dp))
        ) {
            ArtworkImage(
                backdropRes = card.backdropRes,
                title = card.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(
                        Brush.verticalGradient(
                            colors = listOf(Color.Transparent, Color.Black.copy(alpha = 0.86f)),
                            startY = 170f
                        )
                    )
            )
            card.overlayLabel?.let { label ->
                Text(
                    text = label,
                    color = Color.White,
                    fontSize = 14.sp,
                    lineHeight = 18.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(
                            start = 10.dp,
                            end = 10.dp,
                            bottom = if (card.progress != null) 13.dp else 9.dp
                        )
                )
            }
            card.progress?.let { progress ->
                Box(
                    modifier = Modifier
                        .align(Alignment.BottomStart)
                        .padding(start = 10.dp, end = 10.dp, bottom = 6.dp)
                        .fillMaxWidth()
                        .height(3.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.28f))
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress.coerceIn(0.02f, 1f))
                            .fillMaxHeight()
                            .clip(CircleShape)
                            .background(Blue)
                    )
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = card.title,
            color = Color.White,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = card.meta,
            color = TextSecondary,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun MoreSection(
    cards: List<HomeCard>,
    onPlayCard: (HomeCard) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = "More for you",
                color = Color.White,
                fontSize = 17.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.weight(1f)
            )
            Icon(
                imageVector = AppIcons.ChevronRight,
                contentDescription = null,
                tint = Blue,
                modifier = Modifier.size(20.dp)
            )
        }
        if (cards.isEmpty()) {
            Text(
                text = "No titles in this category yet.",
                color = TextSecondary,
                fontSize = 14.sp
            )
        } else {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                items(items = cards, key = { it.id }) { card ->
                    MoreCard(card = card, onClick = { onPlayCard(card) })
                }
            }
        }
    }
}

@Composable
private fun MoreCard(
    card: HomeCard,
    onClick: () -> Unit
) {
    val interactionSource = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .width(172.dp)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = "Play ${card.title}",
                onClick = onClick
            )
    ) {
        Box(
            modifier = Modifier
                .width(172.dp)
                .height(78.dp)
                .clip(RoundedCornerShape(16.dp))
        ) {
            ArtworkImage(
                backdropRes = card.backdropRes,
                title = card.title,
                modifier = Modifier.fillMaxSize(),
                contentScale = ContentScale.Crop
            )
        }
        Spacer(Modifier.height(6.dp))
        Text(
            text = card.title,
            color = Color.White,
            fontSize = 15.sp,
            lineHeight = 20.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Spacer(Modifier.height(2.dp))
        Text(
            text = card.meta,
            color = TextSecondary,
            fontSize = 14.sp,
            lineHeight = 18.sp,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun BottomNavDock(
    modifier: Modifier = Modifier,
    onHome: () -> Unit,
    onSearch: () -> Unit,
    onSaved: () -> Unit,
    onProfile: () -> Unit
) {
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .height(50.dp),
        shape = RoundedCornerShape(25.dp),
        color = Color(0xFF12151A),
        border = BorderStroke(1.dp, OutlineColor)
    ) {
        Row(modifier = Modifier.fillMaxSize()) {
            NavDockItem(
                icon = AppIcons.Home,
                contentDescription = "Home",
                active = true,
                onClick = onHome,
                modifier = Modifier.weight(1f)
            )
            NavDockItem(
                icon = AppIcons.Search,
                contentDescription = "Search movies and shows",
                active = false,
                onClick = onSearch,
                modifier = Modifier.weight(1f)
            )
            NavDockItem(
                icon = AppIcons.Bookmark,
                contentDescription = "Continue watching",
                active = false,
                onClick = onSaved,
                modifier = Modifier.weight(1f)
            )
            NavDockItem(
                icon = AppIcons.Person,
                contentDescription = "Local profile",
                active = false,
                onClick = onProfile,
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun NavDockItem(
    icon: ImageVector,
    contentDescription: String,
    active: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val interactionSource = remember { MutableInteractionSource() }
    val focused by interactionSource.collectIsFocusedAsState()
    val shape = RoundedCornerShape(18.dp)
    Box(
        modifier = modifier
            .fillMaxHeight()
            .padding(vertical = 4.dp, horizontal = 8.dp)
            .clip(shape)
            .border(if (focused) 1.5.dp else 0.dp, if (focused) Blue else Color.Transparent, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                role = Role.Button,
                onClickLabel = contentDescription,
                onClick = onClick
            ),
        contentAlignment = Alignment.Center
    ) {
        Icon(
            imageVector = icon,
            contentDescription = contentDescription,
            tint = if (active) Color.White else TextMuted,
            modifier = Modifier.size(22.dp)
        )
    }
}
