package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDropDown
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.YouTubeBrowseParser
import com.example.data.YtmBrowseCard
import com.example.data.YtmCardKind
import com.example.data.YtmCountryOption
import com.example.data.YtmDetailPage
import com.example.data.YtmExplorePage
import com.example.data.YtmShelf
import com.example.model.ImportedTrack
import com.example.player.PlaybackUiState
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ArtworkReadabilityScrim
import com.example.ui.components.DitheredPortraitBackdrop
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiquidPillButton
import com.example.ui.components.PixelMatrixLoader
import com.example.ui.components.RealGlassBackdropContainer
import com.example.ui.components.formatDuration
import com.example.ui.theme.LocalSonoraArtistAlbumArtEnabled
import com.example.ui.theme.LocalSonoraHapticsEnabled
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.SonoraViolet

@Composable
fun BrowseOverlayHost(
    explorePage: YtmExplorePage?,
    detailPage: YtmDetailPage?,
    isLoading: Boolean,
    playbackState: PlaybackUiState,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onSelectChartsCountry: (String) -> Unit,
    onOpenCard: (YtmBrowseCard, List<ImportedTrack>) -> Unit,
    onPlayTrack: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onTrackLongPress: (ImportedTrack, List<ImportedTrack>) -> Unit = { _, _ -> },
    onPlayRadio: (String, String) -> Unit,
    onAddToPlaylistClick: (ImportedTrack) -> Unit
) {
    BackHandler(enabled = explorePage != null || detailPage != null || isLoading) {
        onBack()
    }

    RealGlassBackdropContainer(
        primaryColor = SonoraCrimson,
        secondaryColor = SonoraViolet,
        includeEdgeFrost = false,
        modifier = Modifier.fillMaxSize()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
        when {
            detailPage != null -> DetailPageView(
                detail = detailPage,
                playbackState = playbackState,
                bottomContentPadding = bottomContentPadding,
                onBack = onBack,
                onOpenCard = onOpenCard,
                onPlayTrack = onPlayTrack,
                onTrackLongPress = onTrackLongPress,
                onPlayRadio = onPlayRadio,
                onAddToPlaylistClick = onAddToPlaylistClick
            )
            explorePage != null -> ExplorePageView(
                page = explorePage,
                playbackState = playbackState,
                bottomContentPadding = bottomContentPadding,
                onBack = onBack,
                onSelectChartsCountry = onSelectChartsCountry,
                onOpenCard = onOpenCard,
                onPlayTrack = onPlayTrack,
                onTrackLongPress = onTrackLongPress,
                onAddToPlaylistClick = onAddToPlaylistClick
            )
        }

        if (isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .background(Color(0x99000000)),
                contentAlignment = Alignment.Center
            ) {
                GlassSurface(
                    shape = RoundedCornerShape(22.dp),
                    tintAlpha = 0.22f,
                    borderHighlight = true
                ) {
                    Column(
                        modifier = Modifier.padding(horizontal = 28.dp, vertical = 22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        PixelMatrixLoader(dotSize = 7.dp, spacing = 4.dp, color = Color.White)
                        Text(
                            text = "LOADING CATALOGUE",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = SonoraTheme.fonts.body,
                                letterSpacing = 1.6.sp
                            ),
                            color = SonoraTheme.glassColors.textSecondary
                        )
                    }
                }
            }
        }
    }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ExplorePageView(
    page: YtmExplorePage,
    playbackState: PlaybackUiState,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onSelectChartsCountry: (String) -> Unit,
    onOpenCard: (YtmBrowseCard, List<ImportedTrack>) -> Unit,
    onPlayTrack: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onTrackLongPress: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onAddToPlaylistClick: (ImportedTrack) -> Unit
) {
    val glass = SonoraTheme.glassColors
    val fonts = SonoraTheme.fonts
    val isCharts = page.browseId == "FEmusic_charts"
    val isStationCollectionGrid = page.browseId.startsWith("SONORA_STATIONS_")
    val countryOptions = remember(page.countries) {
        page.countries.ifEmpty { YouTubeBrowseParser.DEFAULT_CHART_COUNTRIES }
    }
    var showCountrySheet by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("explore_browse_list"),
        contentPadding = PaddingValues(
            top = 0.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(20.dp)
    ) {
        item(key = "explore_header") {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(168.dp)
            ) {
                DitheredPortraitBackdrop(
                    artworkUrl = page.shelves.firstOrNull()?.cards?.firstOrNull()?.artworkUrl
                        ?: page.shelves.firstOrNull()?.tracks?.firstOrNull()?.artworkUrl,
                    height = 168.dp
                )
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 20.dp, vertical = 12.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        IconButton(
                            onClick = onBack,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .clip(CircleShape)
                                .background(glass.chipFill)
                                .testTag("explore_back_button")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                                contentDescription = "Back",
                                tint = glass.textPrimary
                            )
                        }
                        if (isCharts) {
                            val selectedCountryName = countryOptions.firstOrNull {
                                it.code.equals(page.selectedCountryCode, ignoreCase = true)
                            }?.name ?: page.selectedCountryCode
                            Surface(
                                shape = CircleShape,
                                color = glass.chipFill,
                                border = BorderStroke(1.dp, glass.glassBorderBright),
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { showCountrySheet = true }
                                    .testTag("charts_country_picker")
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Public,
                                        contentDescription = "Select country",
                                        tint = glass.textPrimary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = selectedCountryName.uppercase(),
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.body,
                                            letterSpacing = 1.0.sp
                                        ),
                                        color = glass.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Icon(
                                        imageVector = Icons.Rounded.ArrowDropDown,
                                        contentDescription = null,
                                        tint = glass.textSecondary,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                            }
                        }
                    }

                    Text(
                        text = page.title,
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = fonts.display,
                            fontWeight = fonts.heroDisplayFontWeight,
                            fontSize = fonts.heroDisplayFontSizeSp.sp,
                            lineHeight = (fonts.heroDisplayFontSizeSp + 4f).sp
                        ),
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        if (page.shelves.isEmpty()) {
            item {
                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Text(
                        text = "No items returned from YouTube Music for ${page.title}.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                        modifier = Modifier.padding(20.dp)
                    )
                }
            }
        }

        page.shelves.forEachIndexed { sIdx, shelf ->
            item(key = "shelf_header_$sIdx") {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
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
                            fontSize = 26.sp
                        ),
                        color = glass.textPrimary
                    )
                }
            }

            val moodCards = shelf.cards.filter { it.kind == YtmCardKind.MOOD_CATEGORY }
            val otherCards = shelf.cards.filterNot { it.kind == YtmCardKind.MOOD_CATEGORY }

            if (moodCards.isNotEmpty()) {
                val pairs = moodCards.chunked(2)
                items(pairs.size, key = { pIdx -> "mood_pair_${sIdx}_$pIdx" }) { pIdx ->
                    val pair = pairs[pIdx]
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        pair.forEach { mood ->
                            val stripeColor = mood.accentColorHex?.let { Color(it) } ?: SonoraCrimson
                            GlassSurface(
                                shape = RoundedCornerShape(14.dp),
                                tintAlpha = 0.12f,
                                borderHighlight = true,
                                modifier = Modifier
                                    .weight(1f)
                                    .height(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .clickable { onOpenCard(mood, shelf.tracks) }
                                    .testTag("mood_tile_${mood.title}")
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxSize(),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .width(5.dp)
                                            .height(64.dp)
                                            .background(stripeColor)
                                    )
                                    Text(
                                        text = mood.title.uppercase(),
                                        style = MaterialTheme.typography.labelMedium.copy(
                                            fontFamily = fonts.body,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 0.8.sp
                                        ),
                                        color = glass.textPrimary,
                                        maxLines = 2,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.padding(horizontal = 12.dp)
                                    )
                                }
                            }
                        }
                        if (pair.size == 1) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            if (otherCards.isNotEmpty()) {
                if (isStationCollectionGrid) {
                    val cardPairs = otherCards.chunked(2)
                    items(cardPairs.size, key = { pIdx -> "station_grid_${sIdx}_$pIdx" }) { pIdx ->
                        val pair = cardPairs[pIdx]
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            pair.forEach { card ->
                                BrowseSquareCard(
                                    card = card,
                                    onClick = { onOpenCard(card, shelf.tracks) },
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            if (pair.size == 1) {
                                Spacer(modifier = Modifier.weight(1f))
                            }
                        }
                    }
                } else {
                    item(key = "shelf_cards_$sIdx") {
                        LazyRow(
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            items(otherCards, key = { "${sIdx}_${it.id}" }) { card ->
                                val cardTrack = card.toImportedTrackOrNull()
                                BrowseSquareCard(
                                    card = card,
                                    onClick = { onOpenCard(card, shelf.tracks) },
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

            if (shelf.tracks.isNotEmpty()) {
                itemsIndexed(shelf.tracks, key = { tIdx, t -> "shelf_t_${sIdx}_${tIdx}_${t.trackId}" }) { tIdx, track ->
                    BrowseTrackRow(
                        index = if (isCharts) tIdx + 1 else null,
                        track = track,
                        isCurrent = playbackState.currentTrack?.trackId == track.trackId,
                        isPlaying = playbackState.isPlaying && playbackState.currentTrack?.trackId == track.trackId,
                        onPlay = { onPlayTrack(track, shelf.tracks) },
                        onLongClick = { onTrackLongPress(track, shelf.tracks) },
                        onAdd = { onAddToPlaylistClick(track) }
                    )
                }
            }
        }
    }

    if (showCountrySheet) {
        ModalBottomSheet(
            onDismissRequest = { showCountrySheet = false },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = glass.elevated,
            contentColor = glass.textPrimary
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 24.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Charts Country",
                    style = MaterialTheme.typography.headlineSmall.copy(
                        fontFamily = fonts.headline,
                        fontWeight = FontWeight.Bold
                    ),
                    color = glass.textPrimary
                )
                LazyColumn(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 420.dp)
                ) {
                    items(countryOptions, key = { it.code }) { option ->
                        val selected = option.code.equals(page.selectedCountryCode, ignoreCase = true)
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(12.dp))
                                .background(if (selected) SonoraCrimson.copy(alpha = 0.18f) else Color.Transparent)
                                .clickable {
                                    showCountrySheet = false
                                    onSelectChartsCountry(option.code)
                                }
                                .padding(horizontal = 14.dp, vertical = 12.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = option.name,
                                style = MaterialTheme.typography.titleSmall,
                                color = if (selected) SonoraCrimson else glass.textPrimary
                            )
                            Text(
                                text = option.code,
                                style = MaterialTheme.typography.labelSmall.copy(fontFamily = fonts.mono),
                                color = glass.textTertiary
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DetailPageView(
    detail: YtmDetailPage,
    playbackState: PlaybackUiState,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onOpenCard: (YtmBrowseCard, List<ImportedTrack>) -> Unit,
    onPlayTrack: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onTrackLongPress: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onPlayRadio: (String, String) -> Unit,
    onAddToPlaylistClick: (ImportedTrack) -> Unit
) {
    val glass = SonoraTheme.glassColors
    val fonts = SonoraTheme.fonts
    val isArtist = detail.kind == YtmCardKind.ARTIST
    val monoFilter = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }
    val allPlayableTracks = remember(detail) {
        (detail.tracks + detail.shelves.flatMap { it.tracks }).distinctBy { it.trackId }
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("detail_page_list"),
        contentPadding = PaddingValues(
            top = 0.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 28.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        item(key = "detail_hero") {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(248.dp)
                ) {
                    if (detail.artworkUrl.isNotBlank() && LocalSonoraArtistAlbumArtEnabled.current) {
                        AsyncImage(
                            model = detail.artworkUrl,
                            contentDescription = detail.title,
                            contentScale = ContentScale.Crop,
                            colorFilter = if (isArtist) monoFilter else null,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        DitheredPortraitBackdrop(height = 248.dp)
                    }
                    ArtworkReadabilityScrim(
                        topAlpha = 0.20f,
                        midAlpha = 0.45f,
                        bottomAlpha = 0.96f
                    )
                    IconButton(
                        onClick = onBack,
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(16.dp)
                            .minimumInteractiveComponentSize()
                            .clip(CircleShape)
                            .background(Color(0x99000000))
                            .testTag("detail_back_button")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                            contentDescription = "Back",
                            tint = Color.White
                        )
                    }
                    Column(
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = when (detail.kind) {
                                YtmCardKind.ARTIST -> "ARTIST"
                                YtmCardKind.ALBUM -> "ALBUM"
                                YtmCardKind.PLAYLIST -> "PLAYLIST"
                                else -> "YOUTUBE MUSIC"
                            },
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.body,
                                letterSpacing = 1.6.sp
                            ),
                            color = Color.White.copy(alpha = 0.72f)
                        )
                        Text(
                            text = detail.title,
                            style = MaterialTheme.typography.headlineLarge.copy(
                                fontFamily = fonts.headline,
                                fontWeight = FontWeight.Bold,
                                fontSize = 34.sp
                            ),
                            color = Color.White,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis
                        )
                        val metaLine = listOfNotNull(
                            detail.subtitle.takeIf { it.isNotBlank() },
                            detail.audienceOrStats?.takeIf { it.isNotBlank() }
                        ).joinToString("  •  ")
                        if (metaLine.isNotBlank()) {
                            Text(
                                text = metaLine,
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.78f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    if (allPlayableTracks.isNotEmpty()) {
                        LiquidPillButton(
                            text = "PLAY",
                            leadingIcon = Icons.Rounded.PlayArrow,
                            onClick = { onPlayTrack(allPlayableTracks.first(), allPlayableTracks) },
                            modifier = Modifier.testTag("detail_play_all_button")
                        )
                    }
                    if (!detail.radioPlaylistId.isNullOrBlank()) {
                        LiquidPillButton(
                            text = "RADIO",
                            leadingIcon = Icons.Rounded.Radio,
                            onClick = { onPlayRadio(detail.radioPlaylistId, detail.title) },
                            modifier = Modifier.testTag("detail_radio_button")
                        )
                    }
                }
            }
        }

        if (detail.tracks.isNotEmpty()) {
            itemsIndexed(detail.tracks, key = { idx, t -> "detail_t_${idx}_${t.trackId}" }) { idx, track ->
                BrowseTrackRow(
                    index = idx + 1,
                    track = track,
                    isCurrent = playbackState.currentTrack?.trackId == track.trackId,
                    isPlaying = playbackState.isPlaying && playbackState.currentTrack?.trackId == track.trackId,
                    onPlay = { onPlayTrack(track, detail.tracks) },
                    onLongClick = { onTrackLongPress(track, detail.tracks) },
                    onAdd = { onAddToPlaylistClick(track) }
                )
            }
        }

        detail.shelves.forEachIndexed { sIdx, shelf ->
            item(key = "detail_shelf_h_$sIdx") {
                Text(
                    text = shelf.title,
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = fonts.headline,
                        fontWeight = FontWeight.Bold,
                        fontSize = 24.sp
                    ),
                    color = glass.textPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
            if (shelf.cards.isNotEmpty()) {
                item(key = "detail_shelf_cards_$sIdx") {
                    LazyRow(
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(14.dp)
                    ) {
                        items(shelf.cards, key = { "${sIdx}_${it.id}" }) { card ->
                            val cardTrack = card.toImportedTrackOrNull()
                            BrowseSquareCard(
                                card = card,
                                onClick = { onOpenCard(card, shelf.tracks) },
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
            if (shelf.tracks.isNotEmpty()) {
                itemsIndexed(shelf.tracks, key = { idx, t -> "detail_st_${sIdx}_${idx}_${t.trackId}" }) { idx, track ->
                    BrowseTrackRow(
                        index = idx + 1,
                        track = track,
                        isCurrent = playbackState.currentTrack?.trackId == track.trackId,
                        isPlaying = playbackState.isPlaying && playbackState.currentTrack?.trackId == track.trackId,
                        onPlay = { onPlayTrack(track, shelf.tracks) },
                        onLongClick = { onTrackLongPress(track, shelf.tracks) },
                        onAdd = { onAddToPlaylistClick(track) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BrowseSquareCard(
    card: YtmBrowseCard,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val glass = SonoraTheme.glassColors
    val fonts = SonoraTheme.fonts
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalSonoraHapticsEnabled.current
    val fallbackPainter = painterResource(id = R.drawable.img_cover_midnight_bloom)
    val isArtist = card.kind == YtmCardKind.ARTIST
    val monoFilter = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }

    Column(
        modifier = modifier
            .width(148.dp)
            .clip(RoundedCornerShape(14.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick?.let { callback ->
                    {
                        if (hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        callback()
                    }
                }
            ),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Box(
            modifier = Modifier
                .size(148.dp)
                .clip(if (isArtist) CircleShape else RoundedCornerShape(14.dp))
                .background(glass.chipFill),
            contentAlignment = Alignment.Center
        ) {
            if (LocalSonoraArtistAlbumArtEnabled.current && card.artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = card.artworkUrl,
                    contentDescription = card.title,
                    placeholder = fallbackPainter,
                    error = fallbackPainter,
                    contentScale = ContentScale.Crop,
                    colorFilter = if (isArtist) monoFilter else null,
                    modifier = Modifier.fillMaxSize()
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.MusicNote,
                    contentDescription = card.title,
                    tint = glass.textSecondary
                )
            }
        }
        Column(modifier = Modifier.padding(horizontal = 2.dp)) {
            Text(
                text = card.title.uppercase(),
                style = MaterialTheme.typography.labelLarge.copy(
                    fontFamily = fonts.body,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 0.5.sp
                ),
                color = glass.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (card.subtitle.isNotBlank()) {
                Text(
                    text = card.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun BrowseTrackRow(
    index: Int?,
    track: ImportedTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onLongClick: () -> Unit,
    onAdd: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    val fonts = SonoraTheme.fonts
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalSonoraHapticsEnabled.current
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .combinedClickable(
                onClick = onPlay,
                onLongClick = {
                    if (hapticsEnabled) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                    onLongClick()
                }
            )
            .padding(horizontal = 20.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        Box(
            modifier = Modifier.width(34.dp),
            contentAlignment = Alignment.CenterStart
        ) {
            if (isCurrent) {
                AnimatedEqualizerBars(isPlaying = isPlaying, color = SonoraCrimson)
            } else if (index != null) {
                Text(
                    text = "%02d".format(index),
                    style = MaterialTheme.typography.labelMedium.copy(fontFamily = fonts.mono),
                    color = glass.textTertiary
                )
            } else {
                Icon(
                    imageVector = Icons.Rounded.PlayArrow,
                    contentDescription = "Play ${track.title}",
                    tint = glass.textSecondary,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = track.title.uppercase(),
                style = MaterialTheme.typography.titleSmall.copy(
                    fontFamily = fonts.body,
                    fontWeight = if (isCurrent) FontWeight.Bold else FontWeight.SemiBold,
                    letterSpacing = 0.4.sp
                ),
                color = if (isCurrent) SonoraCrimson else glass.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = buildString {
                    append(track.artist)
                    if (track.durationMs > 0L) {
                        append(" • ${formatDuration(track.durationMs)}")
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = glass.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        IconButton(
            onClick = onAdd,
            modifier = Modifier.minimumInteractiveComponentSize()
        ) {
            Icon(
                imageVector = Icons.Rounded.Add,
                contentDescription = "Add to playlist",
                tint = glass.textSecondary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}
