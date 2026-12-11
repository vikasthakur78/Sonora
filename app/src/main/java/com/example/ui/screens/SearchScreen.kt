package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.data.CoverArtworkCatalog
import com.example.data.YouTubeBrowseParser
import com.example.data.YtmBrowseCard
import com.example.data.YtmCardKind
import com.example.model.ImportedTrack
import com.example.model.SyncedPlaylist
import com.example.model.UiState
import com.example.model.YouTubePlaylistPreview
import com.example.player.PlaybackUiState
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ArtworkReadabilityScrim
import com.example.ui.components.DitheredPortraitBackdrop
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiquidHorizontalLensBox
import com.example.ui.components.LiquidPillButton
import com.example.ui.components.PagerIndicatorDots
import com.example.ui.components.PixelMatrixLoader
import com.example.ui.components.TopRightMenuButton
import com.example.ui.components.formatDuration
import com.example.ui.components.liquidHorizontalChipWarp
import com.example.ui.components.liquidPressScale
import com.example.ui.components.perspectiveCarouselItem
import com.example.ui.theme.LocalSonoraArtistAlbumArtEnabled
import com.example.ui.theme.LocalSonoraHapticsEnabled
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import com.example.viewmodel.YouTubeDiscoverFeed
import com.example.viewmodel.YouTubeSearchUiState

private val DISCOVER_FILTER_TABS = listOf("SONGS", "VIDEOS", "ALBUMS", "ARTISTS", "PLAYLISTS", "PODCASTS")

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun SearchScreen(
    query: String,
    youtubeSearchState: YouTubeSearchUiState,
    discoverFeedState: UiState<YouTubeDiscoverFeed> = UiState.Loading,
    recentSearches: List<String> = emptyList(),
    playlists: List<SyncedPlaylist>,
    likedTrackIds: Set<String>,
    playbackState: PlaybackUiState,
    bottomContentPadding: PaddingValues,
    onQueryChange: (String) -> Unit,
    onSubmitSearch: (String) -> Unit,
    onRemoveRecentSearch: (String) -> Unit = {},
    onPlayTrack: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onOpenYouTubePlaylistFolder: (YouTubePlaylistPreview) -> Unit,
    onTrackLongPress: (ImportedTrack, List<ImportedTrack>) -> Unit = { _, _ -> },
    onToggleLike: (ImportedTrack) -> Unit,
    onAddToPlaylistClick: (ImportedTrack) -> Unit,
    onOpenPlaylist: (SyncedPlaylist) -> Unit,
    onOpenMenu: () -> Unit,
    searchSuggestions: YouTubeBrowseParser.SearchSuggestionsResult = YouTubeBrowseParser.SearchSuggestionsResult(),
    showSuggestions: Boolean = false,
    onOpenExploreSection: (String, String?) -> Unit = { _, _ -> },
    onOpenBrowseCard: (YtmBrowseCard, List<ImportedTrack>) -> Unit = { _, _ -> }
) {
    val glass = SonoraTheme.glassColors
    val fonts = SonoraTheme.fonts
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalSonoraHapticsEnabled.current
    val focusManager = LocalFocusManager.current
    val keyboardController = LocalSoftwareKeyboardController.current
    val trimmed = query.trim()
    var activeFilterTab by remember { mutableStateOf("SONGS") }
    var showAllSearchSongs by remember { mutableStateOf(false) }

    val matchingPlaylists = remember(trimmed, playlists) {
        if (trimmed.isEmpty()) {
            emptyList()
        } else {
            playlists.filter { it.title.contains(trimmed, ignoreCase = true) }.distinctBy { it.id }
        }
    }
    val discoverFeedTracks = (discoverFeedState as? UiState.Success)?.data?.tracks
    val discoverTracks = remember(discoverFeedTracks) {
        discoverFeedTracks.orEmpty().distinctBy { it.trackId }
    }
    val uniqueRecentSearches = remember(recentSearches) { recentSearches.distinct() }
    val fallbackPainter = painterResource(id = R.drawable.img_hero_spatial_sound)
    val mainListState = rememberLazyListState()
    val exploreCategories = remember {
        listOf(
            Triple("NEW RELEASES", "FEmusic_new_releases", R.drawable.img_cover_midnight_bloom),
            Triple("CHARTS", "FEmusic_charts", R.drawable.img_cover_cyber_echo),
            Triple("MOODS & GENRES", "FEmusic_moods_and_genres", R.drawable.img_cover_velvet_horizon),
            Triple("PODCASTS", "FEmusic_podcasts", R.drawable.img_hero_spatial_sound)
        ).chunked(2)
    }
    val exploreSubtitles = remember {
        mapOf(
            "NEW RELEASES" to "Fresh albums & singles",
            "CHARTS" to "Top music worldwide",
            "MOODS & GENRES" to "Focus, Chill & Club",
            "PODCASTS" to "Talks & Long-form"
        )
    }
    val monoFilter = remember { ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) }) }

    val submitCurrentSearch: (String) -> Unit = { term ->
        showAllSearchSongs = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onSubmitSearch(term)
    }

    val playSelectedTrack: (ImportedTrack, List<ImportedTrack>) -> Unit = { track, queue ->
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onPlayTrack(track, queue)
    }

    val clearSearchToDiscover: () -> Unit = {
        showAllSearchSongs = false
        focusManager.clearFocus(force = true)
        keyboardController?.hide()
        onQueryChange("")
    }

    BackHandler(enabled = trimmed.isNotEmpty()) {
        clearSearchToDiscover()
    }

    LaunchedEffect(trimmed.isEmpty(), youtubeSearchState is YouTubeSearchUiState.Loading) {
        mainListState.scrollToItem(0)
    }

    LaunchedEffect(trimmed) {
        showAllSearchSongs = false
    }

    Column(modifier = Modifier.fillMaxSize()) {
        // Pinned Dithered Backdrop + Calligraphy "Discover" Title + Frosted Search Bar
        Box(modifier = Modifier.fillMaxWidth()) {
            DitheredPortraitBackdrop(
                artworkUrl = discoverTracks.firstOrNull()?.artworkUrl,
                height = 132.dp,
                scrollParallaxProvider = {
                    if (mainListState.firstVisibleItemIndex == 0) {
                        mainListState.firstVisibleItemScrollOffset.toFloat()
                    } else {
                        500f
                    }
                }
            )
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Discover",
                        style = MaterialTheme.typography.displaySmall.copy(
                            fontFamily = fonts.display,
                            fontWeight = fonts.heroDisplayFontWeight,
                            fontSize = fonts.heroDisplayFontSizeSp.sp,
                            lineHeight = (fonts.heroDisplayFontSizeSp + 4f).sp
                        ),
                        color = glass.textPrimary
                    )
                    TopRightMenuButton(onClick = onOpenMenu)
                }

                GlassSurface(
                    shape = CircleShape,
                    tintAlpha = 0.14f,
                    borderHighlight = true
                ) {
                    OutlinedTextField(
                        value = query,
                        onValueChange = onQueryChange,
                        placeholder = {
                            Text(
                                text = "SONGS, ARTISTS, ALBUMS",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = fonts.mono,
                                    letterSpacing = 1.2.sp
                                ),
                                color = glass.textTertiary
                            )
                        },
                        leadingIcon = {
                            IconButton(
                                onClick = {
                                    if (trimmed.isNotEmpty()) {
                                        submitCurrentSearch(trimmed)
                                    }
                                },
                                modifier = Modifier.testTag("search_submit_icon_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Search,
                                    contentDescription = "Search",
                                    tint = if (trimmed.isNotEmpty()) SonoraCrimson else glass.textSecondary
                                )
                            }
                        },
                        trailingIcon = {
                            if (query.isNotEmpty()) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    IconButton(
                                        onClick = clearSearchToDiscover,
                                        modifier = Modifier.testTag("search_clear_button")
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Close,
                                            contentDescription = "Clear search",
                                            tint = glass.textSecondary
                                        )
                                    }
                                }
                            }
                        },
                        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                        keyboardActions = KeyboardActions(onSearch = {
                            if (trimmed.isNotEmpty()) {
                                submitCurrentSearch(trimmed)
                            } else {
                                focusManager.clearFocus()
                                keyboardController?.hide()
                            }
                        }),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .onPreviewKeyEvent { event ->
                                if (event.type == KeyEventType.KeyUp &&
                                    (event.key == Key.Enter || event.key == Key.NumPadEnter)
                                ) {
                                    if (trimmed.isNotEmpty()) {
                                        submitCurrentSearch(trimmed)
                                    }
                                    true
                                } else {
                                    false
                                }
                            }
                            .testTag("search_input"),
                        colors = OutlinedTextFieldDefaults.colors(
                            focusedBorderColor = Color.Transparent,
                            unfocusedBorderColor = Color.Transparent,
                            focusedTextColor = glass.textPrimary,
                            unfocusedTextColor = glass.textPrimary,
                            cursorColor = SonoraCrimson
                        )
                    )
                }
            }
        }

        LazyColumn(
            state = mainListState,
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f),
            contentPadding = PaddingValues(
                top = 8.dp,
                bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
            ),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {

        if (trimmed.isEmpty()) {
            // Persistent RECENT searches row with dismissible '×' buttons
            if (uniqueRecentSearches.isNotEmpty()) {
                item {
                    val recentRowState = rememberLazyListState()
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = "RECENT",
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = fonts.mono,
                                letterSpacing = 1.6.sp
                            ),
                            color = glass.textTertiary,
                            modifier = Modifier.padding(horizontal = 20.dp)
                        )
                        LiquidHorizontalLensBox(edgeWidth = 18.dp) {
                            LazyRow(
                                state = recentRowState,
                                contentPadding = PaddingValues(horizontal = 20.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                itemsIndexed(uniqueRecentSearches, key = { _, term -> "recent_q_$term" }) { idx, term ->
                                    val interactionSource = remember { MutableInteractionSource() }
                                    val pressed by interactionSource.collectIsPressedAsState()
                                    Surface(
                                        shape = CircleShape,
                                        color = glass.chipFill,
                                        border = BorderStroke(1.dp, glass.glassBorderSoft),
                                        modifier = Modifier
                                            .liquidHorizontalChipWarp(recentRowState, idx)
                                            .liquidPressScale(pressed)
                                            .clip(CircleShape)
                                            .clickable(
                                                interactionSource = interactionSource,
                                                indication = LocalIndication.current
                                            ) { submitCurrentSearch(term) }
                                    ) {
                                        Row(
                                            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 7.dp, bottom = 7.dp),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            Text(
                                                text = term,
                                                style = MaterialTheme.typography.labelMedium,
                                                color = glass.textPrimary
                                            )
                                            Icon(
                                                imageVector = Icons.Rounded.Close,
                                                contentDescription = "Remove $term",
                                                tint = glass.textTertiary,
                                                modifier = Modifier
                                                    .size(16.dp)
                                                    .clip(CircleShape)
                                                    .clickable { onRemoveRecentSearch(term) }
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // EXPLORE • Ways in 2x2 editorial monochrome grid
            item {
                Column(
                    modifier = Modifier.padding(horizontal = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Text(
                        text = "EXPLORE",
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = fonts.body,
                            letterSpacing = 1.6.sp
                        ),
                        color = glass.textTertiary
                    )
                    Text(
                        text = "Ways in",
                        style = MaterialTheme.typography.titleLarge.copy(
                            fontFamily = fonts.headline,
                            fontWeight = FontWeight.Bold,
                            fontSize = 26.sp
                        ),
                        color = glass.textPrimary
                    )
                }
            }

            items(exploreCategories) { pair ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    pair.forEach { (title, browseId, artRes) ->
                        val subtitle = exploreSubtitles[title].orEmpty()
                        val interactionSource = remember { MutableInteractionSource() }
                        val pressed by interactionSource.collectIsPressedAsState()
                        GlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            tintAlpha = 0.08f,
                            borderHighlight = true,
                            modifier = Modifier
                                .weight(1f)
                                .height(106.dp)
                                .liquidPressScale(pressed)
                                .clip(RoundedCornerShape(18.dp))
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = LocalIndication.current
                                ) {
                                    focusManager.clearFocus(force = true)
                                    keyboardController?.hide()
                                    onOpenExploreSection(browseId, null)
                                }
                                .testTag("search_genre_$title")
                        ) {
                            Box(modifier = Modifier.fillMaxSize()) {
                                Image(
                                    painter = painterResource(id = artRes),
                                    contentDescription = title,
                                    contentScale = ContentScale.Crop,
                                    colorFilter = monoFilter,
                                    modifier = Modifier.fillMaxSize()
                                )
                                ArtworkReadabilityScrim(
                                    topAlpha = 0.25f,
                                    midAlpha = 0.62f,
                                    bottomAlpha = 0.90f
                                )
                                Column(
                                    modifier = Modifier
                                        .align(Alignment.BottomStart)
                                        .padding(12.dp)
                                ) {
                                    Text(
                                        text = title,
                                        style = MaterialTheme.typography.labelLarge.copy(
                                            fontFamily = fonts.body,
                                            fontWeight = FontWeight.Bold,
                                            letterSpacing = 1.0.sp
                                        ),
                                        color = Color.White
                                    )
                                    Text(
                                        text = subtitle,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = Color.White.copy(alpha = 0.72f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // New albums & singles 3D Perspective Carousel
            if (discoverTracks.isNotEmpty()) {
                item {
                    val shelfState = rememberLazyListState()
                    val currentIdx by remember {
                        derivedStateOf { shelfState.firstVisibleItemIndex }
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
                                text = "New albums & singles",
                                style = MaterialTheme.typography.titleLarge.copy(
                                    fontFamily = fonts.headline,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 25.sp
                                ),
                                color = glass.textPrimary
                            )
                            LiquidPillButton(
                                text = "SEE ALL",
                                trailingIcon = Icons.AutoMirrored.Rounded.KeyboardArrowRight,
                                onClick = { onOpenExploreSection("FEmusic_new_releases", null) }
                            )
                        }
                        LiquidHorizontalLensBox(edgeWidth = 22.dp) {
                            LazyRow(
                                state = shelfState,
                                contentPadding = PaddingValues(horizontal = 30.dp),
                                horizontalArrangement = Arrangement.spacedBy(14.dp)
                            ) {
                            itemsIndexed(discoverTracks.take(10), key = { idx, t -> "new_rel_${idx}_${t.trackId}" }) { idx, track ->
                                GlassSurface(
                                    shape = RoundedCornerShape(20.dp),
                                    tintAlpha = 0.08f,
                                    borderHighlight = true,
                                    modifier = Modifier
                                        .width(178.dp)
                                        .height(178.dp)
                                        .perspectiveCarouselItem(shelfState, idx)
                                        .clip(RoundedCornerShape(20.dp))
                                        .combinedClickable(
                                            onClick = { playSelectedTrack(track, discoverTracks) },
                                            onLongClick = {
                                                if (hapticsEnabled) {
                                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                                }
                                                onTrackLongPress(track, discoverTracks)
                                            }
                                        )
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
                                        }
                                        ArtworkReadabilityScrim(
                                            topAlpha = 0.12f,
                                            midAlpha = 0.45f,
                                            bottomAlpha = 0.92f
                                        )
                                        Column(
                                            modifier = Modifier
                                                .align(Alignment.BottomStart)
                                                .padding(12.dp)
                                        ) {
                                            Text(
                                                text = track.title,
                                                style = MaterialTheme.typography.titleSmall,
                                                color = Color.White,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                            Text(
                                                text = track.artist,
                                                style = MaterialTheme.typography.labelSmall,
                                                color = Color.White.copy(alpha = 0.72f),
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis
                                            )
                                        }
                                    }
                                }
                            }
                        }
                        }
                        val shelfTracks = remember(discoverTracks) { discoverTracks.take(10) }
                        PagerIndicatorDots(
                            count = shelfTracks.size,
                            currentIndex = currentIdx,
                            listState = shelfState
                        )
                    }
                }
            }
        } else {
            // Live Autocomplete Suggestions from YouTube Music
            if (showSuggestions && (searchSuggestions.queries.isNotEmpty() || searchSuggestions.tracks.isNotEmpty())) {
                item(key = "search_suggestions_block") {
                    GlassSurface(
                        shape = RoundedCornerShape(18.dp),
                        tintAlpha = 0.12f,
                        borderHighlight = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            searchSuggestions.queries.take(5).forEach { suggestion ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .clickable { submitCurrentSearch(suggestion) }
                                        .padding(horizontal = 10.dp, vertical = 9.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Search,
                                        contentDescription = null,
                                        tint = glass.textTertiary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                    Text(
                                        text = suggestion,
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = glass.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            if (searchSuggestions.tracks.isNotEmpty()) {
                                LazyRow(
                                    contentPadding = PaddingValues(top = 6.dp),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    items(searchSuggestions.tracks.take(4), key = { "sug_t_${it.trackId}" }) { track ->
                                        val vid = track.trackId.removePrefix("yt_").takeIf { it.length == 11 }
                                        val card = YtmBrowseCard(
                                            id = track.trackId,
                                            title = track.title,
                                            subtitle = track.artist,
                                            artworkUrl = track.artworkUrl,
                                            videoId = vid,
                                            kind = YtmCardKind.TRACK
                                        )
                                        BrowseSquareCard(
                                            card = card,
                                            onClick = {
                                                focusManager.clearFocus(force = true)
                                                keyboardController?.hide()
                                                onPlayTrack(track, searchSuggestions.tracks)
                                            },
                                            onLongClick = {
                                                focusManager.clearFocus(force = true)
                                                keyboardController?.hide()
                                                onTrackLongPress(track, searchSuggestions.tracks)
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Active Search View (Category filter bar + Tabular LENGTH / TRACKLIST)
            item(key = "discover_filter_tabs", contentType = "tabs") {
                val filterTabState = rememberLazyListState()
                val unselectedBorder = glass.glassBorderBright.copy(alpha = if (glass.isDark) 0.45f else 0.35f)
                val unselectedText = glass.textPrimary.copy(alpha = 0.90f)
                LiquidHorizontalLensBox(edgeWidth = 18.dp) {
                    LazyRow(
                        state = filterTabState,
                        contentPadding = PaddingValues(horizontal = 20.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        itemsIndexed(DISCOVER_FILTER_TABS, key = { _, t -> t }) { idx, tab ->
                            val selected = activeFilterTab == tab
                            val interactionSource = remember { MutableInteractionSource() }
                            val pressed by interactionSource.collectIsPressedAsState()
                            Surface(
                                shape = CircleShape,
                                color = if (selected) glass.textPrimary else glass.chipFill,
                                border = BorderStroke(1.dp, if (selected) glass.glassBorderBright else unselectedBorder),
                                modifier = Modifier
                                    .height(34.dp)
                                    .liquidHorizontalChipWarp(filterTabState, idx)
                                    .liquidPressScale(pressed)
                                    .clip(CircleShape)
                                    .clickable(
                                        interactionSource = interactionSource,
                                        indication = LocalIndication.current
                                    ) { activeFilterTab = tab }
                            ) {
                                Box(
                                    contentAlignment = Alignment.Center,
                                    modifier = Modifier.padding(horizontal = 14.dp)
                                ) {
                                    Text(
                                        text = tab,
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.body,
                                            letterSpacing = 1.0.sp,
                                            fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                        ),
                                        color = if (selected) glass.canvas else unselectedText
                                    )
                                }
                            }
                        }
                    }
                }
            }

            if (matchingPlaylists.isNotEmpty()) {
                item {
                    Text(
                        text = "Your Playlists",
                        style = MaterialTheme.typography.titleMedium,
                        color = glass.textPrimary,
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
                items(matchingPlaylists, key = { "sp_${it.id}" }) { playlist ->
                    GlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable { onOpenPlaylist(playlist) }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            val plFallback = painterResource(
                                id = CoverArtworkCatalog.artworkForKey(playlist.coverKey)
                            )
                            val showArt = LocalSonoraArtistAlbumArtEnabled.current
                            if (showArt && !playlist.artworkUrl.isNullOrBlank()) {
                                AsyncImage(
                                    model = playlist.artworkUrl,
                                    contentDescription = playlist.title,
                                    placeholder = plFallback,
                                    error = plFallback,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            } else {
                                Image(
                                    painter = plFallback,
                                    contentDescription = playlist.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier
                                        .size(48.dp)
                                        .clip(RoundedCornerShape(10.dp))
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(playlist.title, style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                                Text("${playlist.trackCount} tracks • Saved Playlist", style = MaterialTheme.typography.bodyMedium, color = glass.textSecondary)
                            }
                        }
                    }
                }
            }

            when (youtubeSearchState) {
                is YouTubeSearchUiState.Idle -> {
                    item {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 24.dp, vertical = 20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            LiquidPillButton(
                                text = "SEARCH \"$trimmed\"",
                                leadingIcon = Icons.Rounded.Search,
                                onClick = { submitCurrentSearch(trimmed) }
                            )
                        }
                    }
                }

                is YouTubeSearchUiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 32.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PixelMatrixLoader(dotSize = 8.dp, spacing = 5.dp, color = SonoraCrimson)
                        }
                    }
                }

                is YouTubeSearchUiState.Error -> {
                    item {
                        GlassSurface(
                            shape = RoundedCornerShape(18.dp),
                            tintAlpha = 0.12f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp)
                        ) {
                            Column(
                                modifier = Modifier.padding(18.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Text(
                                    text = "Search Error",
                                    style = MaterialTheme.typography.titleSmall,
                                    color = SonoraCrimson
                                )
                                Text(
                                    text = youtubeSearchState.message,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary
                                )
                                LiquidPillButton(
                                    text = "TRY AGAIN",
                                    onClick = { submitCurrentSearch(trimmed) }
                                )
                            }
                        }
                    }
                }

                is YouTubeSearchUiState.Success -> {
                    val showBrowseCards = when (activeFilterTab) {
                        "ALBUMS" -> youtubeSearchState.albums
                        "ARTISTS" -> youtubeSearchState.artists
                        "SONGS" -> (youtubeSearchState.artists.take(2) + youtubeSearchState.albums.take(4))
                        else -> emptyList()
                    }
                    if (showBrowseCards.isNotEmpty()) {
                        item(key = "search_browse_cards") {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = when (activeFilterTab) {
                                        "ALBUMS" -> "Albums"
                                        "ARTISTS" -> "Artists"
                                        else -> "Artists & Albums"
                                    },
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = fonts.headline,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 24.sp
                                    ),
                                    color = glass.textPrimary,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                                LazyRow(
                                    contentPadding = PaddingValues(horizontal = 20.dp),
                                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                                ) {
                                    items(showBrowseCards, key = { "sr_${it.id}" }) { card ->
                                        val cardTrack = card.toImportedTrackOrNull()
                                        BrowseSquareCard(
                                            card = card,
                                            onClick = {
                                                focusManager.clearFocus(force = true)
                                                keyboardController?.hide()
                                                onOpenBrowseCard(card, youtubeSearchState.tracks)
                                            },
                                            onLongClick = if (card.browseId.isNullOrBlank() && cardTrack != null) {
                                                { onTrackLongPress(cardTrack, youtubeSearchState.tracks) }
                                            } else {
                                                null
                                            }
                                        )
                                    }
                                }
                            }
                        }
                    }

                    if (youtubeSearchState.playlists.isNotEmpty() && (activeFilterTab == "PLAYLISTS" || activeFilterTab == "VIDEOS")) {
                        item {
                            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    text = "Collections & Playlists",
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = fonts.headline,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 24.sp
                                    ),
                                    color = glass.textPrimary,
                                    modifier = Modifier.padding(horizontal = 20.dp)
                                )
                                LiquidHorizontalLensBox(edgeWidth = 20.dp) {
                                    LazyRow(
                                        contentPadding = PaddingValues(horizontal = 20.dp),
                                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                                    ) {
                                        items(youtubeSearchState.playlists.distinctBy { it.playlistId }, key = { it.playlistId }) { ytPl ->
                                            val interactionSource = remember { MutableInteractionSource() }
                                            val pressed by interactionSource.collectIsPressedAsState()
                                            GlassSurface(
                                                shape = RoundedCornerShape(18.dp),
                                                tintAlpha = 0.08f,
                                                borderHighlight = true,
                                                modifier = Modifier
                                                    .width(210.dp)
                                                    .liquidPressScale(pressed)
                                                    .clip(RoundedCornerShape(18.dp))
                                                    .clickable(
                                                        interactionSource = interactionSource,
                                                        indication = LocalIndication.current
                                                    ) {
                                                        focusManager.clearFocus(force = true)
                                                        keyboardController?.hide()
                                                        onOpenYouTubePlaylistFolder(ytPl)
                                                    }
                                            ) {
                                            Column {
                                                Box(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .height(112.dp)
                                                        .background(glass.chipFill)
                                                ) {
                                                    if (LocalSonoraArtistAlbumArtEnabled.current && ytPl.artworkUrl.isNotBlank()) {
                                                        AsyncImage(
                                                            model = ytPl.artworkUrl,
                                                            contentDescription = ytPl.title,
                                                            contentScale = ContentScale.Crop,
                                                            modifier = Modifier.fillMaxSize()
                                                        )
                                                    }
                                                    ArtworkReadabilityScrim(
                                                        topAlpha = 0.08f,
                                                        midAlpha = 0.28f,
                                                        bottomAlpha = 0.72f
                                                    )
                                                    Box(
                                                        modifier = Modifier
                                                            .align(Alignment.BottomEnd)
                                                            .padding(8.dp)
                                                            .size(32.dp)
                                                            .clip(CircleShape)
                                                            .background(SonoraCrimson),
                                                        contentAlignment = Alignment.Center
                                                    ) {
                                                        Icon(
                                                            imageVector = Icons.Rounded.FolderOpen,
                                                            contentDescription = "Open playlist folder",
                                                            tint = Color.White,
                                                            modifier = Modifier.size(16.dp)
                                                        )
                                                    }
                                                }
                                                Column(
                                                    modifier = Modifier
                                                        .fillMaxWidth()
                                                        .padding(horizontal = 10.dp, vertical = 8.dp)
                                                ) {
                                                    Text(
                                                        text = ytPl.title,
                                                        style = MaterialTheme.typography.titleSmall,
                                                        color = glass.textPrimary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
                                                    )
                                                    Text(
                                                        text = ytPl.channelTitle,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = glass.textSecondary,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis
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

                    val displayedTracks = when (activeFilterTab) {
                        "VIDEOS" -> youtubeSearchState.videos.ifEmpty { youtubeSearchState.tracks }
                        "ARTISTS" -> youtubeSearchState.tracks.distinctBy { it.artist.lowercase() }
                        "PODCASTS" -> youtubeSearchState.tracks.filter { it.durationMs > 360_000L }
                            .ifEmpty { youtubeSearchState.tracks }
                        else -> youtubeSearchState.tracks
                    }.distinctBy { it.trackId }

                    if (displayedTracks.isNotEmpty() && activeFilterTab != "ALBUMS") {
                        item {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp),
                                verticalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Text(
                                    text = when (activeFilterTab) {
                                        "VIDEOS" -> "Videos"
                                        "ARTISTS" -> "Artist Tracks"
                                        "PODCASTS" -> "Podcasts & Long Tracks"
                                        else -> "Songs"
                                    },
                                    style = MaterialTheme.typography.titleLarge.copy(
                                        fontFamily = fonts.headline,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 25.sp
                                    ),
                                    color = glass.textPrimary
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                                ) {
                                    Text(
                                        text = "LENGTH",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.mono,
                                            letterSpacing = 1.2.sp
                                        ),
                                        color = glass.textTertiary,
                                        modifier = Modifier.width(48.dp)
                                    )
                                    Text(
                                        text = "TRACKLIST",
                                        style = MaterialTheme.typography.labelSmall.copy(
                                            fontFamily = fonts.mono,
                                            letterSpacing = 1.2.sp
                                        ),
                                        color = glass.textTertiary
                                    )
                                }
                            }
                        }
                        val visibleTracks = if (showAllSearchSongs) displayedTracks else displayedTracks.take(6)
                        items(visibleTracks, key = { "yt_${it.trackId}" }) { track ->
                            val isCurr = playbackState.currentTrack?.trackId == track.trackId
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .combinedClickable(
                                        onClick = { playSelectedTrack(track, displayedTracks) },
                                        onLongClick = {
                                            if (hapticsEnabled) {
                                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                            }
                                            onTrackLongPress(track, displayedTracks)
                                        }
                                    )
                                    .padding(horizontal = 20.dp, vertical = 9.dp)
                                    .testTag("track_item_${track.trackId}"),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(12.dp)
                            ) {
                                Text(
                                    text = if (track.durationMs > 0L) formatDuration(track.durationMs) else "—",
                                    style = MaterialTheme.typography.labelMedium.copy(
                                        fontFamily = fonts.mono
                                    ),
                                    color = if (isCurr) SonoraCrimson else glass.textTertiary,
                                    modifier = Modifier.width(48.dp)
                                )
                                if (isCurr) {
                                    AnimatedEqualizerBars(
                                        isPlaying = playbackState.isPlaying,
                                        color = glass.textPrimary
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.PlayArrow,
                                        contentDescription = "Play ${track.title}",
                                        tint = glass.textSecondary,
                                        modifier = Modifier.size(16.dp)
                                    )
                                }
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = track.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = if (isCurr) FontWeight.Bold else FontWeight.SemiBold,
                                        color = if (isCurr) glass.textPrimary else glass.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = track.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                IconButton(
                                    onClick = { onAddToPlaylistClick(track) },
                                    modifier = Modifier
                                        .size(36.dp)
                                        .testTag("add_playlist_button_${track.trackId}")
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

                        if (!showAllSearchSongs && displayedTracks.size > 6) {
                            item {
                                Box(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(top = 4.dp),
                                    contentAlignment = Alignment.Center
                                ) {
                                    LiquidPillButton(
                                        text = "MORE SONGS",
                                        onClick = { showAllSearchSongs = true }
                                    )
                                }
                            }
                        }
                    } else if (matchingPlaylists.isEmpty() && youtubeSearchState.playlists.isEmpty()) {
                        item {
                            GlassSurface(
                                shape = RoundedCornerShape(16.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 20.dp)
                            ) {
                                Text(
                                    text = "No results matched \"$trimmed\".",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = glass.textSecondary,
                                    modifier = Modifier.padding(18.dp)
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
