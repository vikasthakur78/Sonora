package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.GenericShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Link
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Canvas as ComposeCanvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ColorMatrix
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.ui.theme.LocalSonoraArtistAlbumArtEnabled
import com.example.ui.theme.LocalSonoraReduceMotion
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraCyan
import com.example.ui.theme.SonoraTheme
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

/**
 * Crisp 3x3 animated white-and-obsidian square pixel loader matching the video reference
 * during live lyrics fetching & feed refresh.
 */
@Composable
fun PixelMatrixLoader(
    modifier: Modifier = Modifier,
    dotSize: Dp = 7.dp,
    spacing: Dp = 4.dp,
    color: Color = Color.White
) {
    val reduceMotion = LocalSonoraReduceMotion.current
    val phase = if (reduceMotion) {
        0f
    } else {
        val infinite = rememberInfiniteTransition(label = "pixelMatrixLoader")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 9f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 1250, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pixelPhase"
        ).value
    }

    val total = dotSize * 3 + spacing * 2
    Canvas(modifier = modifier.size(total)) {
        val px = dotSize.toPx()
        val gap = spacing.toPx()
        val order = intArrayOf(0, 1, 2, 5, 8, 7, 6, 3, 4)
        for (row in 0 until 3) {
            for (col in 0 until 3) {
                val cell = row * 3 + col
                val seqIdx = order.indexOf(cell)
                val dist = ((phase - seqIdx + 9f) % 9f)
                val alpha = when {
                    reduceMotion -> if (cell == 4) 0.95f else 0.35f
                    dist < 1.2f -> 1.0f
                    dist < 3.4f -> 0.55f
                    else -> 0.16f
                }
                drawRect(
                    color = color.copy(alpha = alpha),
                    topLeft = Offset(col * (px + gap), row * (px + gap)),
                    size = Size(px, px)
                )
            }
        }
    }
}

/**
 * Editorial monochrome dithered/stippled sculptural hero backdrop for Listen & Discover headers.
 * Uses graphicsLayer scroll deferral + drawWithCache stipple bitmap so vertical scrolling triggers
 * zero recompositions and zero per-frame Canvas dot loops.
 */
@Composable
fun DitheredPortraitBackdrop(
    artworkUrl: String? = null,
    height: Dp = 200.dp,
    scrollParallaxPx: Float = 0f,
    modifier: Modifier = Modifier,
    scrollParallaxProvider: (() -> Float)? = null
) {
    val glass = SonoraTheme.glassColors
    val reduceMotion = LocalSonoraReduceMotion.current

    val monoFilter = remember {
        ColorFilter.colorMatrix(ColorMatrix().apply { setToSaturation(0f) })
    }
    val fallbackPainter = painterResource(id = R.drawable.img_hero_spatial_sound)
    val baseArtAlpha = if (glass.isDark) 0.46f else 0.24f
    val baseFallbackAlpha = if (glass.isDark) 0.42f else 0.20f

    val parallaxModifier = Modifier.graphicsLayer {
        val clampedScroll = (scrollParallaxProvider?.invoke() ?: scrollParallaxPx).coerceAtLeast(0f)
        val alphaFactor = if (reduceMotion || clampedScroll <= 0f) {
            1f
        } else {
            exp(-clampedScroll / 160f).coerceIn(0.09f, 1f)
        }
        val scale = if (reduceMotion) 1f else 1f + (clampedScroll / 300f).coerceIn(0f, 1f) * 0.08f
        val transY = if (reduceMotion) 0f else -(clampedScroll * 0.45f).coerceAtMost(90f)
        alpha = baseArtAlpha * alphaFactor
        scaleX = scale
        scaleY = scale
        translationY = transY
    }

    val fallbackParallaxModifier = Modifier.graphicsLayer {
        val clampedScroll = (scrollParallaxProvider?.invoke() ?: scrollParallaxPx).coerceAtLeast(0f)
        val alphaFactor = if (reduceMotion || clampedScroll <= 0f) {
            1f
        } else {
            exp(-clampedScroll / 160f).coerceIn(0.09f, 1f)
        }
        val scale = if (reduceMotion) 1f else 1f + (clampedScroll / 300f).coerceIn(0f, 1f) * 0.08f
        val transY = if (reduceMotion) 0f else -(clampedScroll * 0.45f).coerceAtMost(90f)
        alpha = baseFallbackAlpha * alphaFactor
        scaleX = scale
        scaleY = scale
        translationY = transY
    }

    val dissolveBrush = remember(glass.canvas) {
        Brush.verticalGradient(
            0.0f to Color.Transparent,
            0.55f to glass.canvas.copy(alpha = 0.52f),
            1.0f to glass.canvas
        )
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(height)
            .clip(RoundedCornerShape(bottomStart = 24.dp, bottomEnd = 24.dp))
    ) {
        val showArt = LocalSonoraArtistAlbumArtEnabled.current
        if (showArt && !artworkUrl.isNullOrBlank()) {
            AsyncImage(
                model = artworkUrl,
                contentDescription = null,
                placeholder = fallbackPainter,
                error = fallbackPainter,
                contentScale = ContentScale.Crop,
                colorFilter = monoFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .then(parallaxModifier)
            )
        } else {
            Image(
                painter = fallbackPainter,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                colorFilter = monoFilter,
                modifier = Modifier
                    .fillMaxSize()
                    .then(fallbackParallaxModifier)
            )
        }

        // Pre-rendered halftone stipple grain cached into an ImageBitmap per size/theme
        val dotColor = if (glass.isDark) Color.White else glass.textPrimary
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val clampedScroll = (scrollParallaxProvider?.invoke() ?: scrollParallaxPx).coerceAtLeast(0f)
                    alpha = if (reduceMotion || clampedScroll <= 0f) 1f else exp(-clampedScroll / 160f).coerceIn(0.09f, 1f)
                    translationY = if (reduceMotion) 0f else -(clampedScroll * 0.27f).coerceAtMost(54f)
                }
                .drawWithCache {
                    val wPx = size.width.toInt().coerceIn(1, 2400)
                    val hPx = size.height.toInt().coerceIn(1, 1200)
                    val cachedBitmap = ImageBitmap(wPx, hPx)
                    val canvas = ComposeCanvas(cachedBitmap)
                    CanvasDrawScope().draw(this, layoutDirection, canvas, Size(wPx.toFloat(), hPx.toFloat())) {
                        val step = 9.dp.toPx()
                        var y = 0f
                        var row = 0
                        while (y < size.height) {
                            val verticalFade = (1f - (y / size.height)).coerceIn(0f, 1f)
                            var x = if (row % 2 == 0) 0f else step * 0.5f
                            while (x < size.width) {
                                val ripple = sin((x * 0.022f) + (y * 0.016f))
                                if (ripple > 0.22f) {
                                    val dotAlpha = (0.04f + 0.10f * ripple) * verticalFade
                                    drawCircle(
                                        color = dotColor.copy(alpha = dotAlpha.coerceIn(0.01f, 0.16f)),
                                        radius = (0.9f + 0.65f * ripple).dp.toPx(),
                                        center = Offset(x, y)
                                    )
                                }
                                x += step
                            }
                            y += step * 0.9f
                            row++
                        }
                    }
                    onDrawBehind {
                        drawImage(cachedBitmap)
                    }
                }
        )

        // Gradient dissolution cleanly back into glass.canvas
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(dissolveBrush)
        )
    }
}

/**
 * 3D perspective & Liquid Edge Refraction carousel item transformation driven by horizontal LazyRow layout offset.
 * Reads layoutInfo inside graphicsLayer so horizontal scrolling produces ZERO Compose recompositions.
 */
@Composable
fun Modifier.perspectiveCarouselItem(
    listState: LazyListState,
    itemIndex: Int,
    maxRotationDeg: Float = 16f
): Modifier {
    val reduceMotion = LocalSonoraReduceMotion.current
    val glass = SonoraTheme.glassColors
    if (reduceMotion) return this
    val density = LocalDensity.current.density
    val isLiquid = glass.isLiquid

    return this.graphicsLayer {
        cameraDistance = 14f * density
        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
        val viewportStart = layoutInfo.viewportStartOffset.toFloat()
        val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
        val viewportCenter = (viewportStart + viewportEnd) / 2f
        val halfViewport = ((viewportEnd - viewportStart) / 2f).coerceAtLeast(1f)

        if (itemInfo != null && viewportCenter > 0f) {
            val itemCenter = itemInfo.offset + itemInfo.size / 2f
            val normalizedOffset = ((itemCenter - viewportCenter) / halfViewport)
                .coerceIn(-1.45f, 1.45f)
            val absOffset = abs(normalizedOffset)
            val edgeProgress = ((absOffset - 0.58f) / 0.72f).coerceIn(0f, 1f)

            rotationY = (-normalizedOffset * maxRotationDeg).coerceIn(-24f, 24f)

            if (isLiquid) {
                val baseScale = 1f - 0.06f * absOffset.coerceAtMost(1f)
                scaleX = (baseScale + edgeProgress * 0.10f).coerceIn(0.84f, 1.06f)
                scaleY = (baseScale - edgeProgress * 0.11f).coerceIn(0.76f, 1.0f)
                translationX = -normalizedOffset * edgeProgress * 10f * density
                alpha = (1f - 0.18f * absOffset - 0.36f * edgeProgress).coerceIn(0.35f, 1f)
            } else {
                val scale = (1f - 0.08f * absOffset).coerceIn(0.88f, 1f)
                scaleX = scale
                scaleY = scale
                alpha = (1f - 0.24f * absOffset).coerceIn(0.68f, 1f)
            }
        }
    }
}

/**
 * Subtle Liquid Edge Lens compression for horizontal chip rows without triggering recomposition on scroll.
 */
@Composable
fun Modifier.liquidHorizontalChipWarp(
    listState: LazyListState,
    itemIndex: Int
): Modifier {
    val reduceMotion = LocalSonoraReduceMotion.current
    val glass = SonoraTheme.glassColors
    if (reduceMotion || !glass.isLiquid) return this

    return this.graphicsLayer {
        val layoutInfo = listState.layoutInfo
        val itemInfo = layoutInfo.visibleItemsInfo.firstOrNull { it.index == itemIndex }
        val viewportStart = layoutInfo.viewportStartOffset.toFloat()
        val viewportEnd = layoutInfo.viewportEndOffset.toFloat()
        val viewportCenter = (viewportStart + viewportEnd) / 2f
        val halfViewport = ((viewportEnd - viewportStart) / 2f).coerceAtLeast(1f)

        if (itemInfo != null && viewportCenter > 0f) {
            val itemCenter = itemInfo.offset + itemInfo.size / 2f
            val absOffset = (abs(itemCenter - viewportCenter) / halfViewport).coerceIn(0f, 1.35f)
            val edgeProgress = ((absOffset - 0.72f) / 0.55f).coerceIn(0f, 1f)
            scaleX = 1f + edgeProgress * 0.12f
            scaleY = (1f - edgeProgress * 0.16f).coerceIn(0.78f, 1f)
            alpha = (1f - edgeProgress * 0.45f).coerceIn(0.45f, 1f)
        }
    }
}

/**
 * Wraps horizontal carousels & chip bars with optical edge dissolution along left/right boundaries.
 */
@Composable
fun LiquidHorizontalLensBox(
    modifier: Modifier = Modifier,
    edgeWidth: Dp = 34.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = SonoraTheme.glassColors
    val leftBrush = remember(glass.canvas) {
        Brush.horizontalGradient(
            0.0f to glass.canvas.copy(alpha = 0.72f),
            0.55f to glass.canvas.copy(alpha = 0.20f),
            1.0f to Color.Transparent
        )
    }
    val rightBrush = remember(glass.canvas) {
        Brush.horizontalGradient(
            0.0f to Color.Transparent,
            0.45f to glass.canvas.copy(alpha = 0.20f),
            1.0f to glass.canvas.copy(alpha = 0.72f)
        )
    }
    Box(modifier = modifier.fillMaxWidth()) {
        Box(modifier = Modifier.fillMaxWidth()) {
            content()
        }
        if (glass.isLiquid) {
            Box(
                modifier = Modifier
                    .width(edgeWidth)
                    .matchParentSize()
                    .align(Alignment.CenterStart)
                    .background(leftBrush)
            )
            Box(
                modifier = Modifier
                    .width(edgeWidth)
                    .matchParentSize()
                    .align(Alignment.CenterEnd)
                    .background(rightBrush)
            )
        }
    }
}

/**
 * Stepped Manila Folder silhouette matching the Library & Trending Community Playlist cards in the reference video.
 */
fun folderTabShape(
    tabWidthFraction: Float = 0.44f,
    tabHeightDp: Float = 13f,
    cornerRadiusDp: Float = 18f
): Shape = GenericShape { size, _ ->
    val w = size.width
    val h = size.height
    val tabW = w * tabWidthFraction
    val tabH = (tabHeightDp * (h / 160f)).coerceIn(10f, h * 0.24f)
    val r = (cornerRadiusDp * (w / 180f)).coerceIn(10f, 28f)

    moveTo(0f, r)
    quadraticTo(0f, 0f, r, 0f)
    lineTo(tabW - r * 0.45f, 0f)
    quadraticTo(tabW, 0f, tabW + tabH * 0.45f, tabH * 0.5f)
    quadraticTo(tabW + tabH * 0.9f, tabH, tabW + tabH * 1.4f, tabH)
    lineTo(w - r, tabH)
    quadraticTo(w, tabH, w, tabH + r)
    lineTo(w, h - r)
    quadraticTo(w, h, w - r, h)
    lineTo(r, h)
    quadraticTo(0f, h, 0f, h - r)
    close()
}

/**
 * Library & Community Folder Card with diagonal Liquid Glass frosted front pocket
 * and peeking playlist artwork sleeve matching the reference video.
 */
@Composable
fun FolderTabGlassCard(
    title: String,
    subtitle: String,
    artworkUrl: String? = null,
    fallbackResId: Int? = null,
    badgeLabel: String? = null,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    actionIcon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val glass = SonoraTheme.glassColors
    val showArt = LocalSonoraArtistAlbumArtEnabled.current
    val folderShape = remember { folderTabShape() }
    val backFolderShape = remember { folderTabShape(tabWidthFraction = 0.46f, tabHeightDp = 15f, cornerRadiusDp = 18f) }
    val pocketBackdropState = rememberRealGlassBackdropState()
    val performHaptic = rememberSonoraHaptic()
    val interactionSource = remember { androidx.compose.foundation.interaction.MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    val sleeveFillBrush = remember(glass.isDark, glass.isLiquid) {
        if (glass.isLiquid) {
            if (glass.isDark) {
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0x474E5468),
                        0.48f to Color(0x521E202B),
                        1.0f to Color(0x6E101119)
                    ),
                    start = Offset(Float.POSITIVE_INFINITY, 0f),
                    end = Offset(0f, Float.POSITIVE_INFINITY)
                )
            } else {
                Brush.linearGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0x88FFFFFF),
                        0.55f to Color(0x6EEAF0FC),
                        1.0f to Color(0x78D8E0F0)
                    ),
                    start = Offset(Float.POSITIVE_INFINITY, 0f),
                    end = Offset(0f, Float.POSITIVE_INFINITY)
                )
            }
        } else if (glass.isDark) {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xCC444756),
                    0.46f to Color(0xDB282A35),
                    1.0f to Color(0xE8171821)
                ),
                start = Offset(Float.POSITIVE_INFINITY, 0f),
                end = Offset(0f, Float.POSITIVE_INFINITY)
            )
        } else {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to Color(0xF5FFFFFF),
                    0.55f to Color(0xDCEAF0FC),
                    1.0f to Color(0xD8D8E0F0)
                ),
                start = Offset(Float.POSITIVE_INFINITY, 0f),
                end = Offset(0f, Float.POSITIVE_INFINITY)
            )
        }
    }
    val sleeveBorderBrush = remember(glass.glassBorderBright, glass.glassBorderSoft, glass.divider, glass.isDark, glass.isLiquid) {
        if (glass.isLiquid) {
            Brush.linearGradient(
                listOf(
                    glass.glassBorderBright.copy(alpha = if (glass.isDark) 0.84f else 1.0f),
                    SonoraCyan.copy(alpha = 0.42f),
                    glass.glassBorderSoft,
                    SonoraCrimson.copy(alpha = 0.28f),
                    glass.divider
                )
            )
        } else {
            Brush.linearGradient(
                listOf(
                    glass.glassBorderBright.copy(alpha = if (glass.isDark) 0.58f else 0.95f),
                    glass.glassBorderSoft,
                    glass.divider
                )
            )
        }
    }

    Box(
        modifier = modifier
            .height(178.dp)
            .liquidPressScale(pressed)
            .clip(RoundedCornerShape(20.dp))
            .clickable(
                interactionSource = interactionSource,
                indication = androidx.compose.foundation.LocalIndication.current
            ) {
                performHaptic()
                onClick()
            }
    ) {
        // Recorded back folder + peeking artwork layer so the front Real Glass pocket refracts it
        Box(
            modifier = Modifier
                .fillMaxSize()
                .recordRealGlassBackdrop(if (glass.isLiquid) pocketBackdropState else null)
        ) {
            // Stepped Back Folder Body matching the layered pocket geometry
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(backFolderShape)
                    .background(
                        if (glass.isDark) Color(0xFF1D1E29) else glass.elevated
                    )
                    .border(
                        width = 0.85.dp,
                        color = glass.glassBorderSoft.copy(alpha = 0.55f),
                        shape = backFolderShape
                    )
            )

            // Inner peeking cover art inset inside top-right pocket under the stepped folder edge
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(104.dp)
                    .padding(start = 24.dp, end = 12.dp, top = 12.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(glass.chipFill)
                    .border(0.75.dp, glass.glassBorderSoft.copy(alpha = 0.5f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                if (showArt && !artworkUrl.isNullOrBlank()) {
                    val fallbackPainter = fallbackResId?.let { painterResource(id = it) }
                    AsyncImage(
                        model = artworkUrl,
                        contentDescription = title,
                        placeholder = fallbackPainter,
                        error = fallbackPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (showArt && fallbackResId != null) {
                    Image(
                        painter = painterResource(id = fallbackResId),
                        contentDescription = title,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else if (actionIcon != null) {
                    Icon(
                        imageVector = actionIcon,
                        contentDescription = null,
                        tint = glass.textSecondary,
                        modifier = Modifier.size(32.dp)
                    )
                }
                if (badgeLabel != null) {
                    Surface(
                        shape = CircleShape,
                        color = Color(0xCC06060C),
                        border = BorderStroke(0.75.dp, glass.glassBorderSoft),
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(6.dp)
                    ) {
                        Text(
                            text = badgeLabel.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = SonoraTheme.fonts.mono,
                                fontSize = 8.5.sp
                            ),
                            color = Color.White,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 2.dp)
                        )
                    }
                }
            }
        }

        CompositionLocalProvider(LocalSonoraBackdropState provides pocketBackdropState) {
            Surface(
                shape = folderShape,
                color = Color.Transparent,
                border = BorderStroke(1.1.dp, sleeveBorderBrush),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(132.dp)
                    .align(Alignment.BottomCenter)
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (glass.isLiquid) {
                        RealGlassRefractedBackdropOverlay(
                            shape = folderShape,
                            tintAlpha = 0.22f,
                            borderHighlight = true,
                            refractionPowerDp = 22.dp,
                            bevelWidthDp = 20.dp,
                            dispersion = 0.34f,
                            modifier = Modifier.matchParentSize()
                        )
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxSize()
                            .background(sleeveFillBrush)
                            .padding(horizontal = 14.dp, vertical = 14.dp)
                    ) {
                        if (actionIcon != null && artworkUrl.isNullOrBlank() && fallbackResId == null) {
                            Icon(
                                imageVector = actionIcon,
                                contentDescription = null,
                                tint = glass.textSecondary,
                                modifier = Modifier
                                    .size(22.dp)
                                    .align(Alignment.TopEnd)
                                    .padding(top = 8.dp)
                            )
                        }
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .align(Alignment.BottomEnd),
                            horizontalAlignment = Alignment.End,
                            verticalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Text(
                                text = title.uppercase(),
                                style = MaterialTheme.typography.labelLarge.copy(
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.8.sp
                                ),
                                color = glass.textPrimary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Text(
                                text = subtitle.uppercase(),
                                style = MaterialTheme.typography.labelSmall.copy(
                                    fontFamily = SonoraTheme.fonts.mono,
                                    letterSpacing = 0.7.sp
                                ),
                                color = glass.textTertiary,
                                textAlign = androidx.compose.ui.text.style.TextAlign.End,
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
