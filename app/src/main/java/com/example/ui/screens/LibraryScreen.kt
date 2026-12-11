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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.DeleteOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.RemoveCircleOutline
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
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
import com.example.data.CoverArtworkCatalog
import com.example.model.ImportedTrack
import com.example.model.LikedTrack
import com.example.model.SyncedPlaylist
import com.example.model.UiState
import com.example.model.YouTubePlaylistPreview
import com.example.player.PlaybackUiState
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.ArtworkReadabilityScrim
import com.example.ui.components.CreateOrEditPlaylistDialog
import com.example.ui.components.FolderTabGlassCard
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiquidHorizontalLensBox
import com.example.ui.components.LiquidPillButton
import com.example.ui.components.PixelMatrixLoader
import com.example.ui.components.TopRightMenuButton
import com.example.ui.components.TrackRowItem
import com.example.ui.components.formatDuration
import com.example.ui.components.liquidHorizontalChipWarp
import com.example.ui.components.liquidPressScale
import com.example.ui.theme.LocalSonoraArtistAlbumArtEnabled
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import com.example.viewmodel.PlaylistsSnapshotState

private val SpotifyGreen = Color(0xFF1DB954)
private val YouTubeRed = Color(0xFFFF2442)

private val LIBRARY_TABS = listOf("PLAYLISTS", "KEPT", "ON THIS PHONE", "SONGS", "ALBUMS")

private sealed interface LibraryGridSlot {
    data object LikedSongsSlot : LibraryGridSlot
    data class PlaylistSlot(val playlist: SyncedPlaylist) : LibraryGridSlot
    data class YtmPlaylistSlot(val preview: YouTubePlaylistPreview) : LibraryGridSlot
    data object YtmLikedMusicSlot : LibraryGridSlot
    data object CreateSlot : LibraryGridSlot
}

@Composable
fun LibraryScreen(
    playlistsState: UiState<PlaylistsSnapshotState>,
    likedTracksState: UiState<List<LikedTrack>>,
    importedTracksMap: Map<String, ImportedTrack>,
    localTracks: List<ImportedTrack> = emptyList(),
    ytmSyncedPlaylists: List<YouTubePlaylistPreview> = emptyList(),
    ytmSyncedLikedTracks: List<ImportedTrack> = emptyList(),
    isYtmSynced: Boolean = false,
    isSyncingYtmAccount: Boolean = false,
    playbackState: PlaybackUiState,
    bottomContentPadding: PaddingValues,
    onCreatePlaylist: () -> Unit,
    onOpenPlaylist: (SyncedPlaylist) -> Unit,
    onOpenLikedSongsFolder: () -> Unit = {},
    onOpenYtmLikedMusicFolder: () -> Unit = {},
    onOpenYtmPlaylistFolder: (YouTubePlaylistPreview) -> Unit = {},
    onPlayTrack: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onTrackLongPress: (ImportedTrack, List<ImportedTrack>) -> Unit = { _, _ -> },
    onToggleLike: (ImportedTrack) -> Unit,
    onAddToPlaylistClick: (ImportedTrack) -> Unit,
    onChooseLocalFolders: () -> Unit = {},
    onOpenMenu: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    var selectedTab by remember { mutableStateOf("PLAYLISTS") }
    val likedTracks = (likedTracksState as? UiState.Success)?.data ?: emptyList()
    val resolvedLikedTracks = remember(likedTracks, importedTracksMap) {
        likedTracks.map { liked -> importedTracksMap[liked.trackId] ?: liked.toImportedTrack() }
    }
    val likedTrackIds = remember(likedTracks) { likedTracks.map { it.trackId }.toSet() }
    val slotPairs = remember(playlistsState, ytmSyncedPlaylists, ytmSyncedLikedTracks, isYtmSynced, selectedTab) {
        val playlists = (playlistsState as? UiState.Success)?.data?.playlists.orEmpty()
        val existingSourceUrls = playlists.mapNotNull { it.sourceUrl }.toSet()
        val filteredYtmPlaylists = ytmSyncedPlaylists.filterNot { preview ->
            existingSourceUrls.any { url -> url.contains(preview.playlistId, ignoreCase = false) }
        }
        buildList {
            if (selectedTab == "PLAYLISTS" || selectedTab == "KEPT") {
                add(LibraryGridSlot.LikedSongsSlot)
            }
            playlists.forEach { add(LibraryGridSlot.PlaylistSlot(it)) }
            if (selectedTab == "PLAYLISTS" || selectedTab == "KEPT" || selectedTab == "ALBUMS") {
                filteredYtmPlaylists.forEach { add(LibraryGridSlot.YtmPlaylistSlot(it)) }
            }
            if ((selectedTab == "PLAYLISTS" || selectedTab == "KEPT") &&
                (isYtmSynced || ytmSyncedLikedTracks.isNotEmpty())
            ) {
                add(LibraryGridSlot.YtmLikedMusicSlot)
            }
            add(LibraryGridSlot.CreateSlot)
        }.chunked(2)
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(18.dp)
    ) {
        // Calligraphy Library Header + Top Right Menu
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Library",
                    style = MaterialTheme.typography.displaySmall.copy(
                        fontFamily = SonoraTheme.fonts.display,
                        fontWeight = FontWeight.Bold,
                        fontSize = 46.sp,
                        lineHeight = 50.sp
                    ),
                    color = glass.textPrimary
                )
                TopRightMenuButton(onClick = onOpenMenu)
            }
        }

        // Category Filter Pills with Liquid Edge Lens warp
        item {
            val libraryTabsState = rememberLazyListState()
            LiquidHorizontalLensBox(edgeWidth = 18.dp) {
                LazyRow(
                    state = libraryTabsState,
                    contentPadding = PaddingValues(horizontal = 20.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    itemsIndexed(LIBRARY_TABS) { idx, tab ->
                        val selected = selectedTab == tab
                        val interactionSource = remember { MutableInteractionSource() }
                        val pressed by interactionSource.collectIsPressedAsState()
                        Surface(
                            shape = CircleShape,
                            color = if (selected) glass.textPrimary else glass.chipFill,
                            border = BorderStroke(
                                1.dp,
                                if (selected) glass.glassBorderBright
                                else glass.glassBorderBright.copy(alpha = if (glass.isDark) 0.45f else 0.35f)
                            ),
                            modifier = Modifier
                                .height(34.dp)
                                .liquidHorizontalChipWarp(libraryTabsState, idx)
                                .liquidPressScale(pressed)
                                .clip(CircleShape)
                                .clickable(
                                    interactionSource = interactionSource,
                                    indication = LocalIndication.current
                                ) { selectedTab = tab }
                        ) {
                            Box(
                                contentAlignment = Alignment.Center,
                                modifier = Modifier.padding(horizontal = 14.dp)
                            ) {
                                Text(
                                    text = tab,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = SonoraTheme.fonts.mono,
                                        letterSpacing = 1.0.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.SemiBold
                                    ),
                                    color = if (selected) glass.canvas else glass.textPrimary.copy(alpha = 0.90f)
                                )
                            }
                        }
                    }
                }
            }
        }

        // Folder-Tab Grid for Playlists + New Playlist
        if (selectedTab == "PLAYLISTS" || selectedTab == "ALBUMS" || selectedTab == "KEPT") {
            when (playlistsState) {
                is UiState.Loading -> {
                    item {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(28.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            PixelMatrixLoader(dotSize = 8.dp, spacing = 5.dp, color = SonoraCrimson)
                        }
                    }
                }
                is UiState.Error -> {
                    item {
                        GlassSurface(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            shape = RoundedCornerShape(16.dp)
                        ) {
                            Text(
                                text = playlistsState.message,
                                style = MaterialTheme.typography.bodyMedium,
                                color = SonoraCrimson,
                                modifier = Modifier.padding(16.dp)
                            )
                        }
                    }
                }
                is UiState.Success -> {
                    items(
                        items = slotPairs,
                        key = { pair ->
                            pair.joinToString("_") { slot ->
                                when (slot) {
                                    is LibraryGridSlot.LikedSongsSlot -> "liked_songs"
                                    is LibraryGridSlot.PlaylistSlot -> "p_${slot.playlist.id}"
                                    is LibraryGridSlot.YtmPlaylistSlot -> "ytm_${slot.preview.playlistId}"
                                    is LibraryGridSlot.YtmLikedMusicSlot -> "ytm_liked_music"
                                    is LibraryGridSlot.CreateSlot -> "create"
                                }
                            }
                        },
                        contentType = { "playlist_pair" }
                    ) { pair ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp)
                        ) {
                            pair.forEach { slot ->
                                when (slot) {
                                    is LibraryGridSlot.LikedSongsSlot -> {
                                        val firstArt = resolvedLikedTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl
                                        FolderTabGlassCard(
                                            title = "LIKED SONGS",
                                            subtitle = "${resolvedLikedTracks.size} SONGS",
                                            artworkUrl = firstArt,
                                            fallbackResId = CoverArtworkCatalog.artworkForKey("crimson_vinyl"),
                                            onClick = onOpenLikedSongsFolder,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("folder_liked_songs")
                                        )
                                    }
                                    is LibraryGridSlot.PlaylistSlot -> {
                                        val p = slot.playlist
                                        val plLabel = when (p.sourcePlatform) {
                                            "YOUTUBE" -> "YOUTUBE"
                                            "SPOTIFY" -> "SPOTIFY"
                                            else -> "SONORA"
                                        }
                                        FolderTabGlassCard(
                                            title = p.title,
                                            subtitle = "$plLabel • ${p.trackCount} SONGS",
                                            artworkUrl = p.artworkUrl,
                                            fallbackResId = CoverArtworkCatalog.artworkForKey(p.coverKey),
                                            onClick = { onOpenPlaylist(p) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("playlist_card_${p.id}")
                                        )
                                    }
                                    is LibraryGridSlot.YtmPlaylistSlot -> {
                                        val preview = slot.preview
                                        FolderTabGlassCard(
                                            title = preview.title,
                                            subtitle = preview.channelTitle.ifBlank { "YOUTUBE MUSIC" },
                                            artworkUrl = preview.artworkUrl,
                                            fallbackResId = CoverArtworkCatalog.artworkForKey("indigo_echo"),
                                            onClick = { onOpenYtmPlaylistFolder(preview) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("ytm_synced_playlist_${preview.playlistId}")
                                        )
                                    }
                                    is LibraryGridSlot.YtmLikedMusicSlot -> {
                                        val firstArt = ytmSyncedLikedTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl
                                        val subtitle = when {
                                            isSyncingYtmAccount && ytmSyncedLikedTracks.isEmpty() -> "SYNCING..."
                                            ytmSyncedLikedTracks.isNotEmpty() -> "AUTO PLAYLIST • ${ytmSyncedLikedTracks.size} SONGS"
                                            else -> "AUTO PLAYLIST"
                                        }
                                        FolderTabGlassCard(
                                            title = "LIKED MUSIC",
                                            subtitle = subtitle,
                                            artworkUrl = firstArt,
                                            fallbackResId = CoverArtworkCatalog.artworkForKey("violet_pulse"),
                                            onClick = onOpenYtmLikedMusicFolder,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("folder_ytm_liked_music")
                                        )
                                    }
                                    is LibraryGridSlot.CreateSlot -> {
                                        FolderTabGlassCard(
                                            title = "New playlist",
                                            subtitle = "CREATE",
                                            actionIcon = Icons.Rounded.Add,
                                            onClick = onCreatePlaylist,
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("create_playlist_button")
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
            }
        }

        if (selectedTab == "SONGS" && ytmSyncedLikedTracks.isNotEmpty()) {
            item {
                Text(
                    text = "Liked Music (${ytmSyncedLikedTracks.size})",
                    style = MaterialTheme.typography.titleLarge,
                    color = glass.textPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
            items(
                items = ytmSyncedLikedTracks,
                key = { "ytm_liked_${it.trackId}" },
                contentType = { "track_row" }
            ) { track ->
                TrackRowItem(
                    track = track,
                    isCurrentTrack = playbackState.currentTrack?.trackId == track.trackId,
                    isPlaying = playbackState.isPlaying && playbackState.currentTrack?.trackId == track.trackId,
                    isLiked = likedTrackIds.contains(track.trackId),
                    onPlayClick = { onPlayTrack(track, ytmSyncedLikedTracks) },
                    onLongClick = { onTrackLongPress(track, ytmSyncedLikedTracks) },
                    onToggleLike = { onToggleLike(track) },
                    onAddToPlaylistClick = { onAddToPlaylistClick(track) },
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
        }

        // Liked / Saved Songs Section in SONGS tab
        if (selectedTab == "SONGS") {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Favorite,
                        contentDescription = null,
                        tint = SonoraCrimson,
                        modifier = Modifier.size(20.dp)
                    )
                    Text(
                        text = "Favorite Songs (${resolvedLikedTracks.size})",
                        style = MaterialTheme.typography.titleLarge,
                        color = glass.textPrimary
                    )
                }
            }

            if (resolvedLikedTracks.isEmpty()) {
                item {
                    GlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                    ) {
                        Text(
                            text = "Tap the heart icon on any track to keep your favorites ready here.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(
                    items = resolvedLikedTracks,
                    key = { "liked_${it.trackId}" },
                    contentType = { "track_row" }
                ) { track ->
                    TrackRowItem(
                        track = track,
                        isCurrentTrack = playbackState.currentTrack?.trackId == track.trackId,
                        isPlaying = playbackState.isPlaying && playbackState.currentTrack?.trackId == track.trackId,
                        isLiked = true,
                        onPlayClick = { onPlayTrack(track, resolvedLikedTracks) },
                        onLongClick = { onTrackLongPress(track, resolvedLikedTracks) },
                        onToggleLike = { onToggleLike(track) },
                        onAddToPlaylistClick = { onAddToPlaylistClick(track) },
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            }
        }

        // On This Phone (SAF Local Music Folders)
        if (selectedTab == "ON THIS PHONE" || selectedTab == "SONGS") {
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.FolderOpen,
                            contentDescription = null,
                            tint = SonoraCrimson,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "On This Phone (${localTracks.size})",
                            style = MaterialTheme.typography.titleLarge,
                            color = glass.textPrimary
                        )
                    }
                    LiquidPillButton(
                        text = "FOLDERS",
                        onClick = onChooseLocalFolders,
                        modifier = Modifier.testTag("library_choose_folders")
                    )
                }
            }

            if (localTracks.isEmpty()) {
                item {
                    val interactionSource = remember { MutableInteractionSource() }
                    val pressed by interactionSource.collectIsPressedAsState()
                    GlassSurface(
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 20.dp)
                            .liquidPressScale(pressed)
                            .clip(RoundedCornerShape(16.dp))
                            .clickable(
                                interactionSource = interactionSource,
                                indication = LocalIndication.current,
                                onClick = onChooseLocalFolders
                            )
                    ) {
                        Text(
                            text = "Tap to choose local music folders on this phone and play lossless FLAC, MP3, or M4A tracks directly.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary,
                            modifier = Modifier.padding(16.dp)
                        )
                    }
                }
            } else {
                items(
                    items = localTracks,
                    key = { "local_${it.trackId}" },
                    contentType = { "track_row" }
                ) { track ->
                    TrackRowItem(
                        track = track,
                        isCurrentTrack = playbackState.currentTrack?.trackId == track.trackId,
                        isPlaying = playbackState.isPlaying && playbackState.currentTrack?.trackId == track.trackId,
                        isLiked = false,
                        onPlayClick = { onPlayTrack(track, localTracks) },
                        onLongClick = { onTrackLongPress(track, localTracks) },
                        onToggleLike = { onToggleLike(track) },
                        onAddToPlaylistClick = { onAddToPlaylistClick(track) },
                        modifier = Modifier.padding(horizontal = 20.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun SyncedPlaylistCard(
    playlist: SyncedPlaylist,
    onClick: () -> Unit
) {
    val fallbackPainter = painterResource(id = CoverArtworkCatalog.artworkForKey(playlist.coverKey))
    val platformLabel = when (playlist.sourcePlatform) {
        "SPOTIFY" -> "Spotify"
        "YOUTUBE" -> "YouTube"
        else -> null
    }
    val badgeColor = if (playlist.sourcePlatform == "SPOTIFY") SpotifyGreen else YouTubeRed

    GlassSurface(
        shape = RoundedCornerShape(20.dp),
        tintAlpha = 0.08f,
        borderHighlight = true,
        modifier = Modifier
            .width(164.dp)
            .clip(RoundedCornerShape(20.dp))
            .clickable(onClick = onClick)
            .testTag("playlist_card_${playlist.id}")
    ) {
        Column {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(148.dp)
            ) {
                val showArt = LocalSonoraArtistAlbumArtEnabled.current
                if (showArt && !playlist.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = playlist.artworkUrl,
                        contentDescription = playlist.title,
                        placeholder = fallbackPainter,
                        error = fallbackPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Image(
                        painter = fallbackPainter,
                        contentDescription = playlist.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                ArtworkReadabilityScrim(
                    topAlpha = 0.14f,
                    midAlpha = 0.42f,
                    bottomAlpha = 0.88f
                )
                if (platformLabel != null) {
                    Surface(
                        shape = CircleShape,
                        color = SonoraTheme.glassColors.artworkBadgeBackdrop,
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.65f)),
                        modifier = Modifier
                            .align(Alignment.TopStart)
                            .padding(8.dp)
                    ) {
                        Text(
                            text = platformLabel,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = badgeColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                        )
                    }
                }
            }
            Column(modifier = Modifier.padding(12.dp)) {
                val glass = SonoraTheme.glassColors
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${playlist.trackCount} tracks",
                    style = MaterialTheme.typography.labelMedium,
                    color = glass.textSecondary
                )
            }
        }
    }
}

@Composable
fun PlaylistDetailScreen(
    playlist: SyncedPlaylist,
    importedTracksMap: Map<String, ImportedTrack>,
    likedTracks: List<LikedTrack>,
    playbackState: PlaybackUiState,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onPlayPlaylist: (SyncedPlaylist, ImportedTrack?) -> Unit,
    onTrackLongPress: (ImportedTrack, List<ImportedTrack>) -> Unit = { _, _ -> },
    onWatchYouTubeInApp: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onRenamePlaylist: (String, String, String) -> Unit,
    onMoveTrackUp: (SyncedPlaylist, Int) -> Unit,
    onRemoveTrack: (SyncedPlaylist, String) -> Unit,
    onDeletePlaylist: (SyncedPlaylist) -> Unit,
    onAddTrackToPlaylist: (SyncedPlaylist, ImportedTrack) -> Unit,
    onOpenMenu: () -> Unit
) {
    BackHandler(onBack = onBack)
    val glass = SonoraTheme.glassColors

    var showEditDialog by remember { mutableStateOf(false) }

    val likedById = remember(likedTracks) { likedTracks.associate { it.trackId to it.toImportedTrack() } }

    val playlistTracks = remember(playlist.trackIds, importedTracksMap, likedById) {
        playlist.trackIds.mapNotNull { id ->
            importedTracksMap[id] ?: likedById[id]
        }
    }

    val quickAddSuggestions = remember(playlist.trackIds, likedTracks, importedTracksMap) {
        val candidates = likedTracks.map { importedTracksMap[it.trackId] ?: it.toImportedTrack() }
            .distinctBy { it.trackId }
        candidates.filterNot { playlist.trackIds.contains(it.trackId) }
    }

    val isExternal = playlist.sourcePlatform == "SPOTIFY" || playlist.sourcePlatform == "YOUTUBE"
    val fallbackPainter = painterResource(id = CoverArtworkCatalog.artworkForKey(playlist.coverKey))

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("playlist_detail_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Library",
                        tint = glass.textPrimary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = { showEditDialog = true },
                        modifier = Modifier.minimumInteractiveComponentSize()
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.Edit,
                            contentDescription = "Edit playlist",
                            tint = glass.textPrimary
                        )
                    }
                    IconButton(
                        onClick = {
                            onDeletePlaylist(playlist)
                            onBack()
                        },
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("delete_playlist_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.DeleteOutline,
                            contentDescription = "Delete playlist",
                            tint = SonoraCrimson
                        )
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    TopRightMenuButton(onClick = onOpenMenu)
                }
            }
        }

        // Playlist Hero
        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val showArt = LocalSonoraArtistAlbumArtEnabled.current
                if (showArt && !playlist.artworkUrl.isNullOrBlank()) {
                    AsyncImage(
                        model = playlist.artworkUrl,
                        contentDescription = playlist.title,
                        placeholder = fallbackPainter,
                        error = fallbackPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(190.dp)
                            .clip(RoundedCornerShape(24.dp))
                    )
                } else {
                    Image(
                        painter = fallbackPainter,
                        contentDescription = playlist.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(190.dp)
                            .clip(RoundedCornerShape(24.dp))
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (isExternal) {
                    val isSpotify = playlist.sourcePlatform == "SPOTIFY"
                    val accent = if (isSpotify) SpotifyGreen else YouTubeRed
                    Surface(
                        shape = CircleShape,
                        color = accent.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, accent.copy(alpha = 0.45f)),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = if (isSpotify) "IMPORTED FROM SPOTIFY" else "IMPORTED FROM YOUTUBE",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = playlist.title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = glass.textPrimary
                )
                if (playlist.description.isNotBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = playlist.description,
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                val playInteraction = remember { MutableInteractionSource() }
                val playPressed by playInteraction.collectIsPressedAsState()
                Button(
                    onClick = { onPlayPlaylist(playlist, null) },
                    interactionSource = playInteraction,
                    colors = ButtonDefaults.buttonColors(containerColor = SonoraCrimson),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(48.dp)
                        .liquidPressScale(playPressed)
                        .testTag("play_playlist_button")
                ) {
                    Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Play Playlist")
                }
                if (!playlist.sourceUrl.isNullOrBlank() && isExternal) {
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (playlist.sourcePlatform == "YOUTUBE" && playlistTracks.isNotEmpty()) {
                            TextButton(
                                onClick = { onWatchYouTubeInApp(playlistTracks.first(), playlistTracks) },
                                modifier = Modifier.testTag("watch_playlist_youtube_in_app")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.PlayArrow,
                                    contentDescription = null,
                                    tint = SonoraCrimson,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Play in Sonora", color = glass.textPrimary)
                            }
                        }
                        TextButton(
                            onClick = { onOpenExternalUrl(playlist.sourceUrl) },
                            modifier = Modifier.testTag("open_external_playlist_link")
                        ) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                                contentDescription = null,
                                tint = glass.textSecondary,
                                modifier = Modifier.size(16.dp)
                            )
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                text = if (playlist.sourcePlatform == "SPOTIFY") "Open Spotify" else "Open YouTube Music",
                                color = glass.textSecondary
                            )
                        }
                    }
                }
            }
        }

        // Tracks in Playlist
        if (playlistTracks.isEmpty()) {
            item {
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Text(
                        text = "This playlist is empty. Search or browse YouTube Music and tap + to add tracks.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            }
        } else {
            itemsIndexed(playlistTracks, key = { index, track ->
                "pl_${index}_${track.trackId}"
            }) { index, track ->
                val isCurrent = playbackState.currentTrack?.trackId == track.trackId
                PlaylistTrackDetailRow(
                    track = track,
                    isCurrent = isCurrent,
                    isPlaying = playbackState.isPlaying,
                    canMoveUp = index > 0,
                    onClick = { onPlayPlaylist(playlist, track) },
                    onLongClick = { onTrackLongPress(track, playlistTracks) },
                    onMoveUp = { onMoveTrackUp(playlist, index) },
                    onSecondaryAction = {
                        if (track.sourcePlatform == "YOUTUBE") {
                            onWatchYouTubeInApp(track, playlistTracks)
                        } else {
                            onOpenExternalUrl(track.externalUrl)
                        }
                    },
                    onRemove = { onRemoveTrack(playlist, track.trackId) }
                )
            }
        }

        // Quick Add from Favorites
        if (quickAddSuggestions.isNotEmpty()) {
            item {
                Text(
                    text = "Quick Add from Favorites",
                    style = MaterialTheme.typography.titleMedium,
                    color = glass.textPrimary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp)
                )
            }
            items(quickAddSuggestions, key = { "suggest_${it.trackId}" }) { track ->
                GlassSurface(
                    shape = RoundedCornerShape(14.dp),
                    tintAlpha = 0.05f,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (LocalSonoraArtistAlbumArtEnabled.current && track.artworkUrl.isNotBlank()) {
                            AsyncImage(
                                model = track.artworkUrl,
                                contentDescription = track.title,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(glass.chipFill)
                            )
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(10.dp))
                                    .background(glass.chipFill)
                            )
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = track.title,
                                style = MaterialTheme.typography.titleSmall,
                                color = glass.textPrimary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = track.artist,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                        IconButton(
                            onClick = { onAddTrackToPlaylist(playlist, track) },
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("quick_add_${track.trackId}")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Add,
                                contentDescription = "Add ${track.title}",
                                tint = SonoraCrimson
                            )
                        }
                    }
                }
            }
        }
    }

    if (showEditDialog) {
        CreateOrEditPlaylistDialog(
            initialTitle = playlist.title,
            initialDescription = playlist.description,
            initialCoverKey = playlist.coverKey,
            isEditMode = true,
            onDismiss = { showEditDialog = false },
            onConfirm = { newTitle, newDesc, _ ->
                onRenamePlaylist(playlist.id, newTitle, newDesc)
                showEditDialog = false
            }
        )
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PlaylistTrackDetailRow(
    track: ImportedTrack,
    isCurrent: Boolean,
    isPlaying: Boolean,
    canMoveUp: Boolean,
    onClick: () -> Unit,
    onLongClick: (() -> Unit)? = null,
    onMoveUp: () -> Unit,
    onSecondaryAction: () -> Unit,
    onRemove: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    val haptic = LocalHapticFeedback.current
    val statusSuffix = if (track.sourcePlatform == "SPOTIFY") " • Spotify" else " • YouTube Music"

    GlassSurface(
        shape = RoundedCornerShape(16.dp),
        tintAlpha = if (isCurrent) 0.16f else 0.06f,
        borderHighlight = isCurrent,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp)
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onClick,
                onLongClick = onLongClick?.let { longAction ->
                    {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        longAction()
                    }
                }
            )
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(glass.chipFill)
            ) {
                if (LocalSonoraArtistAlbumArtEnabled.current && track.artworkUrl.isNotBlank()) {
                    AsyncImage(
                        model = track.artworkUrl,
                        contentDescription = track.title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                }
                if (isCurrent) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(Color(0xA606060C)),
                        contentAlignment = Alignment.Center
                    ) {
                        AnimatedEqualizerBars(isPlaying = isPlaying, color = Color.White)
                    }
                }
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = track.title,
                    style = MaterialTheme.typography.titleSmall,
                    color = if (isCurrent) SonoraCrimson else glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = "${track.artist} • ${formatDuration(track.durationMs)}$statusSuffix",
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            if (canMoveUp) {
                IconButton(
                    onClick = onMoveUp,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowUpward,
                        contentDescription = "Move track up",
                        tint = glass.textSecondary
                    )
                }
            }
            IconButton(
                onClick = onSecondaryAction,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("secondary_imported_${track.trackId}")
            ) {
                if (track.sourcePlatform == "YOUTUBE") {
                    Icon(
                        imageVector = Icons.Rounded.PlayArrow,
                        contentDescription = "Play in Sonora",
                        tint = SonoraCrimson
                    )
                } else {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.OpenInNew,
                        contentDescription = "Open in Spotify",
                        tint = glass.textSecondary
                    )
                }
            }
            IconButton(
                onClick = onRemove,
                modifier = Modifier.minimumInteractiveComponentSize()
            ) {
                Icon(
                    imageVector = Icons.Rounded.RemoveCircleOutline,
                    contentDescription = "Remove from playlist",
                    tint = glass.textTertiary
                )
            }
        }
    }
}

@Composable
fun LibraryFolderDetailScreen(
    title: String,
    subtitle: String,
    badgeLabel: String? = null,
    artworkUrl: String?,
    fallbackCoverKey: String = "crimson_vinyl",
    tracks: List<ImportedTrack>,
    isLoading: Boolean = false,
    errorMessage: String? = null,
    likedTrackIds: Set<String>,
    playbackState: PlaybackUiState,
    bottomContentPadding: PaddingValues,
    onBack: () -> Unit,
    onRefresh: (() -> Unit)? = null,
    emptyActionLabel: String? = null,
    onEmptyAction: (() -> Unit)? = null,
    onPlayTrack: (ImportedTrack, List<ImportedTrack>) -> Unit,
    onTrackLongPress: (ImportedTrack, List<ImportedTrack>) -> Unit = { _, _ -> },
    onToggleLike: (ImportedTrack) -> Unit,
    onAddToPlaylistClick: (ImportedTrack) -> Unit,
    onOpenMenu: () -> Unit
) {
    BackHandler(onBack = onBack)
    val glass = SonoraTheme.glassColors
    val fallbackPainter = painterResource(id = CoverArtworkCatalog.artworkForKey(fallbackCoverKey))
    val resolvedArtwork = artworkUrl?.takeIf { it.isNotBlank() }
        ?: tracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("library_folder_detail_screen"),
        contentPadding = PaddingValues(
            top = 12.dp,
            bottom = bottomContentPadding.calculateBottomPadding() + 24.dp
        ),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(
                    onClick = onBack,
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("library_folder_back")
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.ArrowBack,
                        contentDescription = "Back to Library",
                        tint = glass.textPrimary
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (onRefresh != null) {
                        IconButton(
                            onClick = onRefresh,
                            modifier = Modifier
                                .minimumInteractiveComponentSize()
                                .testTag("library_folder_refresh")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.Refresh,
                                contentDescription = "Refresh songs",
                                tint = glass.textPrimary
                            )
                        }
                    }
                    Spacer(modifier = Modifier.width(4.dp))
                    TopRightMenuButton(onClick = onOpenMenu)
                }
            }
        }

        item {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                val showArt = LocalSonoraArtistAlbumArtEnabled.current
                if (showArt && !resolvedArtwork.isNullOrBlank()) {
                    AsyncImage(
                        model = resolvedArtwork,
                        contentDescription = title,
                        placeholder = fallbackPainter,
                        error = fallbackPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(190.dp)
                            .clip(RoundedCornerShape(24.dp))
                    )
                } else {
                    Image(
                        painter = fallbackPainter,
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier
                            .size(190.dp)
                            .clip(RoundedCornerShape(24.dp))
                    )
                }
                Spacer(modifier = Modifier.height(14.dp))
                if (!badgeLabel.isNullOrBlank()) {
                    Surface(
                        shape = CircleShape,
                        color = SonoraCrimson.copy(alpha = 0.16f),
                        border = BorderStroke(1.dp, SonoraCrimson.copy(alpha = 0.45f)),
                        modifier = Modifier.padding(bottom = 8.dp)
                    ) {
                        Text(
                            text = badgeLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = SonoraCrimson,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
                Text(
                    text = title,
                    style = MaterialTheme.typography.headlineLarge,
                    color = glass.textPrimary,
                    textAlign = TextAlign.Center
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = if (isLoading && tracks.isEmpty()) {
                        "$subtitle • Loading all songs…"
                    } else {
                        "$subtitle • ${tracks.size} songs"
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    textAlign = TextAlign.Center
                )
                if (tracks.isNotEmpty()) {
                    Spacer(modifier = Modifier.height(14.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        val playInteraction = remember { MutableInteractionSource() }
                        val playPressed by playInteraction.collectIsPressedAsState()
                        Button(
                            onClick = { onPlayTrack(tracks.first(), tracks) },
                            interactionSource = playInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = SonoraCrimson,
                                contentColor = Color.White
                            ),
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .liquidPressScale(playPressed)
                                .testTag("play_folder_button")
                        ) {
                            Icon(Icons.Rounded.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Play All", fontWeight = FontWeight.SemiBold)
                        }

                        val shuffleInteraction = remember { MutableInteractionSource() }
                        val shufflePressed by shuffleInteraction.collectIsPressedAsState()
                        Button(
                            onClick = {
                                val shuffled = tracks.shuffled()
                                onPlayTrack(shuffled.first(), shuffled)
                            },
                            interactionSource = shuffleInteraction,
                            colors = ButtonDefaults.buttonColors(
                                containerColor = glass.chipFill,
                                contentColor = glass.textPrimary
                            ),
                            border = BorderStroke(1.dp, glass.glassBorderSoft),
                            shape = CircleShape,
                            modifier = Modifier
                                .weight(1f)
                                .height(48.dp)
                                .liquidPressScale(shufflePressed)
                                .testTag("shuffle_folder_button")
                        ) {
                            Icon(Icons.Rounded.Shuffle, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Shuffle", fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }
        }

        if (isLoading && tracks.isEmpty()) {
            item {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(32.dp),
                    contentAlignment = Alignment.Center
                ) {
                    PixelMatrixLoader(dotSize = 8.dp, spacing = 5.dp, color = SonoraCrimson)
                }
            }
        } else if (tracks.isEmpty()) {
            item {
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = errorMessage ?: "No songs found in this folder yet.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = glass.textSecondary
                        )
                        if (onRefresh != null) {
                            LiquidPillButton(
                                text = "TRY AGAIN",
                                leadingIcon = Icons.Rounded.Refresh,
                                onClick = onRefresh,
                                modifier = Modifier.testTag("library_folder_retry")
                            )
                        }
                        if (!emptyActionLabel.isNullOrBlank() && onEmptyAction != null) {
                            LiquidPillButton(
                                text = emptyActionLabel,
                                leadingIcon = Icons.Rounded.FolderOpen,
                                onClick = onEmptyAction,
                                modifier = Modifier.testTag("library_folder_empty_action")
                            )
                        }
                    }
                }
            }
        } else {
            itemsIndexed(
                items = tracks,
                key = { index, track -> "folder_${index}_${track.trackId}" },
                contentType = { _, _ -> "track_row" }
            ) { _, track ->
                TrackRowItem(
                    track = track,
                    isCurrentTrack = playbackState.currentTrack?.trackId == track.trackId,
                    isPlaying = playbackState.isPlaying && playbackState.currentTrack?.trackId == track.trackId,
                    isLiked = likedTrackIds.contains(track.trackId),
                    onPlayClick = { onPlayTrack(track, tracks) },
                    onLongClick = { onTrackLongPress(track, tracks) },
                    onToggleLike = { onToggleLike(track) },
                    onAddToPlaylistClick = { onAddToPlaylistClick(track) },
                    modifier = Modifier.padding(horizontal = 20.dp)
                )
            }
        }
    }
}


