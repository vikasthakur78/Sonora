package com.example.ui.components

import android.os.Build
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.KeyboardArrowDown
import androidx.compose.material.icons.rounded.Lyrics
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.Shadow
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.data.LatinTransliterator
import com.example.data.LyricsDocument
import com.example.data.LyricsUiState
import com.example.data.SyncedLyricLine
import com.example.ui.theme.LocalSonoraReduceMotion
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
fun TimedLyricsView(
    lyricsState: LyricsUiState,
    positionMs: Long,
    isPlaying: Boolean = true,
    playbackSpeed: Float = 1f,
    onSeekTo: (Long) -> Unit,
    wordsInLatinLetters: Boolean = true,
    onToggleLatinLetters: ((Boolean) -> Unit)? = null,
    trackTitle: String = "",
    isFullScreenStage: Boolean = false,
    onCollapseStage: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalSonoraReduceMotion.current
    val smoothPositionMs = rememberSyncedPlaybackPositionMs(
        authoritativePositionMs = positionMs,
        isPlaying = isPlaying,
        playbackSpeed = playbackSpeed,
        reduceMotion = reduceMotion
    )
    val glass = SonoraTheme.glassColors
    val isLightHeaderText = isFullScreenStage

    val containerShape = if (isFullScreenStage) RoundedCornerShape(0.dp) else RoundedCornerShape(28.dp)
    GlassSurface(
        shape = containerShape,
        tintAlpha = if (isFullScreenStage) 0.04f else 0.14f,
        borderHighlight = !isFullScreenStage,
        modifier = modifier
            .fillMaxSize()
            .testTag("timed_lyrics_panel")
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    if (isFullScreenStage) Color(0x6606060D) else Color.Transparent
                )
        ) {
            val loadedDoc = (lyricsState as? LyricsUiState.Loaded)?.document
            val sourceLabel = loadedDoc?.sourceName

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = if (isFullScreenStage) 12.dp else 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    if (onCollapseStage != null) {
                        IconButton(
                            onClick = onCollapseStage,
                            modifier = Modifier
                                .size(36.dp)
                                .testTag("lyrics_collapse_button")
                        ) {
                            Icon(
                                imageVector = Icons.Rounded.KeyboardArrowDown,
                                contentDescription = "Close lyrics stage",
                                tint = if (isLightHeaderText) Color.White.copy(alpha = 0.88f) else glass.textPrimary
                            )
                        }
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Lyrics,
                            contentDescription = null,
                            tint = SonoraCrimson,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                    Text(
                        text = if (trackTitle.isNotBlank()) trackTitle.uppercase() else "LYRICS",
                        style = MaterialTheme.typography.labelMedium.copy(
                            fontFamily = SonoraTheme.fonts.mono,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.4.sp
                        ),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        color = if (isLightHeaderText) Color(0xFFE6E8F2) else glass.textPrimary
                    )
                }

                Spacer(modifier = Modifier.width(8.dp))

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)
                ) {
                    if (onToggleLatinLetters != null) {
                        val latinBg = if (wordsInLatinLetters) {
                            SonoraCrimson.copy(alpha = 0.28f)
                        } else {
                            Color.Transparent
                        }
                        Text(
                            text = "LATIN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = if (wordsInLatinLetters) FontWeight.Bold else FontWeight.Medium,
                            color = when {
                                wordsInLatinLetters -> Color.White
                                isLightHeaderText -> Color(0x99FFFFFF)
                                else -> glass.textSecondary
                            },
                            modifier = Modifier
                                .clip(CircleShape)
                                .background(latinBg)
                                .clickable { onToggleLatinLetters(!wordsInLatinLetters) }
                                .padding(horizontal = 8.dp, vertical = 4.dp)
                                .testTag("lyrics_latin_toggle")
                        )
                    } else if (!sourceLabel.isNullOrBlank()) {
                        Surface(
                            shape = CircleShape,
                            color = glass.chipFill
                        ) {
                            Text(
                                text = sourceLabel,
                                style = MaterialTheme.typography.labelSmall,
                                color = glass.textPrimary,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 3.dp)
                            )
                        }
                    }
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .weight(1f),
                contentAlignment = Alignment.Center
            ) {
                when (lyricsState) {
                    is LyricsUiState.Disabled -> {
                        EmptyLyricsPlaceholder(
                            title = "Timed Lyrics Are Off",
                            body = "Enable Timed Lyrics in the top-right Settings menu to view live synced verses."
                        )
                    }
                    is LyricsUiState.Loading -> {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                            modifier = Modifier.padding(24.dp)
                        ) {
                            PixelMatrixLoader(
                                dotSize = 8.dp,
                                spacing = 5.dp,
                                color = if (isFullScreenStage) Color.White else SonoraCrimson
                            )
                            Text(
                                text = "Fetching synced timings…",
                                style = MaterialTheme.typography.bodyMedium,
                                color = if (isFullScreenStage) Color(0xFF9EA3B2) else glass.textSecondary
                            )
                        }
                    }
                    is LyricsUiState.Empty -> {
                        EmptyLyricsPlaceholder(
                            title = "No Timed Lyrics Found",
                            body = lyricsState.message
                        )
                    }
                    is LyricsUiState.Loaded -> {
                        VerseLyricsCanvas(
                            document = lyricsState.document,
                            positionMs = smoothPositionMs,
                            wordsInLatinLetters = wordsInLatinLetters,
                            isFullScreenStage = isFullScreenStage,
                            onSeekTo = onSeekTo
                        )
                    }
                }
            }

            val footerSource = sourceLabel?.uppercase() ?: "SYNCED"
            val precisionTag = when {
                loadedDoc?.isSynced == false -> "PLAIN LYRICS"
                loadedDoc?.lines?.any { it.words.size > 1 } == true -> "WORD BY WORD"
                else -> "TIMED LINES"
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "WORDS: $footerSource • $precisionTag",
                    style = MaterialTheme.typography.labelSmall.copy(
                        fontFamily = SonoraTheme.fonts.mono,
                        letterSpacing = 1.6.sp
                    ),
                    color = if (isLightHeaderText) Color(0x88FFFFFF) else glass.textTertiary
                )
            }
        }
    }
}

@Composable
private fun EmptyLyricsPlaceholder(
    title: String,
    body: String
) {
    val glass = SonoraTheme.glassColors
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Icon(
            imageVector = Icons.Rounded.Lyrics,
            contentDescription = null,
            tint = glass.textTertiary,
            modifier = Modifier.size(34.dp)
        )
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = glass.textPrimary,
            textAlign = TextAlign.Center
        )
        Text(
            text = body,
            style = MaterialTheme.typography.bodySmall,
            color = glass.textSecondary,
            textAlign = TextAlign.Center
        )
    }
}

/**
 * Apple Music Sing style kinetic Verse renderer:
 * - No rectangular card outlines; open blurred dynamic artwork canvas with soft top/bottom vignette mask.
 * - Active line scales cleanly from left edge with crisp luminous white text, while non-active lines
 *   smoothly recede with distance-weighted opacity & optical depth-of-field blur.
 * - Real-time word-by-word horizontal gradient sweep + subtle upward lift & syllable glow.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VerseLyricsCanvas(
    document: LyricsDocument,
    positionMs: Long,
    wordsInLatinLetters: Boolean,
    isFullScreenStage: Boolean,
    onSeekTo: (Long) -> Unit
) {
    val glass = SonoraTheme.glassColors
    val reduceMotion = LocalSonoraReduceMotion.current
    val listState = rememberLazyListState()
    val activeIdx = remember(document, positionMs) {
        activeLineIndex(document.lines, positionMs)
    }

    val primaryLitColor = if (isFullScreenStage || glass.isDark) Color.White else glass.textPrimary
    val unlitBaseColor = if (isFullScreenStage || glass.isDark) {
        Color.White.copy(alpha = 0.40f)
    } else {
        glass.textSecondary.copy(alpha = 0.44f)
    }

    LaunchedEffect(activeIdx) {
        if (activeIdx >= 0 && activeIdx < document.lines.size) {
            listState.animateScrollToItem(index = activeIdx)
        }
    }

    BoxWithConstraints(
        modifier = Modifier
            .fillMaxSize()
            .testTag("lyrics_mode_verse")
    ) {
        val topFocusPadding = (maxHeight * 0.22f).coerceAtLeast(32.dp)
        val bottomFocusPadding = (maxHeight * 0.44f).coerceAtLeast(80.dp)

        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }
                .drawWithContent {
                    drawContent()
                    drawRect(
                        brush = Brush.verticalGradient(
                            0.0f to Color.Transparent,
                            0.12f to Color.Black,
                            0.84f to Color.Black,
                            1.0f to Color.Transparent
                        ),
                        blendMode = BlendMode.DstIn
                    )
                },
            contentPadding = PaddingValues(
                start = 24.dp,
                end = 24.dp,
                top = topFocusPadding,
                bottom = bottomFocusPadding
            ),
            verticalArrangement = Arrangement.spacedBy(20.dp)
        ) {
            itemsIndexed(document.lines, key = { idx, line -> "${idx}_${line.startMs}" }) { idx, line ->
                val isActive = idx == activeIdx
                val isPast = idx < activeIdx
                val distance = abs(idx - activeIdx)

                val isPlainMode = !document.isSynced
                val focusScale by animateFloatAsState(
                    targetValue = when {
                        isPlainMode -> 0.96f
                        isActive -> 1.0f
                        distance == 1 -> 0.89f
                        else -> 0.85f
                    },
                    animationSpec = if (reduceMotion) tween(0) else spring(
                        dampingRatio = 0.82f,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "appleLineScale_$idx"
                )
                val focusAlpha by animateFloatAsState(
                    targetValue = when {
                        isPlainMode -> if (isActive) 0.96f else 0.72f
                        isActive -> 1.0f
                        isPast && distance == 1 -> 0.34f
                        isPast -> 0.20f
                        distance == 1 -> 0.56f
                        distance == 2 -> 0.38f
                        else -> 0.24f
                    },
                    animationSpec = if (reduceMotion) tween(0) else tween(360, easing = FastOutSlowInEasing),
                    label = "appleLineAlpha_$idx"
                )
                val opticalBlurDp by animateDpAsState(
                    targetValue = if (isPlainMode || isActive || reduceMotion || Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
                        0.dp
                    } else {
                        when (distance) {
                            1 -> 0.6.dp
                            2 -> 1.7.dp
                            else -> 2.8.dp
                        }
                    },
                    animationSpec = tween(360, easing = FastOutSlowInEasing),
                    label = "appleLineBlur_$idx"
                )

                val blurMod = if (opticalBlurDp > 0.1.dp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                    Modifier.blur(radius = opticalBlurDp, edgeTreatment = BlurredEdgeTreatment.Unbounded)
                } else {
                    Modifier
                }

                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(14.dp))
                        .clickable { onSeekTo(line.startMs) }
                        .padding(vertical = 4.dp)
                        .graphicsLayer {
                            scaleX = focusScale
                            scaleY = focusScale
                            alpha = focusAlpha
                            transformOrigin = TransformOrigin(0f, 0.5f)
                        }
                        .then(blurMod)
                ) {
                    val isWaitingInterlude = document.isSynced && isActive && (line.startMs - positionMs > 1600L)
                    if (isWaitingInterlude) {
                        AppleMusicInterludeDots(
                            color = primaryLitColor,
                            reduceMotion = reduceMotion,
                            modifier = Modifier.padding(bottom = 10.dp)
                        )
                    }

                    if (document.isSynced && isActive && line.words.isNotEmpty()) {
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            line.words.forEachIndexed { wIdx, word ->
                                val span = (word.endMs - word.startMs).coerceAtLeast(110L)
                                val wordFill = when {
                                    positionMs >= word.endMs -> 1f
                                    positionMs <= word.startMs -> 0f
                                    else -> ((positionMs - word.startMs).toFloat() / span.toFloat()).coerceIn(0f, 1f)
                                }
                                val isCurrentWord = wordFill in 0.01f..0.99f
                                val liftFraction by animateFloatAsState(
                                    targetValue = if (wordFill > 0.02f) 1f else 0f,
                                    animationSpec = if (reduceMotion) tween(0) else spring(
                                        dampingRatio = 0.72f,
                                        stiffness = 320f
                                    ),
                                    label = "appleWordLift_${idx}_$wIdx"
                                )
                                val pulseScale by animateFloatAsState(
                                    targetValue = if (isCurrentWord) 1.045f else 1.0f,
                                    animationSpec = if (reduceMotion) tween(0) else spring(
                                        dampingRatio = 0.76f,
                                        stiffness = Spring.StiffnessMediumLow
                                    ),
                                    label = "appleWordScale_${idx}_$wIdx"
                                )

                                val wordStyle = MaterialTheme.typography.headlineMedium.copy(
                                    fontFamily = SonoraTheme.fonts.headline,
                                    fontSize = 32.sp,
                                    lineHeight = 40.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    brush = when {
                                        wordFill >= 0.99f -> null
                                        wordFill <= 0.01f -> null
                                        else -> Brush.horizontalGradient(
                                            colorStops = arrayOf(
                                                0.0f to primaryLitColor,
                                                wordFill to primaryLitColor,
                                                (wordFill + 0.16f).coerceAtMost(1f) to unlitBaseColor,
                                                1.0f to unlitBaseColor
                                            )
                                        )
                                    },
                                    shadow = if (wordFill > 0.05f) {
                                        Shadow(
                                            color = primaryLitColor.copy(alpha = 0.32f * liftFraction),
                                            blurRadius = 14f
                                        )
                                    } else null
                                )

                                Text(
                                    text = word.text,
                                    style = wordStyle,
                                    color = if (wordFill >= 0.99f) {
                                        primaryLitColor
                                    } else if (wordFill <= 0.01f) {
                                        unlitBaseColor
                                    } else {
                                        Color.Unspecified
                                    },
                                    modifier = Modifier.graphicsLayer {
                                        translationY = if (reduceMotion) 0f else (-2.5f).dp.toPx() * liftFraction
                                        scaleX = pulseScale
                                        scaleY = pulseScale
                                    }
                                )
                            }
                        }
                    } else {
                        Text(
                            text = line.text,
                            style = MaterialTheme.typography.headlineSmall.copy(
                                fontFamily = SonoraTheme.fonts.headline,
                                fontSize = 28.sp,
                                lineHeight = 36.sp,
                                fontWeight = FontWeight.Bold
                            ),
                            color = primaryLitColor
                        )
                    }

                    if (wordsInLatinLetters) {
                        val romanized = remember(line.text) { LatinTransliterator.toLatinIfNeeded(line.text) }
                        if (romanized != null) {
                            Text(
                                text = romanized,
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontStyle = FontStyle.Italic
                                ),
                                color = primaryLitColor.copy(alpha = if (isActive) 0.78f else 0.62f),
                                modifier = Modifier.padding(top = 6.dp)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AppleMusicInterludeDots(
    color: Color,
    reduceMotion: Boolean,
    modifier: Modifier = Modifier
) {
    val phase = if (reduceMotion) {
        0.5f
    } else {
        val infinite = rememberInfiniteTransition(label = "appleInterludeDots")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = (2f * Math.PI).toFloat(),
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "dotWave"
        ).value
    }
    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (i in 0 until 3) {
            val wave = ((sin(phase - i * 0.85f) + 1f) * 0.5f).coerceIn(0f, 1f)
            Box(
                modifier = Modifier
                    .size((8f + 3f * wave).dp)
                    .graphicsLayer {
                        alpha = 0.38f + 0.62f * wave
                    }
                    .clip(CircleShape)
                    .background(color)
            )
        }
    }
}

@Composable
private fun rememberSyncedPlaybackPositionMs(
    authoritativePositionMs: Long,
    isPlaying: Boolean,
    playbackSpeed: Float,
    reduceMotion: Boolean
): Long {
    var syncedPosMs by remember { mutableLongStateOf(authoritativePositionMs) }

    LaunchedEffect(authoritativePositionMs, isPlaying, playbackSpeed, reduceMotion) {
        val diff = authoritativePositionMs - syncedPosMs
        if (abs(diff) > 550L || diff < -120L || !isPlaying || reduceMotion) {
            syncedPosMs = authoritativePositionMs
        }
        if (!isPlaying || reduceMotion) return@LaunchedEffect

        var lastFrameMs = -1L
        while (true) {
            withFrameMillis { frameMs ->
                if (lastFrameMs >= 0L) {
                    val dt = (frameMs - lastFrameMs).coerceIn(0L, 64L)
                    val projected = syncedPosMs + (dt * playbackSpeed).roundToInt()
                    val drift = authoritativePositionMs - projected
                    syncedPosMs = if (abs(drift) > 450L) {
                        authoritativePositionMs
                    } else {
                        (projected + (drift * 0.25f).roundToInt()).coerceAtLeast(0L)
                    }
                }
                lastFrameMs = frameMs
            }
        }
    }
    return if (!isPlaying || reduceMotion) authoritativePositionMs else syncedPosMs
}

internal fun activeLineIndex(lines: List<SyncedLyricLine>, positionMs: Long): Int {
    if (lines.isEmpty()) return -1
    var matched = 0
    for (i in lines.indices) {
        if (lines[i].startMs <= positionMs + 120L) {
            matched = i
        } else {
            break
        }
    }
    return matched
}
