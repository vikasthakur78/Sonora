package com.example.ui.screens

import android.graphics.Matrix
import android.os.Build
import android.view.TextureView
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.OpenInNew
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.automirrored.rounded.QueueMusic
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.Bedtime
import androidx.compose.material.icons.rounded.Cast
import androidx.compose.material.icons.rounded.Close
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.FormatQuote
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.MoreHoriz
import androidx.compose.material.icons.rounded.Movie
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material.icons.rounded.Pause
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Repeat
import androidx.compose.material.icons.rounded.RepeatOne
import androidx.compose.material.icons.rounded.Shuffle
import androidx.compose.material.icons.rounded.SkipNext
import androidx.compose.material.icons.rounded.SkipPrevious
import androidx.compose.material.icons.rounded.SmartDisplay
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.media3.common.Player
import coil.compose.AsyncImage
import com.example.data.LyricsUiState
import com.example.model.CoverEffectMode
import com.example.model.ImportedTrack
import com.example.model.SonoraSettings
import com.example.player.PlaybackUiState
import com.example.player.SleepTimerMode
import com.example.ui.components.AmbientGlassBackdrop
import com.example.ui.components.AnimatedEqualizerBars
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiquidPillButton
import com.example.ui.components.LiquidSegmentedControl
import com.example.ui.components.RealGlassBackdropContainer
import com.example.ui.components.TimedLyricsView
import com.example.ui.components.formatDuration
import com.example.ui.components.liquidConvexLensEffect
import com.example.ui.components.liquidPressScale
import com.example.ui.components.rememberSonoraHaptic
import com.example.ui.theme.LocalSonoraArtistAlbumArtEnabled
import com.example.ui.theme.LocalSonoraReduceMotion
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.SonoraViolet
import kotlin.math.PI
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun GlassMiniPlayer(
    playbackState: PlaybackUiState,
    onExpand: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSkipNext: () -> Unit,
    modifier: Modifier = Modifier,
    compactMode: Boolean = false
) {
    val track = playbackState.currentTrack ?: return
    val glass = SonoraTheme.glassColors
    val showArt = LocalSonoraArtistAlbumArtEnabled.current
    val accent = if (track.sourcePlatform == "SPOTIFY") Color(0xFF1DB954) else SonoraCrimson
    val miniShape = if (glass.isLiquid) CircleShape else RoundedCornerShape(20.dp)
    val artShape = if (glass.isLiquid) CircleShape else RoundedCornerShape(10.dp)
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val progress = if (playbackState.durationMs > 0L) {
        (playbackState.positionMs.toFloat() / playbackState.durationMs.toFloat()).coerceIn(0f, 1f)
    } else 0f

    val artEffectModifier = when {
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU -> {
            Modifier.liquidConvexLensEffect(refractionScale = 18f)
        }
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.S -> {
            Modifier.blur(radius = 18.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
        }
        else -> Modifier
    }

    GlassSurface(
        shape = miniShape,
        tintAlpha = if (glass.isLiquid) 0.16f else 0.18f,
        borderHighlight = true,
        elevation = 10.dp,
        modifier = modifier
            .fillMaxWidth()
            .liquidPressScale(pressed, pressedScale = 0.975f)
            .shadow(16.dp, miniShape)
            .clip(miniShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onExpand
            )
            .testTag("mini_player")
    ) {
        Box(modifier = Modifier.fillMaxWidth()) {
            // Refractive glowing album-art color bleed inside the Liquid Glass pill
            if (glass.isLiquid && showArt && track.artworkUrl.isNotBlank()) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier
                        .matchParentSize()
                        .then(artEffectModifier)
                        .graphicsLayer {
                            alpha = if (glass.isDark) 0.30f else 0.20f
                            scaleX = 1.28f
                            scaleY = 1.28f
                        }
                )
            }

            Column(modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = if (compactMode) 8.dp else 12.dp,
                            end = if (compactMode) 4.dp else 8.dp,
                            top = if (compactMode) 7.dp else 8.dp,
                            bottom = if (compactMode) 7.dp else 8.dp
                        ),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        modifier = Modifier
                            .size(if (compactMode) 40.dp else 44.dp)
                            .clip(artShape)
                            .background(glass.chipFill)
                            .border(0.9.dp, glass.glassBorderBright.copy(alpha = 0.55f), artShape),
                        contentAlignment = Alignment.Center
                    ) {
                        if (showArt && track.artworkUrl.isNotBlank()) {
                            AsyncImage(
                                model = track.artworkUrl,
                                contentDescription = playbackState.activeTitle,
                                contentScale = ContentScale.Crop,
                                modifier = Modifier.fillMaxSize()
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Rounded.MusicNote,
                                contentDescription = playbackState.activeTitle,
                                tint = accent,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(if (compactMode) 10.dp else 12.dp))

                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (glass.isLiquid) playbackState.activeTitle.uppercase() else playbackState.activeTitle,
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = glass.textPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = playbackState.activeArtist,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    if (!compactMode) {
                        AnimatedEqualizerBars(
                            isPlaying = playbackState.isPlaying,
                            color = accent,
                            modifier = Modifier.padding(horizontal = 6.dp)
                        )
                    }

                    IconButton(
                        onClick = onTogglePlayPause,
                        enabled = !playbackState.isResolvingStream,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("mini_play_pause_button")
                    ) {
                        if (playbackState.isResolvingStream) {
                            CircularProgressIndicator(
                                modifier = Modifier.size(20.dp),
                                color = SonoraCrimson,
                                strokeWidth = 2.dp
                            )
                        } else {
                            AnimatedContent(
                                targetState = playbackState.isPlaying,
                                transitionSpec = {
                                    (fadeIn(tween(150)) + scaleIn(initialScale = 0.78f)) togetherWith
                                        (fadeOut(tween(120)) + scaleOut(targetScale = 0.78f))
                                },
                                label = "miniPlayPauseIcon"
                            ) { playing ->
                                Icon(
                                    imageVector = if (playing) Icons.Rounded.Pause else Icons.Rounded.PlayArrow,
                                    contentDescription = if (playing) "Pause" else "Play",
                                    tint = glass.textPrimary,
                                    modifier = Modifier.size(26.dp)
                                )
                            }
                        }
                    }

                    IconButton(
                        onClick = onSkipNext,
                        modifier = Modifier
                            .minimumInteractiveComponentSize()
                            .testTag("mini_next_button")
                    ) {
                        Icon(
                            imageVector = Icons.Rounded.SkipNext,
                            contentDescription = "Next track",
                            tint = glass.textPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }

                // Sleek inset hairline progress bar along bottom glass curve
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = if (glass.isLiquid) 24.dp else 0.dp)
                        .height(2.dp)
                        .clip(CircleShape)
                        .background(glass.divider)
                ) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(progress)
                            .height(2.dp)
                            .clip(CircleShape)
                            .background(if (glass.isLiquid) glass.textPrimary else SonoraCrimson)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NowPlayingFullScreen(
    playbackState: PlaybackUiState,
    isLiked: Boolean,
    settings: SonoraSettings = SonoraSettings(),
    lyricsState: LyricsUiState = LyricsUiState.Empty("Play a song to view timed lyrics."),
    onCollapse: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onSeekTo: (Long) -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit,
    onToggleShuffle: () -> Unit,
    onCycleRepeat: () -> Unit,
    onCycleSpeed: () -> Unit,
    onToggleLike: (ImportedTrack) -> Unit,
    onAddToPlaylistClick: (ImportedTrack) -> Unit,
    onOpenExternalUrl: (String) -> Unit,
    onToggleWordsInLatinLetters: (Boolean) -> Unit = {},
    onToggleSongVideo: (Boolean) -> Unit = {},
    onSelectCoverEffectMode: (CoverEffectMode) -> Unit = {},
    onBindVideoTextureView: (TextureView?) -> Unit = {},
    onRetryPlay: (ImportedTrack) -> Unit = {},
    onPlayQueuedTrack: (ImportedTrack) -> Unit = {},
    onMoveQueuedTrackUp: (String) -> Unit = {},
    onRemoveQueuedTrack: (String) -> Unit = {},
    onSetSleepTimerMinutes: (Int) -> Unit = {},
    onSetSleepTimerAfterSong: () -> Unit = {},
    onCancelSleepTimer: () -> Unit = {}
) {
    var showUpNextSheet by remember { mutableStateOf(false) }
    var showMoreOptionsSheet by remember { mutableStateOf(false) }
    var showLyricsStage by remember { mutableStateOf(false) }
    val reduceMotion = LocalSonoraReduceMotion.current
    val performHaptic = rememberSonoraHaptic()

    BackHandler {
        when {
            showMoreOptionsSheet -> showMoreOptionsSheet = false
            showUpNextSheet -> showUpNextSheet = false
            showLyricsStage -> showLyricsStage = false
            else -> onCollapse()
        }
    }

    val track = playbackState.currentTrack ?: return
    val glass = SonoraTheme.glassColors

    var isScrubbing by remember { mutableStateOf(false) }
    var scrubPos by remember { mutableFloatStateOf(0f) }

    val primaryColor = if (track.sourcePlatform == "SPOTIFY") Color(0xFF1DB954) else SonoraCrimson
    val secondaryColor = SonoraViolet

    val duration = playbackState.durationMs.coerceAtLeast(1L)
    val dialProgress = if (isScrubbing) {
        scrubPos
    } else {
        (playbackState.positionMs.toFloat() / duration.toFloat()).coerceIn(0f, 1f)
    }

    val queueCount = playbackState.queue.size.coerceAtLeast(1 + playbackState.upNextTracks.size)
    val queuePosition = (playbackState.currentQueueIndex + 1).coerceIn(1, queueCount)

    val artScale = if (reduceMotion) {
        1.0f
    } else {
        animateFloatAsState(
            targetValue = if (playbackState.isPlaying) 1.0f else 0.96f,
            animationSpec = spring(
                dampingRatio = Spring.DampingRatioMediumBouncy,
                stiffness = Spring.StiffnessLow
            ),
            label = "artworkScale"
        ).value
    }

    val artworkBackdropBlur = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        Modifier.blur(radius = 68.dp, edgeTreatment = BlurredEdgeTreatment.Rectangle)
    } else {
        Modifier
    }

    RealGlassBackdropContainer(
        primaryColor = primaryColor,
        secondaryColor = secondaryColor,
        includeEdgeFrost = false,
        modifier = Modifier.fillMaxSize(),
        backgroundOverlay = {
            Crossfade(
                targetState = if (settings.ambientLightEnabled) track.artworkUrl else "",
                animationSpec = tween(durationMillis = 650),
                label = "nowPlayingBackdropFade"
            ) { artUrl ->
                if (artUrl.isNotBlank() && settings.ambientLightEnabled) {
                    Box(modifier = Modifier.fillMaxSize()) {
                        AsyncImage(
                            model = artUrl,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .fillMaxSize()
                                .then(artworkBackdropBlur)
                                .graphicsLayer {
                                    alpha = if (glass.isDark) 0.44f else 0.28f
                                    scaleX = 1.18f
                                    scaleY = 1.18f
                                }
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(
                                    Brush.verticalGradient(
                                        colors = if (glass.isDark) {
                                            listOf(
                                                Color(0x88000000),
                                                Color(0x66000000),
                                                Color(0xEA000000)
                                            )
                                        } else {
                                            listOf(
                                                Color(0xA6F6F7FC),
                                                Color(0x9EF5F6FB),
                                                Color(0xDEEEF1FA)
                                            )
                                        }
                                    )
                                )
                        )
                    }
                } else if (!glass.isLiquid) {
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(if (glass.isDark) Color(0xFF000000) else glass.canvas)
                    )
                }
            }
        }
    ) {

        Column(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
                .padding(horizontal = 18.dp, vertical = 6.dp)
                .widthIn(max = 520.dp)
                .align(Alignment.Center),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            // Top Bar matching the editorial Now Playing screenshot
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularDeckIconButton(
                    icon = Icons.Rounded.KeyboardArrowDown,
                    contentDescription = "Collapse player",
                    onClick = onCollapse,
                    modifier = Modifier.testTag("now_playing_collapse")
                )

                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .width(26.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(glass.textTertiary.copy(alpha = 0.55f))
                    )
                    Text(
                        text = "NOW PLAYING",
                        style = MaterialTheme.typography.labelSmall,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 2.2.sp,
                        color = glass.textPrimary
                    )
                    Text(
                        text = "$queuePosition of $queueCount",
                        style = MaterialTheme.typography.labelMedium,
                        color = glass.textSecondary
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    val songVideoActive = settings.songVideoEnabled && !settings.dataSaverEnabled
                    CircularDeckIconButton(
                        icon = Icons.Rounded.Cast,
                        contentDescription = "Audio Output & Queue",
                        onClick = {
                            performHaptic()
                            showUpNextSheet = true
                        },
                        modifier = Modifier.testTag("now_playing_cast_button")
                    )
                    CircularDeckIconButton(
                        icon = Icons.Rounded.Movie,
                        contentDescription = if (songVideoActive) "Turn off Song Video" else "Turn on Song Video",
                        isActive = songVideoActive,
                        onClick = {
                            performHaptic()
                            onToggleSongVideo(!settings.songVideoEnabled)
                        },
                        modifier = Modifier.testTag("now_playing_video_toggle")
                    )
                }
            }

            // Editorial Poster Artwork with multi-column live synced lyrics print
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(horizontal = 10.dp, vertical = 10.dp),
                contentAlignment = Alignment.Center
            ) {
                EditorialPosterArtwork(
                    track = track,
                    queuePosition = queuePosition,
                    durationMs = duration,
                    positionMs = playbackState.positionMs,
                    lyricsState = if (settings.timedLyricsEnabled) lyricsState else LyricsUiState.Disabled,
                    sourceLabel = playbackState.streamSourceLabel ?: if (track.sourcePlatform == "YOUTUBE") "YOUTUBE MUSIC" else track.sourcePlatform,
                    artScale = artScale,
                    coverEffectMode = settings.coverEffectMode,
                    wordsOnCoverEnabled = settings.wordsOnCoverEnabled,
                    songVideoActive = settings.songVideoEnabled && !settings.dataSaverEnabled,
                    hasVideoAvailable = playbackState.hasVideoAvailable,
                    isVideoRendered = playbackState.isVideoRendered,
                    videoWidth = playbackState.videoWidth,
                    videoHeight = playbackState.videoHeight,
                    onBindVideoTextureView = onBindVideoTextureView,
                    onClick = {
                        performHaptic()
                        showLyricsStage = true
                    }
                )
            }

            // Playback error or YouTube Music fallback notice
            val notice = playbackState.playbackNotice
            if (notice != null && !playbackState.isResolvingStream) {
                val isPlayingFallback = playbackState.isPlaying
                GlassSurface(
                    shape = RoundedCornerShape(14.dp),
                    tintAlpha = if (isPlayingFallback) 0.14f else 0.22f,
                    borderHighlight = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 6.dp)
                        .testTag(
                            if (isPlayingFallback) "now_playing_fallback_banner"
                            else "now_playing_error_banner"
                        )
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = notice,
                            style = MaterialTheme.typography.bodySmall,
                            color = glass.textPrimary,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Retry",
                            style = MaterialTheme.typography.labelLarge,
                            color = SonoraCrimson,
                            modifier = Modifier
                                .clip(CircleShape)
                                .clickable { onRetryPlay(track) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Centered Uppercase Track Metadata & Audio Stream Telemetry
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 2.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                Text(
                    text = playbackState.activeTitle.uppercase(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.6.sp,
                    color = glass.textPrimary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = playbackState.activeArtist,
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    textAlign = TextAlign.Center,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                val qualityText = buildString {
                    val baseLabel = playbackState.streamSourceLabel
                        ?: if (track.sourcePlatform == "YOUTUBE") "YOUTUBE MUSIC" else track.sourcePlatform
                    append(baseLabel.uppercase())
                    if (playbackState.playbackSpeed != 1.0f) {
                        append("  •  ${playbackState.playbackSpeed}X")
                    }
                    if (settings.dataSaverEnabled) {
                        append("  •  SAVER")
                    }
                }
                Text(
                    text = qualityText,
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = SonoraTheme.fonts.mono,
                        letterSpacing = 1.5.sp
                    ),
                    color = glass.textTertiary,
                    textAlign = TextAlign.Center,
                    maxLines = 1
                )

                if (playbackState.sleepTimerMode != SleepTimerMode.OFF) {
                    val sleepBadgeText = when (playbackState.sleepTimerMode) {
                        SleepTimerMode.AFTER_SONG -> "SLEEP TIMER • AFTER THIS SONG"
                        SleepTimerMode.DURATION -> "SLEEP IN ${formatDuration(playbackState.sleepTimerRemainingMs)}"
                        SleepTimerMode.OFF -> ""
                    }
                    Surface(
                        shape = CircleShape,
                        color = SonoraCrimson.copy(alpha = 0.22f),
                        modifier = Modifier
                            .padding(top = 4.dp)
                            .clip(CircleShape)
                            .clickable { showMoreOptionsSheet = true }
                            .testTag("now_playing_sleep_badge")
                    ) {
                        Text(
                            text = sleepBadgeText,
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = SonoraTheme.fonts.body,
                                letterSpacing = 1.1.sp,
                                fontSize = 10.sp
                            ),
                            color = glass.textPrimary,
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            // Wake Seek Bar synced cleanly with the rotating chronometer dial
            WakeSeekSlider(
                progress = dialProgress,
                reduceMotion = reduceMotion,
                onScrubChange = { progress ->
                    isScrubbing = true
                    scrubPos = progress
                },
                onScrubFinished = {
                    performHaptic()
                    onSeekTo((scrubPos * duration).toLong())
                    isScrubbing = false
                }
            )

            // Curved 7-Segment Wedge Transport Fan + Rotating Tick-Mark Precision Dial Deck
            RadialTransportDialDeck(
                playbackState = playbackState,
                isLiked = isLiked,
                showLyricsStage = showLyricsStage,
                dialProgress = dialProgress,
                isScrubbing = isScrubbing,
                durationMs = duration,
                onScrubChange = { progress ->
                    isScrubbing = true
                    scrubPos = progress
                },
                onScrubFinished = {
                    performHaptic()
                    onSeekTo((scrubPos * duration).toLong())
                    isScrubbing = false
                },
                onToggleShuffle = {
                    performHaptic()
                    onToggleShuffle()
                },
                onToggleLike = {
                    performHaptic()
                    onToggleLike(track)
                },
                onToggleLyrics = {
                    performHaptic()
                    showLyricsStage = !showLyricsStage
                },
                onTogglePlayPause = {
                    performHaptic()
                    onTogglePlayPause()
                },
                onOpenUpNext = {
                    performHaptic()
                    showUpNextSheet = true
                },
                onCycleRepeat = {
                    performHaptic()
                    onCycleRepeat()
                },
                onOpenMore = {
                    performHaptic()
                    showMoreOptionsSheet = true
                },
                onSkipPrevious = {
                    performHaptic()
                    onSkipPrevious()
                },
                onSkipNext = {
                    performHaptic()
                    onSkipNext()
                }
            )
        }

        // True Full-Screen Verse Lyrics Stage overlay
        AnimatedVisibility(
            visible = showLyricsStage,
            enter = fadeIn(tween(260)) + scaleIn(
                initialScale = 0.94f,
                animationSpec = spring(dampingRatio = 0.88f, stiffness = Spring.StiffnessMediumLow)
            ),
            exit = fadeOut(tween(220)) + scaleOut(
                targetScale = 0.96f,
                animationSpec = tween(220)
            ),
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Transparent)
                .safeDrawingPadding()
        ) {
            TimedLyricsView(
                lyricsState = if (settings.timedLyricsEnabled) lyricsState else LyricsUiState.Disabled,
                positionMs = playbackState.positionMs,
                isPlaying = playbackState.isPlaying,
                playbackSpeed = playbackState.playbackSpeed,
                onSeekTo = { posMs ->
                    performHaptic()
                    onSeekTo(posMs)
                },
                wordsInLatinLetters = settings.wordsInLatinLetters,
                onToggleLatinLetters = onToggleWordsInLatinLetters,
                trackTitle = track.title,
                isFullScreenStage = true,
                onCollapseStage = { showLyricsStage = false },
                modifier = Modifier.fillMaxSize()
            )
        }
    }

    if (showUpNextSheet) {
        UpNextQueueSheet(
            playbackState = playbackState,
            onDismiss = { showUpNextSheet = false },
            onSelectQueuedTrack = { selected ->
                onPlayQueuedTrack(selected)
                showUpNextSheet = false
            },
            onMoveUp = onMoveQueuedTrackUp,
            onRemove = onRemoveQueuedTrack
        )
    }

    if (showMoreOptionsSheet) {
        NowPlayingMoreSheet(
            track = track,
            playbackSpeed = playbackState.playbackSpeed,
            coverEffectMode = settings.coverEffectMode,
            sleepTimerMode = playbackState.sleepTimerMode,
            sleepTimerRemainingMs = playbackState.sleepTimerRemainingMs,
            onDismiss = { showMoreOptionsSheet = false },
            onCycleSpeed = onCycleSpeed,
            onAddToPlaylist = {
                showMoreOptionsSheet = false
                onAddToPlaylistClick(track)
            },
            onSelectCoverEffectMode = onSelectCoverEffectMode,
            onSetSleepTimerMinutes = onSetSleepTimerMinutes,
            onSetSleepTimerAfterSong = onSetSleepTimerAfterSong,
            onCancelSleepTimer = onCancelSleepTimer,
            onOpenExternal = {
                showMoreOptionsSheet = false
                onOpenExternalUrl(track.externalUrl)
            }
        )
    }
}

@Composable
private fun CircularDeckIconButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    contentDescription: String,
    isActive: Boolean = false,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    GlassSurface(
        shape = CircleShape,
        tintAlpha = if (isActive) 0.24f else 0.14f,
        borderHighlight = true,
        elevation = 8.dp,
        modifier = modifier
            .size(44.dp)
            .liquidPressScale(pressed, pressedScale = 0.90f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current,
                onClick = onClick
            )
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            Icon(
                imageVector = icon,
                contentDescription = contentDescription,
                tint = if (isActive) SonoraCrimson else glass.textPrimary,
                modifier = Modifier.size(20.dp)
            )
        }
    }
}

@Composable
private fun EditorialPosterArtwork(
    track: ImportedTrack,
    queuePosition: Int,
    durationMs: Long,
    positionMs: Long,
    lyricsState: LyricsUiState,
    sourceLabel: String,
    artScale: Float,
    coverEffectMode: CoverEffectMode,
    wordsOnCoverEnabled: Boolean,
    songVideoActive: Boolean,
    hasVideoAvailable: Boolean,
    isVideoRendered: Boolean,
    videoWidth: Int,
    videoHeight: Int,
    onBindVideoTextureView: (TextureView?) -> Unit,
    onClick: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    val shape = RoundedCornerShape(22.dp)
    val showLiveVideo = songVideoActive && hasVideoAvailable

    val coverAlpha by animateFloatAsState(
        targetValue = if (showLiveVideo && isVideoRendered) 0f else 1f,
        animationSpec = tween(durationMillis = 320),
        label = "videoCoverCrossfade"
    )

    val printColorFilter: ColorFilter? = remember(coverEffectMode) {
        when (coverEffectMode) {
            CoverEffectMode.ORIGINAL -> null
            CoverEffectMode.MONO,
            CoverEffectMode.HALFTONE,
            CoverEffectMode.DITHER -> ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
            CoverEffectMode.ASCII -> ColorFilter.colorMatrix(
                ColorMatrix(
                    floatArrayOf(
                        0.213f * 1.18f, 0.715f * 1.18f, 0.072f * 1.18f, 0f, -20f,
                        0.213f * 1.18f, 0.715f * 1.18f, 0.072f * 1.18f, 0f, -20f,
                        0.213f * 1.18f, 0.715f * 1.18f, 0.072f * 1.18f, 0f, -20f,
                        0f, 0f, 0f, 1f, 0f
                    )
                )
            )
        }
    }

    Box(
        modifier = Modifier
            .sizeIn(maxWidth = 340.dp, maxHeight = 355.dp)
            .aspectRatio(0.95f)
            .graphicsLayer {
                scaleX = artScale
                scaleY = artScale
            }
            .shadow(28.dp, shape)
            .clip(shape)
            .background(glass.chipFill)
            .border(1.dp, glass.glassBorderSoft, shape)
            .clickable(onClick = onClick)
            .testTag("now_playing_poster_art")
    ) {
        if (showLiveVideo) {
            DisposableEffect(Unit) {
                onDispose { onBindVideoTextureView(null) }
            }
            AndroidView(
                factory = { ctx ->
                    TextureView(ctx).apply {
                        isOpaque = false
                        addOnLayoutChangeListener { view, _, _, _, _, _, _, _, _ ->
                            val tv = view as? TextureView ?: return@addOnLayoutChangeListener
                            applyCenterCropVideoTransform(tv, videoWidth, videoHeight)
                        }
                        onBindVideoTextureView(this)
                    }
                },
                update = { tv ->
                    applyCenterCropVideoTransform(tv, videoWidth, videoHeight)
                    onBindVideoTextureView(tv)
                },
                modifier = Modifier
                    .fillMaxSize()
                    .testTag("now_playing_video_surface")
            )
        }

        if (coverAlpha > 0.01f) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = coverAlpha }
            ) {
                AsyncImage(
                    model = track.artworkUrl,
                    contentDescription = track.title,
                    contentScale = ContentScale.Crop,
                    colorFilter = printColorFilter,
                    modifier = Modifier.fillMaxSize()
                )

                when (coverEffectMode) {
                    CoverEffectMode.HALFTONE -> {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val spacing = 7.dp.toPx()
                            val radius = 1.75.dp.toPx()
                            var y = 0f
                            var row = 0
                            while (y < size.height) {
                                val xOffset = if (row % 2 == 0) 0f else spacing * 0.5f
                                var x = xOffset
                                while (x < size.width) {
                                    drawCircle(
                                        color = Color(0x52000000),
                                        radius = radius,
                                        center = Offset(x, y)
                                    )
                                    x += spacing
                                }
                                y += spacing * 0.88f
                                row++
                            }
                        }
                    }
                    CoverEffectMode.DITHER -> {
                        Canvas(modifier = Modifier.fillMaxSize()) {
                            val step = 4.dp.toPx()
                            val bayer = intArrayOf(0, 8, 2, 10, 12, 4, 14, 6, 3, 11, 1, 9, 15, 7, 13, 5)
                            var row = 0
                            var y = 0f
                            while (y < size.height) {
                                var col = 0
                                var x = 0f
                                while (x < size.width) {
                                    val threshold = bayer[(row % 4) * 4 + (col % 4)]
                                    if (threshold >= 8) {
                                        drawRect(
                                            color = if (threshold % 2 == 0) Color(0x58000000) else Color(0x28FFFFFF),
                                            topLeft = Offset(x, y),
                                            size = Size(step * 0.65f, step * 0.65f)
                                        )
                                    }
                                    x += step
                                    col++
                                }
                                y += step
                                row++
                            }
                        }
                    }
                    CoverEffectMode.ASCII -> {
                        val asciiRow = remember {
                            "@#%*+=:-.  .:-=+*#%@  ::++**##%%@@**==--::"
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxSize()
                                .background(Color(0x5A050507))
                                .padding(horizontal = 4.dp, vertical = 2.dp),
                            verticalArrangement = Arrangement.SpaceEvenly
                        ) {
                            repeat(18) { rowIdx ->
                                val shifted = asciiRow.drop((rowIdx * 3) % asciiRow.length) +
                                    asciiRow.take((rowIdx * 3) % asciiRow.length)
                                Text(
                                    text = shifted,
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = SonoraTheme.fonts.mono,
                                        fontSize = 8.5.sp,
                                        lineHeight = 10.sp,
                                        letterSpacing = 1.6.sp
                                    ),
                                    color = Color.White.copy(alpha = 0.48f),
                                    maxLines = 1,
                                    softWrap = false,
                                    overflow = TextOverflow.Clip
                                )
                            }
                        }
                    }
                    else -> Unit
                }
            }
        }

        if (wordsOnCoverEnabled) {
            // Subtle top editorial masthead
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.TopCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color(0x88000000), Color.Transparent)
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (showLiveVideo) "SONORA • VIDEO" else "SONORA",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = SonoraTheme.fonts.mono,
                        letterSpacing = 1.4.sp
                    ),
                    color = Color.White.copy(alpha = 0.85f)
                )
                Text(
                    text = "N° %02d".format(queuePosition),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = SonoraTheme.fonts.mono,
                        letterSpacing = 1.2.sp
                    ),
                    color = Color.White.copy(alpha = 0.85f)
                )
                Text(
                    text = if (coverEffectMode != CoverEffectMode.ORIGINAL) {
                        coverEffectMode.label
                    } else {
                        sourceLabel.uppercase().take(16)
                    },
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = SonoraTheme.fonts.mono,
                        letterSpacing = 1.2.sp
                    ),
                    color = Color.White.copy(alpha = 0.85f)
                )
            }

            // Subtle multi-column live verse excerpt overlay
            val loadedLines = (lyricsState as? LyricsUiState.Loaded)?.document?.lines.orEmpty()
            if (loadedLines.isNotEmpty()) {
                val activeLineIdx = remember(loadedLines, positionMs) {
                    com.example.ui.components.activeLineIndex(loadedLines, positionMs).coerceAtLeast(0)
                }
                val cols = remember(loadedLines, activeLineIdx) {
                    val startIdx = (activeLineIdx - 2).coerceAtLeast(0)
                    val snippet = loadedLines.drop(startIdx).take(9)
                    List(3) { c ->
                        snippet.drop(c * 3).take(3)
                    }
                }
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .align(Alignment.BottomCenter)
                        .padding(start = 14.dp, end = 14.dp, bottom = 36.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    cols.forEach { colLines ->
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            colLines.forEach { line ->
                                val isActive = loadedLines.getOrNull(activeLineIdx) == line
                                Text(
                                    text = line.text.uppercase(),
                                    style = MaterialTheme.typography.labelSmall.copy(
                                        fontFamily = SonoraTheme.fonts.mono,
                                        fontSize = 7.5.sp,
                                        lineHeight = 9.5.sp,
                                        fontWeight = if (isActive) FontWeight.Bold else FontWeight.Medium
                                    ),
                                    color = Color.White.copy(alpha = if (isActive) 0.96f else 0.72f),
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }

            // Subtle bottom editorial poster caption strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .align(Alignment.BottomCenter)
                    .background(
                        Brush.verticalGradient(
                            listOf(Color.Transparent, Color(0x9E000000))
                        )
                    )
                    .padding(horizontal = 14.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = track.title.uppercase(),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = SonoraTheme.fonts.mono,
                        letterSpacing = 0.9.sp
                    ),
                    color = Color.White.copy(alpha = 0.88f),
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = formatDuration(durationMs),
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = SonoraTheme.fonts.mono
                    ),
                    color = Color.White.copy(alpha = 0.85f)
                )
            }
        }
    }
}

@Composable
private fun WakeSeekSlider(
    progress: Float,
    reduceMotion: Boolean,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    var touchFraction by remember { mutableFloatStateOf(-1f) }
    val activePoint = if (touchFraction in 0f..1f) touchFraction else progress.coerceIn(0f, 1f)
    val isInteracting = touchFraction in 0f..1f
    val wakeStrength by animateFloatAsState(
        targetValue = if (isInteracting) 1f else 0.35f,
        animationSpec = if (reduceMotion) tween(0) else spring(
            dampingRatio = 0.78f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "wakeSeekHeight"
    )

    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp, vertical = 4.dp)
            .height(26.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset ->
                    val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    touchFraction = -1f
                    onScrubChange(frac)
                    onScrubFinished()
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { offset ->
                        val frac = (offset.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                        touchFraction = frac
                        onScrubChange(frac)
                    },
                    onDragEnd = {
                        touchFraction = -1f
                        onScrubFinished()
                    },
                    onDragCancel = {
                        touchFraction = -1f
                        onScrubFinished()
                    }
                ) { change, _ ->
                    change.consume()
                    val frac = (change.position.x / size.width.toFloat().coerceAtLeast(1f)).coerceIn(0f, 1f)
                    touchFraction = frac
                    onScrubChange(frac)
                }
            }
            .testTag("now_playing_wake_slider")
    ) {
        val barCount = 48
        val step = size.width / barCount.toFloat()
        val barWidth = (step * 0.42f).coerceAtLeast(1.8.dp.toPx())
        val baseH = 6.dp.toPx()
        val extraH = 14.dp.toPx() * wakeStrength
        val cy = size.height * 0.5f

        for (i in 0 until barCount) {
            val f = (i.toFloat() + 0.5f) / barCount.toFloat()
            val dist = kotlin.math.abs(f - activePoint)
            val wakeFactor = kotlin.math.exp(-(dist * dist) / 0.008f)
            val barH = baseH + extraH * wakeFactor
            val isPassed = f <= progress
            val x = i * step + (step - barWidth) * 0.5f
            drawLine(
                color = when {
                    isInteracting && dist < 0.03f -> SonoraCrimson
                    isPassed -> glass.textPrimary.copy(alpha = 0.90f)
                    else -> glass.textTertiary.copy(alpha = 0.36f)
                },
                start = Offset(x + barWidth * 0.5f, cy - barH * 0.5f),
                end = Offset(x + barWidth * 0.5f, cy + barH * 0.5f),
                strokeWidth = barWidth,
                cap = StrokeCap.Round
            )
        }
    }
}

private fun applyCenterCropVideoTransform(
    textureView: TextureView,
    videoWidth: Int,
    videoHeight: Int
) {
    val viewWidth = textureView.width.toFloat()
    val viewHeight = textureView.height.toFloat()
    if (viewWidth <= 0f || viewHeight <= 0f || videoWidth <= 0 || videoHeight <= 0) return
    val videoRatio = videoWidth.toFloat() / videoHeight.toFloat()
    val viewRatio = viewWidth / viewHeight
    val scaleX: Float
    val scaleY: Float
    if (videoRatio > viewRatio) {
        scaleX = videoRatio / viewRatio
        scaleY = 1f
    } else {
        scaleX = 1f
        scaleY = viewRatio / videoRatio
    }
    val matrix = Matrix()
    matrix.setScale(scaleX, scaleY, viewWidth * 0.5f, viewHeight * 0.5f)
    textureView.setTransform(matrix)
}

@Composable
private fun RadialTransportDialDeck(
    playbackState: PlaybackUiState,
    isLiked: Boolean,
    showLyricsStage: Boolean,
    dialProgress: Float,
    isScrubbing: Boolean,
    durationMs: Long,
    onScrubChange: (Float) -> Unit,
    onScrubFinished: () -> Unit,
    onToggleShuffle: () -> Unit,
    onToggleLike: () -> Unit,
    onToggleLyrics: () -> Unit,
    onTogglePlayPause: () -> Unit,
    onOpenUpNext: () -> Unit,
    onCycleRepeat: () -> Unit,
    onOpenMore: () -> Unit,
    onSkipPrevious: () -> Unit,
    onSkipNext: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    val density = LocalDensity.current

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxWidth()
            .height(232.dp)
            .testTag("now_playing_slider")
    ) {
        val wPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val hPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        // Concentric dial center anchored slightly below the deck bottom so arcs hug the lower frame cleanly
        val pivot = Offset(wPx * 0.5f, hPx * 1.16f)
        val baseRadius = (minOf(wPx * 0.62f, hPx * 1.12f)).coerceAtLeast(160f)

        val wedgeInnerR = baseRadius * 0.72f
        val wedgeOuterR = baseRadius * 0.96f
        val centerWedgeOuterR = baseRadius * 1.00f
        val tickOuterR = wedgeInnerR - with(density) { 10.dp.toPx() }
        val tickInnerMajorR = tickOuterR - with(density) { 12.dp.toPx() }
        val tickInnerMinorR = tickOuterR - with(density) { 6.5.dp.toPx() }

        val sectorCount = 7
        val fanStartDeg = -149.5f
        val fanEndDeg = -30.5f
        val totalSpanDeg = fanEndDeg - fanStartDeg
        val gapDeg = 1.4f
        val sectorDeg = (totalSpanDeg - gapDeg * (sectorCount - 1)) / sectorCount

        val dialStartDeg = -163f
        val dialEndDeg = -17f
        val dialSpanDeg = dialEndDeg - dialStartDeg

        fun angleProgressFromOffset(pos: Offset): Float {
            val dx = pos.x - pivot.x
            val dy = pos.y - pivot.y
            val deg = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
            return ((deg - dialStartDeg) / dialSpanDeg).coerceIn(0f, 1f)
        }

        // Draw curved 7-segment wedge fan + concentric precision tick dial
        Canvas(
            modifier = Modifier
                .fillMaxSize()
                .pointerInput(Unit) {
                    detectTapGestures { offset ->
                        val dist = kotlin.math.hypot(offset.x - pivot.x, offset.y - pivot.y)
                        if (dist in (tickInnerMajorR - 36f)..(tickOuterR + 18f)) {
                            onScrubChange(angleProgressFromOffset(offset))
                            onScrubFinished()
                        }
                    }
                }
                .pointerInput(Unit) {
                    detectDragGestures(
                        onDragEnd = { onScrubFinished() },
                        onDragCancel = { onScrubFinished() }
                    ) { change, _ ->
                        change.consume()
                        onScrubChange(angleProgressFromOffset(change.position))
                    }
                }
        ) {
            val strokeColor = glass.glassBorderSoft
            val centerHighlightFill = if (glass.isDark) Color(0x36FFFFFF) else Color(0x440F172A)
            val sectorGlassFill = if (glass.isDark) Color(0x20181822) else Color(0xCCFFFFFF)

            // 1. 7-Wedge Fan Geometry
            for (idx in 0 until sectorCount) {
                val startA = fanStartDeg + idx * (sectorDeg + gapDeg)
                val endA = startA + sectorDeg
                val isCenterPlay = idx == 3
                val outerR = if (isCenterPlay) centerWedgeOuterR else wedgeOuterR
                val innerR = wedgeInnerR

                val wedgePath = Path().apply {
                    val outerRect = Rect(
                        pivot.x - outerR,
                        pivot.y - outerR,
                        pivot.x + outerR,
                        pivot.y + outerR
                    )
                    val innerRect = Rect(
                        pivot.x - innerR,
                        pivot.y - innerR,
                        pivot.x + innerR,
                        pivot.y + innerR
                    )
                    arcTo(outerRect, startA, sectorDeg, true)
                    arcTo(innerRect, endA, -sectorDeg, false)
                    close()
                }
                val isLit = (idx == 0 && playbackState.shuffleEnabled) ||
                    (idx == 1 && isLiked) ||
                    (idx == 2 && showLyricsStage) ||
                    (idx == 5 && playbackState.repeatMode != Player.REPEAT_MODE_OFF)

                drawPath(
                    path = wedgePath,
                    color = when {
                        isCenterPlay -> centerHighlightFill
                        isLit -> SonoraCrimson.copy(alpha = 0.24f)
                        else -> sectorGlassFill
                    }
                )
                drawPath(
                    path = wedgePath,
                    color = if (isCenterPlay || isLit) glass.glassBorderBright else strokeColor,
                    style = Stroke(width = 1.dp.toPx())
                )
            }

            // 2. Tick-Mark Chronometer Ring
            val tickCount = 66
            val litTickIndex = (dialProgress * tickCount).roundToInt()
            for (t in 0..tickCount) {
                val frac = t.toFloat() / tickCount.toFloat()
                val angleDeg = dialStartDeg + frac * dialSpanDeg
                val rad = angleDeg * (PI.toFloat() / 180f)
                val isMajor = t % 5 == 0
                val innerR = if (isMajor) tickInnerMajorR else tickInnerMinorR
                val startPt = Offset(pivot.x + cos(rad) * innerR, pivot.y + sin(rad) * innerR)
                val endPt = Offset(pivot.x + cos(rad) * tickOuterR, pivot.y + sin(rad) * tickOuterR)

                val isPassed = t <= litTickIndex
                drawLine(
                    color = when {
                        isPassed -> glass.textPrimary.copy(alpha = if (isMajor) 0.96f else 0.72f)
                        isMajor -> glass.textTertiary.copy(alpha = 0.55f)
                        else -> glass.textTertiary.copy(alpha = 0.30f)
                    },
                    start = startPt,
                    end = endPt,
                    strokeWidth = if (isMajor) 1.7.dp.toPx() else 1.dp.toPx(),
                    cap = StrokeCap.Round
                )
            }

            // 3. Glowing crimson/red needle & indicator dot at current playback angle
            val needleAngleDeg = dialStartDeg + dialProgress.coerceIn(0f, 1f) * dialSpanDeg
            val needleRad = needleAngleDeg * (PI.toFloat() / 180f)
            val needleStart = Offset(
                pivot.x + cos(needleRad) * (tickInnerMajorR - 14.dp.toPx()),
                pivot.y + sin(needleRad) * (tickInnerMajorR - 14.dp.toPx())
            )
            val needleEnd = Offset(
                pivot.x + cos(needleRad) * (tickOuterR + 4.dp.toPx()),
                pivot.y + sin(needleRad) * (tickOuterR + 4.dp.toPx())
            )
            drawLine(
                color = SonoraCrimson,
                start = needleStart,
                end = needleEnd,
                strokeWidth = 2.4.dp.toPx(),
                cap = StrokeCap.Round
            )
            drawCircle(
                color = SonoraCrimson,
                radius = 4.dp.toPx(),
                center = needleStart
            )
        }

        // Overlay accessible clickable wedge icons positioned exactly at each wedge centroid
        val repeatIcon = if (playbackState.repeatMode == Player.REPEAT_MODE_ONE) {
            Icons.Rounded.RepeatOne
        } else {
            Icons.Rounded.Repeat
        }
        val playIcon = if (playbackState.isPlaying) Icons.Rounded.Pause else Icons.Rounded.PlayArrow

        val sectorDefinitions = listOf(
            Triple(Icons.Rounded.Shuffle, "Shuffle", "now_playing_shuffle_button") to onToggleShuffle,
            Triple(
                if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                "Favorite",
                "now_playing_like_button"
            ) to onToggleLike,
            Triple(Icons.Rounded.FormatQuote, "Toggle Timed Lyrics", "now_playing_lyrics_button") to onToggleLyrics,
            Triple(playIcon, if (playbackState.isPlaying) "Pause" else "Play", "now_playing_play_pause") to onTogglePlayPause,
            Triple(Icons.AutoMirrored.Rounded.QueueMusic, "Up Next", "now_playing_up_next_button") to onOpenUpNext,
            Triple(repeatIcon, "Repeat", "now_playing_repeat_button") to onCycleRepeat,
            Triple(Icons.Rounded.MoreHoriz, "More options", "now_playing_more_button") to onOpenMore
        )

        val btnHalfPx = with(density) { 23.dp.toPx() }
        sectorDefinitions.forEachIndexed { idx, (meta, action) ->
            val (icon, contentDesc, tag) = meta
            val midAngleDeg = fanStartDeg + idx * (sectorDeg + gapDeg) + sectorDeg * 0.5f
            val rad = midAngleDeg * (PI.toFloat() / 180f)
            val outerR = if (idx == 3) centerWedgeOuterR else wedgeOuterR
            val midR = (wedgeInnerR + outerR) * 0.5f
            val cx = pivot.x + cos(rad) * midR
            val cy = pivot.y + sin(rad) * midR

            val tint = when (idx) {
                0 -> if (playbackState.shuffleEnabled) SonoraCrimson else glass.textPrimary
                1 -> if (isLiked) SonoraCrimson else glass.textPrimary
                2 -> if (showLyricsStage) SonoraCrimson else glass.textPrimary
                5 -> if (playbackState.repeatMode != Player.REPEAT_MODE_OFF) SonoraCrimson else glass.textPrimary
                else -> glass.textPrimary
            }

            Box(
                modifier = Modifier
                    .offset {
                        IntOffset(
                            x = (cx - btnHalfPx).roundToInt(),
                            y = (cy - btnHalfPx).roundToInt()
                        )
                    }
                    .size(46.dp)
                    .clip(CircleShape)
                    .clickable(
                        enabled = !(idx == 3 && playbackState.isResolvingStream),
                        onClick = action
                    )
                    .testTag(tag),
                contentAlignment = Alignment.Center
            ) {
                if (idx == 3 && playbackState.isResolvingStream) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = SonoraCrimson,
                        strokeWidth = 2.2.dp
                    )
                } else {
                    Icon(
                        imageVector = icon,
                        contentDescription = contentDesc,
                        tint = tint,
                        modifier = Modifier.size(if (idx == 3) 26.dp else 20.dp)
                    )
                }
            }
        }

        // Bottom Core: Circular Prev + Tabular Elapsed/Remaining Time + Circular Next
        val displayPos = if (isScrubbing) (dialProgress * durationMs).toLong() else playbackState.positionMs
        val remainingMs = (durationMs - displayPos).coerceAtLeast(0L)

        Row(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(bottom = 14.dp)
                .widthIn(max = 260.dp)
                .fillMaxWidth(0.70f),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            CircularDeckIconButton(
                icon = Icons.Rounded.SkipPrevious,
                contentDescription = "Previous",
                onClick = onSkipPrevious,
                modifier = Modifier.testTag("now_playing_previous")
            )

            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(
                    text = formatDuration(displayPos),
                    style = MaterialTheme.typography.titleLarge.copy(
                        fontFamily = SonoraTheme.fonts.mono,
                        fontWeight = FontWeight.Bold,
                        fontSize = 19.sp
                    ),
                    color = glass.textPrimary
                )
                Text(
                    text = "-${formatDuration(remainingMs)}",
                    style = MaterialTheme.typography.labelMedium.copy(
                        fontFamily = SonoraTheme.fonts.mono,
                        fontSize = 11.sp
                    ),
                    color = glass.textTertiary
                )
            }

            CircularDeckIconButton(
                icon = Icons.Rounded.SkipNext,
                contentDescription = "Next",
                onClick = onSkipNext,
                modifier = Modifier.testTag("now_playing_next")
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun NowPlayingMoreSheet(
    track: ImportedTrack,
    playbackSpeed: Float,
    coverEffectMode: CoverEffectMode,
    sleepTimerMode: SleepTimerMode,
    sleepTimerRemainingMs: Long,
    onDismiss: () -> Unit,
    onCycleSpeed: () -> Unit,
    onAddToPlaylist: () -> Unit,
    onSelectCoverEffectMode: (CoverEffectMode) -> Unit,
    onSetSleepTimerMinutes: (Int) -> Unit,
    onSetSleepTimerAfterSong: () -> Unit,
    onCancelSleepTimer: () -> Unit,
    onOpenExternal: () -> Unit
) {
    val glass = SonoraTheme.glassColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var customMinutes by remember { mutableFloatStateOf(30f) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (glass.isLiquid) glass.elevated.copy(alpha = 0.94f) else glass.elevated,
        contentColor = glass.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 26.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            Text(
                text = track.title,
                style = MaterialTheme.typography.titleLarge,
                color = glass.textPrimary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "THE COVER",
                    style = MaterialTheme.typography.labelMedium,
                    letterSpacing = 1.2.sp,
                    color = glass.textSecondary
                )
                LiquidSegmentedControl(
                    options = CoverEffectMode.entries,
                    selected = coverEffectMode,
                    labelOf = { it.label },
                    onSelect = onSelectCoverEffectMode,
                    itemTestTagPrefix = "sheet_cover_effect",
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Sleep Timer ("LISTENING")
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                tintAlpha = 0.12f,
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Rounded.Bedtime, contentDescription = null, tint = SonoraCrimson)
                            Text(
                                text = "LISTENING • SLEEP TIMER",
                                style = MaterialTheme.typography.labelMedium.copy(
                                    fontFamily = SonoraTheme.fonts.body,
                                    letterSpacing = 1.1.sp
                                ),
                                color = glass.textPrimary
                            )
                        }
                        if (sleepTimerMode != SleepTimerMode.OFF) {
                            Text(
                                text = if (sleepTimerMode == SleepTimerMode.AFTER_SONG) {
                                    "After song"
                                } else {
                                    formatDuration(sleepTimerRemainingMs)
                                },
                                style = MaterialTheme.typography.labelLarge.copy(fontFamily = SonoraTheme.fonts.mono),
                                color = SonoraCrimson
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        listOf(15 to "15m", 30 to "30m", 45 to "45m", 60 to "1h").forEach { (mins, label) ->
                            LiquidPillButton(
                                text = label,
                                onClick = { onSetSleepTimerMinutes(mins) },
                                modifier = Modifier
                                    .weight(1f)
                                    .testTag("sleep_preset_${mins}m")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        LiquidPillButton(
                            text = "AFTER THIS SONG",
                            onClick = onSetSleepTimerAfterSong,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("sleep_after_song_button")
                        )
                        if (sleepTimerMode != SleepTimerMode.OFF) {
                            LiquidPillButton(
                                text = "TURN OFF TIMER",
                                onClick = onCancelSleepTimer,
                                modifier = Modifier.testTag("sleep_cancel_button")
                            )
                        }
                    }

                    Column {
                        val sliderMins = customMinutes.roundToInt()
                        val sliderLabel = if (sliderMins >= 60) {
                            "${sliderMins / 60}h ${sliderMins % 60}m"
                        } else {
                            "${sliderMins}m"
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = "Custom duration: $sliderLabel",
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary
                            )
                            Text(
                                text = "SET",
                                style = MaterialTheme.typography.labelLarge,
                                color = SonoraCrimson,
                                modifier = Modifier
                                    .clip(CircleShape)
                                    .clickable { onSetSleepTimerMinutes(sliderMins) }
                                    .padding(horizontal = 10.dp, vertical = 4.dp)
                                    .testTag("sleep_custom_set_button")
                            )
                        }
                        Slider(
                            value = customMinutes,
                            onValueChange = { customMinutes = it },
                            valueRange = 5f..720f,
                            colors = SliderDefaults.colors(
                                thumbColor = SonoraCrimson,
                                activeTrackColor = SonoraCrimson
                            )
                        )
                    }
                }
            }

            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                tintAlpha = 0.12f,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onCycleSpeed)
                    .testTag("now_playing_speed_pill")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Rounded.Speed, contentDescription = null, tint = SonoraCrimson)
                        Text("Playback Speed", style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                    }
                    Text("${playbackSpeed}x", style = MaterialTheme.typography.labelLarge, color = SonoraCrimson)
                }
            }
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                tintAlpha = 0.12f,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onAddToPlaylist)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.PlaylistAdd, contentDescription = null, tint = glass.textPrimary)
                    Text("Add to Playlist", style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                }
            }
            GlassSurface(
                shape = RoundedCornerShape(16.dp),
                tintAlpha = 0.12f,
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable(onClick = onOpenExternal)
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(Icons.AutoMirrored.Rounded.OpenInNew, contentDescription = null, tint = glass.textPrimary)
                    Text("Open External Source Link", style = MaterialTheme.typography.titleSmall, color = glass.textPrimary)
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun UpNextQueueSheet(
    playbackState: PlaybackUiState,
    onDismiss: () -> Unit,
    onSelectQueuedTrack: (ImportedTrack) -> Unit,
    onMoveUp: (String) -> Unit,
    onRemove: (String) -> Unit
) {
    val glass = SonoraTheme.glassColors
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    val current = playbackState.currentTrack
    val upNext = playbackState.upNextTracks

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = if (glass.isLiquid) glass.elevated.copy(alpha = 0.94f) else glass.elevated,
        contentColor = glass.textPrimary
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 20.dp)
                .padding(bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text(
                        text = "Up Next",
                        style = MaterialTheme.typography.headlineSmall,
                        color = glass.textPrimary
                    )
                    val repeatLabel = when (playbackState.repeatMode) {
                        Player.REPEAT_MODE_ALL -> "Repeat All"
                        Player.REPEAT_MODE_ONE -> "Repeat One"
                        else -> "Repeat Off"
                    }
                    val shuffleLabel = if (playbackState.shuffleEnabled) "Shuffle On" else "In Order"
                    Text(
                        text = "${upNext.size} songs in line • $shuffleLabel • $repeatLabel",
                        style = MaterialTheme.typography.bodySmall,
                        color = glass.textSecondary
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.minimumInteractiveComponentSize()
                ) {
                    Icon(
                        imageVector = Icons.Rounded.Close,
                        contentDescription = "Close Up Next",
                        tint = glass.textSecondary
                    )
                }
            }

            if (current != null) {
                Text(
                    text = "Now Playing",
                    style = MaterialTheme.typography.labelLarge,
                    color = SonoraCrimson
                )
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    tintAlpha = 0.16f,
                    borderHighlight = true,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(46.dp)
                                .clip(RoundedCornerShape(10.dp))
                                .background(glass.chipFill),
                            contentAlignment = Alignment.Center
                        ) {
                            if (current.artworkUrl.isNotBlank()) {
                                AsyncImage(
                                    model = current.artworkUrl,
                                    contentDescription = current.title,
                                    contentScale = ContentScale.Crop,
                                    modifier = Modifier.fillMaxSize()
                                )
                            } else {
                                Icon(
                                    imageVector = Icons.Rounded.MusicNote,
                                    contentDescription = current.title,
                                    tint = SonoraCrimson
                                )
                            }
                            Box(
                                modifier = Modifier
                                    .fillMaxSize()
                                    .background(Color(0xA606060C)),
                                contentAlignment = Alignment.Center
                            ) {
                                AnimatedEqualizerBars(isPlaying = playbackState.isPlaying, color = Color.White)
                            }
                        }
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = current.title,
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold,
                                color = SonoraCrimson,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = current.artist,
                                style = MaterialTheme.typography.bodySmall,
                                color = glass.textSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            Text(
                text = "Next in Line (${upNext.size})",
                style = MaterialTheme.typography.labelLarge,
                color = glass.textSecondary
            )

            if (upNext.isEmpty()) {
                GlassSurface(
                    shape = RoundedCornerShape(16.dp),
                    tintAlpha = 0.10f,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "No upcoming songs queued after this track. Play a playlist or tap another track to build your line.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = glass.textSecondary,
                        textAlign = TextAlign.Center,
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp)
                    )
                }
            } else {
                LazyColumn(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(max = 380.dp)
                        .testTag("up_next_list")
                ) {
                    itemsIndexed(upNext, key = { index, t -> "upnext_${index}_${t.trackId}" }) { index, queuedTrack ->
                        GlassSurface(
                            shape = RoundedCornerShape(14.dp),
                            tintAlpha = 0.10f,
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(14.dp))
                                .clickable { onSelectQueuedTrack(queuedTrack) }
                                .testTag("up_next_item_${queuedTrack.trackId}")
                        ) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 12.dp, vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "${index + 1}",
                                    style = MaterialTheme.typography.labelMedium,
                                    color = glass.textTertiary,
                                    modifier = Modifier.width(22.dp)
                                )
                                Box(
                                    modifier = Modifier
                                        .size(40.dp)
                                        .clip(RoundedCornerShape(9.dp))
                                        .background(glass.chipFill),
                                    contentAlignment = Alignment.Center
                                ) {
                                    if (queuedTrack.artworkUrl.isNotBlank()) {
                                        AsyncImage(
                                            model = queuedTrack.artworkUrl,
                                            contentDescription = queuedTrack.title,
                                            contentScale = ContentScale.Crop,
                                            modifier = Modifier.fillMaxSize()
                                        )
                                    } else {
                                        Icon(
                                            imageVector = Icons.Rounded.MusicNote,
                                            contentDescription = null,
                                            tint = glass.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        text = queuedTrack.title,
                                        style = MaterialTheme.typography.titleSmall,
                                        color = glass.textPrimary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                    Text(
                                        text = queuedTrack.artist,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = glass.textSecondary,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                                if (index > 0) {
                                    IconButton(
                                        onClick = { onMoveUp(queuedTrack.trackId) },
                                        modifier = Modifier.size(36.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.ArrowUpward,
                                            contentDescription = "Move up",
                                            tint = glass.textSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                IconButton(
                                    onClick = { onRemove(queuedTrack.trackId) },
                                    modifier = Modifier.size(36.dp)
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.Close,
                                        contentDescription = "Remove from Up Next",
                                        tint = glass.textSecondary,
                                        modifier = Modifier.size(18.dp)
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
