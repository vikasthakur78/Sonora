package com.example.ui.components

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Clear
import androidx.compose.material.icons.rounded.CloudDownload
import androidx.compose.material.icons.rounded.ContentPaste
import androidx.compose.material.icons.rounded.ErrorOutline
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.model.ExternalPlatform
import com.example.ui.theme.OfflineTeal
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import com.example.viewmodel.ImportPlaylistUiState

private val SpotifyGreen = Color(0xFF1DB954)
private val YouTubeRed = Color(0xFFFF2442)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportPlaylistSheet(
    importState: ImportPlaylistUiState,
    onFetchPlaylist: (String, ExternalPlatform) -> Unit,
    onConfirmImport: (playImmediately: Boolean) -> Unit,
    onReset: () -> Unit,
    onDismiss: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val clipboard = LocalClipboardManager.current

    var urlInput by remember { mutableStateOf("") }
    var selectedPlatform by remember { mutableStateOf(ExternalPlatform.AUTO) }

    ModalBottomSheet(
        onDismissRequest = {
            onReset()
            onDismiss()
        },
        sheetState = sheetState,
        containerColor = glass.elevated,
        contentColor = glass.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(SonoraCrimson.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Rounded.CloudDownload,
                        contentDescription = null,
                        tint = SonoraCrimson
                    )
                }
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Import Playlist",
                        style = MaterialTheme.typography.titleLarge,
                        color = glass.textPrimary
                    )
                    Text(
                        text = "Import public playlists from YouTube Music or Spotify",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary
                    )
                }
            }

            // Platform Selection Chips
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                val options = listOf(
                    ExternalPlatform.AUTO to "Auto-Detect",
                    ExternalPlatform.YOUTUBE to "YouTube Music",
                    ExternalPlatform.SPOTIFY to "Spotify"
                )
                options.forEach { (platform, label) ->
                    val selected = selectedPlatform == platform
                    val accent = when (platform) {
                        ExternalPlatform.YOUTUBE -> YouTubeRed
                        ExternalPlatform.SPOTIFY -> SpotifyGreen
                        ExternalPlatform.AUTO -> SonoraCrimson
                    }
                    FilterChip(
                        selected = selected,
                        onClick = { selectedPlatform = platform },
                        label = {
                            Text(
                                text = label,
                                style = MaterialTheme.typography.labelLarge
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = accent.copy(alpha = 0.22f),
                            selectedLabelColor = glass.textPrimary,
                            containerColor = glass.chipFill,
                            labelColor = glass.textSecondary
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = selected,
                            borderColor = glass.glassBorderSoft,
                            selectedBorderColor = accent.copy(alpha = 0.7f)
                        ),
                        modifier = Modifier.testTag("import_platform_${platform.name.lowercase()}")
                    )
                }
            }

            // URL / Playlist ID Input
            OutlinedTextField(
                value = urlInput,
                onValueChange = {
                    urlInput = it
                    if (importState is ImportPlaylistUiState.Error) {
                        onReset()
                    }
                },
                label = { Text("Playlist URL or ID") },
                placeholder = {
                    Text(
                        text = "open.spotify.com/playlist/... or youtube.com/playlist?list=...",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                leadingIcon = {
                    Icon(
                        imageVector = Icons.Rounded.Link,
                        contentDescription = null,
                        tint = glass.textSecondary
                    )
                },
                trailingIcon = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        if (urlInput.isNotEmpty()) {
                            IconButton(
                                onClick = {
                                    urlInput = ""
                                    onReset()
                                },
                                modifier = Modifier.minimumInteractiveComponentSize()
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.Clear,
                                    contentDescription = "Clear link",
                                    tint = glass.textSecondary
                                )
                            }
                        } else {
                            IconButton(
                                onClick = {
                                    clipboard.getText()?.text?.trim()?.takeIf { it.isNotEmpty() }?.let {
                                        urlInput = it
                                    }
                                },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("paste_playlist_link_button")
                            ) {
                                Icon(
                                    imageVector = Icons.Rounded.ContentPaste,
                                    contentDescription = "Paste from clipboard",
                                    tint = SonoraCrimson
                                )
                            }
                        }
                    }
                },
                singleLine = true,
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("import_playlist_url_input"),
                colors = OutlinedTextFieldDefaults.colors(
                    focusedBorderColor = SonoraCrimson,
                    unfocusedBorderColor = glass.glassBorderSoft,
                    focusedLabelColor = SonoraCrimson,
                    focusedTextColor = glass.textPrimary,
                    unfocusedTextColor = glass.textPrimary
                )
            )

            Text(
                text = "Supports YouTube, YouTube Music (?list=...), and public Spotify playlist links or URIs.",
                style = MaterialTheme.typography.labelMedium,
                color = glass.textTertiary
            )

            if (importState is ImportPlaylistUiState.Error) {
                GlassSurface(
                    shape = RoundedCornerShape(14.dp),
                    tintAlpha = 0.14f,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.ErrorOutline,
                            contentDescription = null,
                            tint = Color(0xFFFF8A98)
                        )
                        Text(
                            text = importState.message,
                            style = MaterialTheme.typography.bodyMedium,
                            color = Color(0xFFFFB4BE),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            if (importState is ImportPlaylistUiState.Preview) {
                val fetched = importState.fetched
                val isSpotify = fetched.platform == "SPOTIFY"
                val badgeColor = if (isSpotify) SpotifyGreen else YouTubeRed

                GlassSurface(
                    shape = RoundedCornerShape(18.dp),
                    tintAlpha = 0.10f,
                    borderHighlight = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(64.dp)
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(Color.White.copy(alpha = 0.08f)),
                                contentAlignment = Alignment.Center
                            ) {
                                if (!fetched.artworkUrl.isNullOrBlank()) {
                                    AsyncImage(
                                        model = fetched.artworkUrl,
                                        contentDescription = fetched.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier.matchParentSize()
                                    )
                                } else {
                                    Icon(
                                        imageVector = Icons.Rounded.MusicNote,
                                        contentDescription = null,
                                        tint = badgeColor,
                                        modifier = Modifier.size(28.dp)
                                    )
                                }
                            }

                            Column(modifier = Modifier.weight(1f)) {
                                Surface(
                                    shape = CircleShape,
                                    color = badgeColor.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.45f))
                                ) {
                                    Text(
                                        text = if (isSpotify) "SPOTIFY" else "YOUTUBE",
                                        style = MaterialTheme.typography.labelSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = badgeColor,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = fetched.title,
                                    style = MaterialTheme.typography.titleMedium,
                                    color = glass.textPrimary,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "${fetched.tracks.size} tracks • Full playback ready",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = glass.textSecondary
                                )
                            }
                        }

                        LazyColumn(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(max = 190.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            items(fetched.tracks.take(25), key = { it.trackId }) { track ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    AsyncImage(
                                        model = track.artworkUrl,
                                        contentDescription = track.title,
                                        contentScale = ContentScale.Crop,
                                        modifier = Modifier
                                            .size(38.dp)
                                            .clip(RoundedCornerShape(8.dp))
                                            .background(glass.chipFill)
                                    )
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = track.title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Medium,
                                            color = glass.textPrimary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = "${track.artist} • ${formatDuration(track.durationMs)}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = glass.textSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    }
                                    Text(
                                        text = "Full",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = OfflineTeal
                                    )
                                }
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = { onConfirmImport(false) },
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(0.45f)
                            .height(48.dp)
                            .testTag("confirm_import_playlist_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.CheckCircle,
                            contentDescription = null,
                            tint = glass.textPrimary,
                            modifier = Modifier.size(16.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import", color = glass.textPrimary)
                    }
                    Button(
                        onClick = { onConfirmImport(true) },
                        colors = ButtonDefaults.buttonColors(containerColor = SonoraCrimson),
                        shape = CircleShape,
                        modifier = Modifier
                            .weight(0.55f)
                            .height(48.dp)
                            .testTag("confirm_import_and_play_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.PlayArrow,
                            contentDescription = null,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import & Play")
                    }
                }
                TextButton(
                    onClick = onReset,
                    modifier = Modifier.align(Alignment.CenterHorizontally)
                ) {
                    Text("Use a different link", color = glass.textSecondary)
                }
            } else {
                val isLoading = importState is ImportPlaylistUiState.Loading
                Button(
                    onClick = { onFetchPlaylist(urlInput, selectedPlatform) },
                    enabled = urlInput.isNotBlank() && !isLoading,
                    colors = ButtonDefaults.buttonColors(containerColor = SonoraCrimson),
                    shape = CircleShape,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(50.dp)
                        .testTag("fetch_external_playlist_button")
                ) {
                    if (isLoading) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(20.dp),
                            color = Color.White,
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Fetching Playlist…")
                    } else {
                        Icon(
                            imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                            contentDescription = null
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Fetch Playlist")
                    }
                }
            }
        }
    }
}
