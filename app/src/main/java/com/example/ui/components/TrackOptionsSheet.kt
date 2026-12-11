package com.example.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.PlaylistPlay
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Radio
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ImportedTrack
import com.example.ui.theme.LocalSonoraArtistAlbumArtEnabled
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TrackOptionsBottomSheet(
    track: ImportedTrack,
    isLiked: Boolean,
    onDismiss: () -> Unit,
    onPlayNext: () -> Unit,
    onAddToQueue: () -> Unit,
    onPlayNow: () -> Unit,
    onStartRadio: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onToggleLike: () -> Unit,
    onShare: (() -> Unit)? = null,
    onOpenInYouTubeMusic: (() -> Unit)? = null
) {
    val glass = SonoraTheme.glassColors
    val fonts = SonoraTheme.fonts
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val fallbackPainter = painterResource(id = R.drawable.img_cover_midnight_bloom)
    val isYouTubeTrack = track.trackId.startsWith("yt_") && track.trackId.removePrefix("yt_").length == 11
    val hasWebUrl = track.externalUrl.startsWith("http")

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (glass.isLiquid) glass.elevated.copy(alpha = 0.95f) else glass.elevated,
        contentColor = glass.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(54.dp)
                        .clip(RoundedCornerShape(12.dp))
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
                    } else if (LocalSonoraArtistAlbumArtEnabled.current) {
                        Image(
                            painter = fallbackPainter,
                            contentDescription = track.title,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.MusicNote,
                            contentDescription = track.title,
                            tint = SonoraCrimson
                        )
                    }
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = track.title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = glass.textPrimary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    val meta = buildString {
                        append(track.artist)
                        if (track.durationMs > 0L) {
                            append(" • ${formatDuration(track.durationMs)}")
                        }
                    }
                    Text(
                        text = meta,
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = {
                        onToggleLike()
                        onDismiss()
                    },
                    modifier = Modifier
                        .minimumInteractiveComponentSize()
                        .testTag("track_sheet_quick_like")
                ) {
                    Icon(
                        imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        contentDescription = if (isLiked) "Remove favorite" else "Add favorite",
                        tint = if (isLiked) SonoraCrimson else glass.textSecondary
                    )
                }
            }

            HorizontalDivider(color = glass.divider)

            GlassSurface(
                shape = RoundedCornerShape(18.dp),
                tintAlpha = 0.08f,
                borderHighlight = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    TrackOptionMenuRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistPlay,
                        title = "Play Next",
                        subtitle = "Insert right after current song",
                        tint = SonoraCrimson,
                        testTag = "track_option_play_next",
                        onClick = {
                            onPlayNext()
                            onDismiss()
                        }
                    )
                    HorizontalDivider(color = glass.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    TrackOptionMenuRow(
                        icon = Icons.AutoMirrored.Rounded.QueueMusic,
                        title = "Add to Queue",
                        subtitle = "Play after upcoming tracks",
                        testTag = "track_option_add_queue",
                        onClick = {
                            onAddToQueue()
                            onDismiss()
                        }
                    )
                    HorizontalDivider(color = glass.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    TrackOptionMenuRow(
                        icon = Icons.Rounded.PlayArrow,
                        title = "Play Now",
                        subtitle = "Start playing immediately",
                        testTag = "track_option_play_now",
                        onClick = {
                            onPlayNow()
                            onDismiss()
                        }
                    )
                    if (isYouTubeTrack) {
                        HorizontalDivider(color = glass.divider, modifier = Modifier.padding(horizontal = 16.dp))
                        TrackOptionMenuRow(
                            icon = Icons.Rounded.Radio,
                            title = "Start Radio",
                            subtitle = "Build a continuous mix from this song",
                            testTag = "track_option_start_radio",
                            onClick = {
                                onStartRadio()
                                onDismiss()
                            }
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(2.dp))

            GlassSurface(
                shape = RoundedCornerShape(18.dp),
                tintAlpha = 0.08f,
                borderHighlight = true,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column {
                    TrackOptionMenuRow(
                        icon = Icons.AutoMirrored.Rounded.PlaylistAdd,
                        title = "Add to Playlist",
                        subtitle = "Save to a Sonora playlist",
                        testTag = "track_option_add_playlist",
                        onClick = {
                            onDismiss()
                            onAddToPlaylist()
                        }
                    )
                    HorizontalDivider(color = glass.divider, modifier = Modifier.padding(horizontal = 16.dp))
                    TrackOptionMenuRow(
                        icon = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                        title = if (isLiked) "Remove from Favorites" else "Save to Favorites",
                        subtitle = if (isLiked) "Liked in your Sonora library" else "Keep in Liked Songs",
                        tint = if (isLiked) SonoraCrimson else glass.textPrimary,
                        testTag = "track_option_toggle_like",
                        onClick = {
                            onToggleLike()
                            onDismiss()
                        }
                    )
                    if (hasWebUrl && onShare != null) {
                        HorizontalDivider(color = glass.divider, modifier = Modifier.padding(horizontal = 16.dp))
                        TrackOptionMenuRow(
                            icon = Icons.Rounded.Share,
                            title = "Share Song",
                            subtitle = "Send YouTube Music link",
                            testTag = "track_option_share",
                            onClick = {
                                onDismiss()
                                onShare()
                            }
                        )
                    }
                    if (hasWebUrl && onOpenInYouTubeMusic != null) {
                        HorizontalDivider(color = glass.divider, modifier = Modifier.padding(horizontal = 16.dp))
                        TrackOptionMenuRow(
                            icon = Icons.AutoMirrored.Rounded.OpenInNew,
                            title = "Open in YouTube Music",
                            subtitle = "View source track page",
                            testTag = "track_option_open_ytm",
                            onClick = {
                                onDismiss()
                                onOpenInYouTubeMusic()
                            }
                        )
                    }
                }
            }

            Text(
                text = "LONG PRESS ANY SONG ANYWHERE FOR QUICK ACTIONS",
                style = MaterialTheme.typography.labelSmall.copy(
                    fontFamily = fonts.mono,
                    letterSpacing = 1.0.sp
                ),
                color = glass.textTertiary,
                modifier = Modifier
                    .padding(top = 4.dp, start = 4.dp)
            )
        }
    }
}

@Composable
private fun TrackOptionMenuRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    testTag: String,
    tint: Color? = null,
    onClick: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp)
            .testTag(testTag),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = title,
            tint = tint ?: glass.textPrimary,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.SemiBold,
                color = glass.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = glass.textSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
