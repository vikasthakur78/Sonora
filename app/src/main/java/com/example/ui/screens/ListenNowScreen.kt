package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.YtmBrowseCard
import com.example.data.YtmHomeChip
import com.example.data.YtmHomeResponse
import com.example.model.ImportedTrack
import com.example.model.UiState
import com.example.model.YouTubePlaylistPreview
import com.example.player.PlaybackUiState
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ArtworkReadabilityScrim
import com.example.ui.components.DitheredPortraitBackdrop
import com.example.ui.components.FolderTabGlassCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiquidHorizontalLensBox
import com.example.ui.components.LiquidPillButton
import com.example.ui.components.PagerIndicatorDots
import com.example.ui.components.PixelMatrixLoader
import com.example.ui.components.TopRightMenuButton
import com.example.ui.components.TrackRowItem
import com.example.ui.components.formatDuration
import com.example.ui.components.liquidHorizontalChipWarp
import com.example.ui.components.liquidPressScale
import com.example.ui.components.perspectiveCarouselItem
import com.example.ui.theme.LocalSonoraArtistAlbumArtEnabled
import com.example.ui.theme.LocalSonoraHapticsEnabled
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import com.example.viewmodel.SonoraViewModel
import com.example.viewmodel.YouTubeDiscoverFeed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ListenNowScreen(
    selectedGenre: String,
    discoverFeedState: UiState<YouTubeDiscoverFeed>,
    playbackState: PlaybackUiState,
    recentlyPlayedTracks: List<ImportedTrack> = emptyList(),
    localTracksCount: Int = 0,
    totalPlaysCount: Int = 0,
    likedTrackIds: Set<String>,
    bottomContentPadding: PaddingValues,
    onSelectGenre: (String) -> Unit,
    onRefreshFeed: () -> Unit,
    onOpenLocalMusic: () -> Unit = {},
    onPlayTrack: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onOpenYouTubeFolder: (YouTubePlaylistPreview) -> Unit,
    onSeeAllStations: (String, List<YouTubePlaylistPreview>) -> Unit = { _, _ -> },
    onTrackLongPress: (ImportedTrack, List<ImportedTrack>) -> Unit = { _, _ -> },
    onToggleLike: (ImportedTrack) -> Unit,
    onAddToPlaylistClick: (ImportedTrack) -> Unit,
    onOpenMenu: () -> Unit,
    homeResponse: YtmHomeResponse = YtmHomeResponse(),
    isLoadingHome: Boolean = false,
    selectedHomeChipParams: String? = null,
    onSelectHomeChip: (YtmHomeChip) -> Unit = {},
    onOpenBrowseCard: (YtmBrowseCard, List<ImportedTrack>) -> Unit = { _, _ -> },
    onExploreSection: (String, String?) -> Unit = { _, _ -> }
) {
    val glass = SonoraTheme.glassColors
    val fonts = SonoraTheme.fonts
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalSonoraHapticsEnabled.current
    val genres = SonoraViewModel.DISCOVER_GENRES
    val fallbackPainter = painterResource(id = R.drawable.img_hero_spatial_sound)
    val dateStamp = remember {
        SimpleDateFormat("EEE d MMM", Locale.US).format(Date()).uppercase(Locale.US)
    }

    val heroArtworkUrl = (discoverFeedState as? UiState.Success)?.data?.tracks?.firstOrNull()?.artworkUrl
        ?: playbackState.currentTrack?.artworkUrl
    val mainListState = rememberLazyListState()
    val feedData = (discoverFeedState as? UiState.Success)?.data
    val uniqueFeedTracks = remember(feedData) { feedData?.tracks.orEmpty().distinctBy { it.trackId } }
    val uniqueFeedStations = remember(feedData) { feedData?.stations.orEmpty().distinctBy { it.playlistId } }
    val carouselTracks = remember(recentlyPlayedTracks, uniqueFeedTracks) {
        if (recentlyPlayedTracks.isNotEmpty()) {
            recentlyPlayedTracks.distinctBy { it.trackId }
        } else {
            uniqueFeedTracks.take(8)
        }
    }
    val quickPickPages = remember(uniqueFeedTracks) { uniqueFeedTracks.chunked(4).take(4) }

    LazyColumn(
        state = mainListState,
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = 0.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        // Editorial Dithered Sculptural Hero Header with scroll-linked parallax + exponential dissolve
        item(key = "listen_hero", contentType = "hero") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(188.dp)
            ) {
                DitheredPortraitBackdrop(
                    artworkUrl = heroArtworkUrl,
                    height = 188.dp,
                    scrollParallaxProvider = {
                        if (mainListState.firstVisibleItemIndex == 0) {
                            mainListState.firstVisibleItemScrollOffset.toFloat()
                        } else {
                            600f
                        }
                    }
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 14.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "N° ${totalPlaysCount.coerceAtLeast(1)}  •  $dateStamp",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.mono,
                                letterSpacing = 1.6.sp
                            ),
                            color = glass.textSecondary
                        )
                        TopRightMenuButton(onClick = onOpenMenu)
                    }

                    Text(
                        text = "Listen",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = fonts.display,
                            fontWeight = fonts.heroDisplayFontWeight,
                            fontSize = fonts.heroDisplayFontSizeSp.sp,
                            lineHeight = (fonts.heroDisplayFontSizeSp + 4f).sp
                        ),
                        color = glass.textPrimary
                    )
                }
            }
        }

        // Mood / Genre Filter Pills with Live YouTube Music Home Chips & Liquid Edge Lens Warp
        item(key = "listen_genre_tabs", contentType = "tabs") {
            val chipRowState = rememberLazyListState()
            val unselectedBorder = glass.glassBorderBright.copy(alpha = if (glass.isDark) 0.45f else 0.35f)
            val unselectedText = glass.textPrimary.copy(alpha = 0.90f)
            val liveChips = homeResponse.chips
            LiquidHorizontalLensBox {
                LazyRow(
                    state = chipRowState,
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (liveChips.isNotEmpty()) {
                        itemsIndexed(liveChips, key = { idx, c -> "ytm_chip_${idx}_${c.params}" }, contentType = { _, _ -> "genre_chip" }) { idx, chip ->
                            val isSelected = selectedHomeChipParams == chip.params || (selectedHomeChipParams == null && chip.isSelected)
                            val interactionSource = remember { MutableInteractionSource() }
                            val pressed by interactionSource.collectIsPressedAsState()
                            val pillColor by animateColorAsState(
                                targetValue = if (isSelected) glass.textPrimary else glass.chipFill,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "homeChip"
                            )
                            Surface(
                                shape = CircleShape,
                                color = pillColor,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) glass.glassBorderBright else unselectedBorder
                                ),
                                modifier = Modifier
                                    .height(36.dp)
                                    .liquidHorizontalChipWarp(chipRowState, idx)
                                    .liquidPressScale(pressed)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = LocalIndication.current
                                    ) { onSelectHomeChip(chip) }
                                    .testTag("ytm_home_chip_${chip.title}")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 15.dp)
                                ) {
                                    Text(
                                        text = chip.title.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.body,
                                            letterSpacing = 1.1.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = if (isSelected) glass.canvas else unselectedText
                                    )
                                }
                            }
                        }
                    } else {
                        itemsIndexed(genres, key = { _, g -> g }, contentType = { _, _ -> "genre_chip" }) { idx, genre ->
                            val isSelected = selectedGenre == genre
                            val interactionSource = remember { MutableInteractionSource() }
                            val pressed by interactionSource.collectIsPressedAsState()
                            val pillColor by animateColorAsState(
                                targetValue = if (isSelected) glass.textPrimary else glass.chipFill,
                                animationSpec = spring(stiffness = Spring.StiffnessMediumLow),
                                label = "genreChip"
                            )
                            Surface(
                                shape = CircleShape,
                                color = pillColor,
                                border = BorderStroke(
                                    1.dp,
                                    if (isSelected) glass.glassBorderBright else unselectedBorder
                                ),
                                modifier = Modifier
                                    .height(36.dp)
                                    .liquidHorizontalChipWarp(chipRowState, idx)
                                    .liquidPressScale(pressed)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = LocalIndication.current
                                    ) { onSelectGenre(genre) }
                                    .testTag("genre_chip_$genre")
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 15.dp)
                                ) {
                                    Text(
                                        text = genre.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.body,
                                            letterSpacing = 1.1.sp,
                                            fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = if (isSelected) glass.canvas else unselectedText
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        if (isLoadingHome && selectedHomeChipParams != null) {
            item(key = "ytm_chip_loading") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PixelMatrixLoader(dotSize = 5.dp, spacing = 3.dp, color = SonoraCrimson)
                    Text(
                        text = "Loading $selectedGenre from YouTube Music…",
                        style = MaterialTheme.typography.labelMedium.copy(fontFamily = fonts.mono),
                        color = glass.textSecondary
                    )
                }
            }
        }

        val cardShelves = homeResponse.shelves.filter { it.cards.isNotEmpty() }
        if (selectedHomeChipParams != null && cardShelves.isNotEmpty()) {
            cardShelves.forEachIndexed { hIdx, shelf ->
                item(key = "ytm_chip_shelf_$hIdx") {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                shelf.strapline?.takeIf { it.isNotBlank() }?.let { strap ->
                                    Text(
                                        text = strap.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.body,
                                            letterSpacing = 1.4.sp
                                        ),
                                        color = glass.textTertiary
                                    )
                                }
                                Text(
                                    text = shelf.title,
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = fonts.headline,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 24.sp
                                    ),
                                    color = glass.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                            if (!shelf.browseId.isNullOrBlank()) {
                                LiquidPillButton(
                                    text = "SEE ALL",
                                    trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    onClick = { onExploreSection(shelf.browseId, shelf.browseParams) }
                                )
                            }
                        }
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(shelf.cards, key = { "ch_${hIdx}_${it.id}" }) { card ->
                                val cardTrack = card.toImportedTrackOrNull()
                                BrowseSquareCard(
                                    card = card,
                                    onClick = { onOpenBrowseCard(card, shelf.tracks) },
                                    onLongClick = if (card.browseId.isNullOrBlank() && cardTrack != null) {
                                        { onTrackLongPress(cardTrack, shelf.tracks) }
                                    } else {
                                        null
                                    }
                                )
                            }
                        }
                    }
                }
            }
        }

        // "PLAYS WITHOUT A CONNECTION" / "On this phone" folder card + SEE ALL > pill
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = "PLAYS WITHOUT A CONNECTION",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.body,
                                letterSpacing = 1.5.sp
                            ),
                            color = glass.textTertiary
                        )
                        Text(
                            text = "On this phone",
                            style = MaterialTheme.typography.titleLarge.copy(
                                fontFamily = fonts.headline,
                                fontWeight = FontWeight.Bold,
                                fontSize = 25.sp
                            ),
                            color = glass.textPrimary
                        )
                    }
                    LiquidPillButton(
                        text = "SEE ALL",
                        trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                        onClick = onOpenLocalMusic
                    )
                }
                Box(modifier = Modifier.width(172.dp)) {
                    FolderTabGlassCard(
                        title = "ON THIS PHONE",
                        subtitle = if (localTracksCount > 0) {
                            "$localTracksCount SONGS • LOCAL"
                        } else {
                            "ALLOW YOUR MUSIC"
                        },
                        actionIcon = Icons.Rounded.FolderOpen,
                        onClick = onOpenLocalMusic,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }

        when (discoverFeedState) {
            is UiState.Loading -> {
                item {
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tintAlpha = 0.10f,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .height(210.dp)
                    ) {
                        Column(
                            modifier = Modifier.fillMaxSize(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Center
                        ) {
                            PixelMatrixLoader(
                                dotSize = 8.dp,
                                spacing = 5.dp,
                                color = SonoraCrimson
                            )
                            Spacer(modifier = Modifier.height(16.dp))
                            Text(
                                text = "Curating $selectedGenre…",
                                style = MaterialTheme.typography.titleSmall,
                                color = glass.textSecondary
                            )
                        }
                    }
                }
            }

            is UiState.Error -> {
                item {
                    GlassSurface(
                        shape = RoundedCornerShape(24.dp),
                        tintAlpha = 0.12f,
                        borderHighlight = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(22.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(SonoraCrimson.copy(alpha = 0.16f)),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.SmartDisplay,
                                    contentDescription = null,
                                    tint = SonoraCrimson,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                            Text(
                                text = "Could Not Load Music Feed",
                                style = MaterialTheme.typography.titleLarge,
                                color = glass.textPrimary,
                                textAlign = TextAlign.Center
                            )
                            Text(
                                text = discoverFeedState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary,
                                textAlign = TextAlign.Center
                            )
                            Button(
                                onClick = onRefreshFeed,
                                colors = ButtonDefaults.buttonColors(containerColor = SonoraCrimson),
                                shape = CircleShape,
                                modifier = Modifier
                                    .fillMaxWidth(0.55f)
                                    .padding(top = 4.dp)
                                    .testTag("retry_youtube_feed")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Refresh,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Retry")
                            }
                        }
                    }
                }
            }

            is UiState.Success -> {
                val carouselHeader = if (recentlyPlayedTracks.isNotEmpty()) "Recently played" else "Featured picks"

                // 3D Perspective Curved Carousel
                if (carouselTracks.isNotEmpty()) {
                    item(key = "listen_carousel", contentType = "carousel") {
                        val carouselState = rememberLazyListState()
                        val currentPage by remember {
                            derivedStateOf { carouselState.firstVisibleItemIndex }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = carouselHeader,
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                            LiquidHorizontalLensBox {
                                LazyRow(
                                    state = carouselState,
                                    contentPadding = PaddingValues(horizontal = 36.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    itemsIndexed(carouselTracks, key = { idx, t -> "rec_${idx}_${t.trackId}" }) { idx, track ->
                                        val interactionSource = remember { MutableInteractionSource() }
                                        val pressed by interactionSource.collectIsPressedAsState()
                                        GlassSurface(
                                            shape = RoundedCornerShape(22.dp),
                                            tintAlpha = 0.08f,
                                            borderHighlight = true,
                                            modifier = Modifier
                                                .width(194.dp)
                                                .height(194.dp)
                                                .perspectiveCarouselItem(carouselState, idx)
                                                .liquidPressScale(pressed)
                                                .clip(RoundedCornerShape(22.dp))
                                                .combinedClickable(
                                                    interactionSource = interactionSource,
                                                    indication = LocalIndication.current,
                                                    onClick = { onPlayTrack(track, carouselTracks) },
                                                    onLongClick = {
                                                        if (hapticsEnabled) {
                                                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                        }
                                                        onTrackLongPress(track, carouselTracks)
                                                    }
                                                )
                                                .testTag("hero_featured_track")
                                        ) {
                                            Box(modifier = Modifier.fillMaxSize()) {
                                                if (LocalSonoraArtistAlbumArtEnabled.current && track.artworkUrl.isNotBlank()) {
                                                    AsyncImage(
                                                        model = track.artworkUrl,
                                                        contentDescription = track.title,
                                                        placeholder = fallbackPainter,
                                                        error = fallbackPainter,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                } else {
                                                    Image(
                                                        painter = fallbackPainter,
                                                        contentDescription = track.title,
                                                        contentScale = ContentScale.Crop,
                                                        modifier = Modifier.fillMaxSize()
                                                    )
                                                }
                                                ArtworkReadabilityScrim(
                                                    topAlpha = 0.08f,
                                                    midAlpha = 0.42f,
                                                    bottomAlpha = 0.90f
                                                )
                                                Column(
                                                    modifier = Modifier
                                                        .align(Alignment.BottomStart)
                                                        .padding(14.dp)
                                                ) {
                                                    Text(
                                                        text = track.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        fontWeight = FontWeight.Bold,
                                                        color = Color.White,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = track.artist,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = Color.White.copy(alpha = 0.78f),
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            PagerIndicatorDots(
                                count = carouselTracks.size,
                                currentIndex = currentPage,
                                listState = carouselState
                            )
                        }
                    }
                }

                // Horizontally Paged 4-Row Frosted Glass "Quick picks" Stack Cards
                if (quickPickPages.isNotEmpty()) {
                    item(key = "listen_quick_picks", contentType = "quick_picks") {
                        val quickState = rememberLazyListState()
                        val quickPage by remember {
                            derivedStateOf { quickState.firstVisibleItemIndex }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Text(
                                text = "Quick picks",
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                                color = glass.textPrimary,
                                modifier = Modifier.padding(horizontal = 20.dp)
                            )
                            LiquidHorizontalLensBox {
                                LazyRow(
                                    state = quickState,
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    itemsIndexed(quickPickPages) { pageIdx, pageTracks ->
                                        GlassSurface(
                                            shape = RoundedCornerShape(22.dp),
                                            tintAlpha = 0.12f,
                                            borderHighlight = true,
                                            modifier = Modifier
                                                .width(316.dp)
                                                .perspectiveCarouselItem(quickState, pageIdx, maxRotationDeg = 8f)
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(vertical = 8.dp),
                                                verticalArrangement = Arrangement.spacedBy(2.dp)
                                            ) {
                                            pageTracks.forEach { track ->
                                                val isCurr = playbackState.currentTrack?.trackId == track.trackId
                                                Row(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .combinedClickable(
                                                            onClick = { onPlayTrack(track, uniqueFeedTracks) },
                                                            onLongClick = {
                                                                if (hapticsEnabled) {
                                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                                }
                                                                onTrackLongPress(track, uniqueFeedTracks)
                                                            }
                                                        )
                                                        .padding(horizontal = 12.dp, vertical = 7.dp),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Box(
                                                        modifier = Modifier
                                                            .size(44.dp)
                                                            .clip(RoundedCornerShape(10.dp))
                                                            .background(glass.chipFill),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        if (LocalSonoraArtistAlbumArtEnabled.current && track.artworkUrl.isNotBlank()) {
                                                            AsyncImage(
                                                                model = track.artworkUrl,
                                                                contentDescription = track.title,
                                                                placeholder = fallbackPainter,
                                                                error = fallbackPainter,
                                                                contentScale = ContentScale.Crop,
                                                                modifier = Modifier.fillMaxSize()
                                                            )
                                                        }
                                                        if (isCurr) {
                                                            Box(
                                                                modifier = Modifier
                                                                    .fillMaxSize()
                                                                    .background(Color(0x9906060C)),
                                                                contentAlignment = Alignment.Center
                                                            ) {
                                                                AnimatedEqualizerBars(
                                                                    isPlaying = playbackState.isPlaying,
                                                                    color = Color.White
                                                                )
                                                            }
                                                        }
                                                    }
                                                    Spacer(modifier = Modifier.width(12.dp))
                                                    Column(modifier = Modifier.weight(1f)) {
                                                        Text(
                                                            text = track.title,
                                                            style = MaterialTheme.typography.titleSmall,
                                                            color = if (isCurr) SonoraCrimson else glass.textPrimary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                        Text(
                                                            text = "${track.artist} • ${formatDuration(track.durationMs)}",
                                                            style = MaterialTheme.typography.bodySmall,
                                                            color = glass.textSecondary,
                                                            maxLines = 1,
                                                            overflow = TextOverflow.Ellipsis
                                                        )
                                                    }
                                                    Icon(
                                                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                                        contentDescription = null,
                                                        tint = glass.textTertiary,
                                                        modifier = Modifier.size(18.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                            }
                            PagerIndicatorDots(
                                count = quickPickPages.size,
                                currentIndex = quickPage,
                                listState = quickState
                            )
                        }
                    }
                }

                // Listen again / Stations 3D perspective carousel
                if (uniqueFeedStations.isNotEmpty()) {
                    item(key = "listen_stations", contentType = "stations") {
                        val stationsState = rememberLazyListState()
                        val stationPage by remember {
                            derivedStateOf { stationsState.firstVisibleItemIndex }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Listen again",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = glass.textPrimary
                                )
                                LiquidPillButton(
                                    text = "SEE ALL",
                                    trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    onClick = { onSeeAllStations("Listen again", uniqueFeedStations) },
                                    modifier = Modifier.testTag("listen_again_see_all")
                                )
                            }
                            LiquidHorizontalLensBox {
                                LazyRow(
                                    state = stationsState,
                                    contentPadding = PaddingValues(horizontal = 28.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    itemsIndexed(
                                        uniqueFeedStations,
                                        key = { _, s -> s.playlistId },
                                        contentType = { _, _ -> "station_card" }
                                    ) { idx, station ->
                                        YouTubeStationCard(
                                            station = station,
                                            onClick = { onOpenYouTubeFolder(station) },
                                            modifier = Modifier.perspectiveCarouselItem(stationsState, idx, maxRotationDeg = 13f)
                                        )
                                    }
                                }
                            }
                            PagerIndicatorDots(
                                count = uniqueFeedStations.size,
                                currentIndex = stationPage,
                                listState = stationsState
                            )
                        }
                    }

                    // Trending community playlists Folder-Tab Carousel (matching video reference)
                    item(key = "listen_community", contentType = "community") {
                        val communityState = rememberLazyListState()
                        val communityPage by remember {
                            derivedStateOf { communityState.firstVisibleItemIndex }
                        }
                        val reversedStations = remember(uniqueFeedStations) { uniqueFeedStations.reversed() }
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "Trending community playlists",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = glass.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                LiquidPillButton(
                                    text = "SEE ALL",
                                    trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                    onClick = { onSeeAllStations("Trending Community Playlists", reversedStations) },
                                    modifier = Modifier.testTag("community_playlists_see_all")
                                )
                            }
                            LiquidHorizontalLensBox {
                                LazyRow(
                                    state = communityState,
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    itemsIndexed(
                                        reversedStations,
                                        key = { idx, s -> "comm_${idx}_${s.playlistId}" },
                                        contentType = { _, _ -> "folder_card" }
                                    ) { idx, station ->
                                        Box(
                                            modifier = Modifier
                                                .width(172.dp)
                                                .perspectiveCarouselItem(communityState, idx, maxRotationDeg = 10f)
                                        ) {
                                            FolderTabGlassCard(
                                                title = station.title,
                                                subtitle = station.channelTitle,
                                                artworkUrl = station.artworkUrl,
                                                fallbackResId = R.drawable.img_cover_cyber_echo,
                                                onClick = { onOpenYouTubeFolder(station) },
                                                modifier = Modifier.fillMaxWidth()
                                            )
                                        }
                                    }
                                }
                            }
                            PagerIndicatorDots(
                                count = reversedStations.size,
                                currentIndex = communityPage,
                                listState = communityState
                            )
                        }
                    }
                }

                item(key = "listen_tracks_header", contentType = "section_header") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (discoverFeedState.data.genre == "Trending") "Trending Tracks" else "${discoverFeedState.data.genre} Picks",
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.textPrimary
                        )
                        Text(
                            text = "${uniqueFeedTracks.size} tracks",
                            style = MaterialTheme.typography.labelMedium,
                            color = glass.textSecondary
                        )
                    }
                }

                    items(
                    items = uniqueFeedTracks,
                    key = { it.trackId },
                    contentType = { "track_row" }
                ) { track ->
                    TrackRowItem(
                        track = track,
                        isCurrentTrack = playbackState.currentTrack?.trackId == track.trackId,
                        isPlaying = playbackState.isPlaying && playbackState.currentTrack?.trackId == track.trackId,
                        isLiked = likedTrackIds.contains(track.trackId),
                        onPlayClick = { onPlayTrack(track, uniqueFeedTracks) },
                        onLongClick = { onTrackLongPress(track, uniqueFeedTracks) },
                        onToggleLike = { onToggleLike(track) },
                        onAddToPlaylistClick = { onAddToPlaylistClick(track) },
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }

                // Live YouTube Music FEmusic_home shelves (Albums, Artists, Videos, Playlists)
                if (selectedHomeChipParams == null) {
                    cardShelves.forEachIndexed { hIdx, shelf ->
                        item(key = "ytm_home_shelf_$hIdx") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(
                                        modifier = Modifier.weight(1f),
                                        verticalArrangement = Arrangement.spacedBy(2.dp)
                                    ) {
                                        shelf.strapline?.takeIf { it.isNotBlank() }?.let { strap ->
                                            Text(
                                                text = strap.uppercase(),
                                                style = MaterialTheme.typography.labelSmall.copy(
                                                    fontFamily = fonts.body,
                                                    letterSpacing = 1.4.sp
                                                ),
                                                color = glass.textTertiary
                                            )
                                        }
                                        Text(
                                            text = shelf.title,
                                            style = MaterialTheme.typography.titleLarge.copy(
                                                fontFamily = fonts.headline,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 25.sp
                                            ),
                                            color = glass.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    if (!shelf.browseId.isNullOrBlank()) {
                                        LiquidPillButton(
                                            text = "SEE ALL",
                                            trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                            onClick = { onExploreSection(shelf.browseId, shelf.browseParams) }
                                        )
                                    }
                                }
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    items(shelf.cards, key = { "h_${hIdx}_${it.id}" }) { card ->
                                        val cardTrack = card.toImportedTrackOrNull()
                                        BrowseSquareCard(
                                            card = card,
                                            onClick = { onOpenBrowseCard(card, shelf.tracks) },
                                            onLongClick = if (card.browseId.isNullOrBlank() && cardTrack != null) {
                                                { onTrackLongPress(cardTrack, shelf.tracks) }
                                            } else {
                                                null
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun YouTubeStationCard(
    station: YouTubePlaylistPreview,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val fallbackPainter = painterResource(id = R.drawable.img_cover_cyber_echo)
    GlassSurface(
        shape = RoundedCornerShape(22.dp),
        tintAlpha = 0.08f,
        borderHighlight = true,
        modifier = modifier
            .width(172.dp)
            .height(212.dp)
            .clip(RoundedCornerShape(22.dp))
            .clickable(onClick = onClick)
            .testTag("yt_station_${station.playlistId}")
    ) {
        Box(modifier = Modifier.fillMaxSize()) {
            val showArt = LocalSonoraArtistAlbumArtEnabled.current
            if (showArt && station.artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = station.artworkUrl,
                    contentDescription = station.title,
                    placeholder = fallbackPainter,
                    error = fallbackPainter,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            } else if (showArt) {
                Image(
                    painter = fallbackPainter,
                    contentDescription = station.title,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize()
                )
            }
            ArtworkReadabilityScrim(
                topAlpha = 0.14f,
                midAlpha = 0.58f,
                bottomAlpha = 0.94f
            )
            Surface(
                shape = CircleShape,
                color = SonoraTheme.glassColors.artworkBadgeBackdrop,
                border = BorderStroke(1.dp, SonoraTheme.glassColors.glassBorderSoft),
                modifier = Modifier
                    .align(Alignment.TopEnd)
                    .padding(12.dp)
                    .size(34.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.Rounded.FolderOpen,
                        contentDescription = "Open ${station.title}",
                        tint = Color.White,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Column(
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .padding(14.dp)
            ) {
                Text(
                    text = station.title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = Color.White,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = station.channelTitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = Color.White.copy(alpha = 0.72f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
