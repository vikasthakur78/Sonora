package com.example.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.PlaylistAdd
import androidx.compose.material.icons.rounded.Favorite
import androidx.compose.material.icons.rounded.FavoriteBorder
import androidx.compose.material.icons.rounded.Menu
import androidx.compose.material.icons.rounded.MusicNote
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.BlurredEdgeTreatment
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil.compose.AsyncImage
import com.example.R
import com.example.model.ImportedTrack
import com.example.ui.theme.LocalSonoraArtistAlbumArtEnabled
import com.example.ui.theme.LocalSonoraHapticsEnabled
import com.example.ui.theme.LocalSonoraReduceMotion
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraCyan
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.SonoraViolet
import kotlinx.coroutines.launch
import kotlin.math.abs
import kotlin.math.roundToInt

@Composable
fun rememberSonoraHaptic(): () -> Unit {
    val enabled = LocalSonoraHapticsEnabled.current
    val haptic = LocalHapticFeedback.current
    return {
        if (enabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }
}

/**
 * Tactile spring compression helper used across Liquid Glass cards, pills, and buttons.
 */
@Composable
fun Modifier.liquidPressScale(
    pressed: Boolean,
    pressedScale: Float = 0.955f
): Modifier {
    val reduceMotion = LocalSonoraReduceMotion.current
    val scale by animateFloatAsState(
        targetValue = if (pressed && !reduceMotion) pressedScale else 1f,
        animationSpec = if (reduceMotion) tween(0) else spring(
            dampingRatio = 0.72f,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "liquidPressScale"
    )
    return this.graphicsLayer {
        scaleX = scale
        scaleY = scale
    }
}

private const val AGSL_CONVEX_LENS_SHADER = """
uniform shader composable;
uniform float2 resolution;
uniform float refractionScale;
half4 main(float2 fragCoord) {
    float2 res = max(resolution, float2(2.0, 2.0));
    float2 uv = fragCoord / res;
    float2 n = uv * 2.0 - 1.0;
    float ax = pow(abs(n.x), 3.2);
    float ay = pow(abs(n.y), 3.2);
    float dist = pow(ax + ay, 0.3125);
    float2 disp = float2(0.0, 0.0);
    if (dist < 1.0) {
        float edgeFactor = max(0.0, (dist - 0.72) / 0.28);
        float bend = pow(sin(edgeFactor * 1.5707963), 1.6);
        float mag = dist * 0.16;
        disp = -n * (bend * 0.85 + mag) * refractionScale;
    }
    float2 maxPt = res - float2(0.5, 0.5);
    half4 cR = composable.eval(clamp(fragCoord + disp * 1.03, float2(0.5, 0.5), maxPt));
    half4 cG = composable.eval(clamp(fragCoord + disp, float2(0.5, 0.5), maxPt));
    half4 cB = composable.eval(clamp(fragCoord + disp * 0.95, float2(0.5, 0.5), maxPt));
    return half4(cR.r, cG.g, cB.b, cG.a);
}
"""

private const val AGSL_EDGE_CYLINDER_SHADER = """
uniform shader composable;
uniform float2 resolution;
uniform float edgeWidthPx;
uniform float warpScale;
half4 main(float2 fragCoord) {
    float w = max(resolution.x, 2.0);
    float x = fragCoord.x;
    float dx = 0.0;
    if (x < edgeWidthPx) {
        float t = clamp(x / max(edgeWidthPx, 1.0), 0.0, 1.0);
        dx = pow(cos(t * 1.5707963), 2.0) * warpScale;
    } else if (x > w - edgeWidthPx) {
        float t = clamp((w - x) / max(edgeWidthPx, 1.0), 0.0, 1.0);
        dx = -pow(cos(t * 1.5707963), 2.0) * warpScale;
    }
    float2 maxPt = max(resolution - float2(0.5, 0.5), float2(0.5, 0.5));
    float2 p = clamp(float2(x + dx, fragCoord.y), float2(0.5, 0.5), maxPt);
    return composable.eval(p);
}
"""

private class CachedShaderEffectHolder {
    var width: Float = -1f
    var height: Float = -1f
    var paramA: Float = -1f
    var paramB: Float = -1f
    var effect: androidx.compose.ui.graphics.RenderEffect? = null
}

/**
 * GPU pixel refraction shader matching the squircle superellipse lens + chromatic dispersion
 * from LiquidGlassEngine on Android 13+ (API 33+), gracefully no-op on older versions.
 */
@Composable
fun Modifier.liquidConvexLensEffect(
    refractionScale: Float = 14f,
    enabled: Boolean = true
): Modifier {
    val glass = SonoraTheme.glassColors
    if (!enabled || !glass.isLiquid || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    val shader = remember {
        runCatching { RuntimeShader(AGSL_CONVEX_LENS_SHADER) }.getOrNull()
    } ?: return this
    val cache = remember { CachedShaderEffectHolder() }

    return this.graphicsLayer {
        val w = size.width
        val h = size.height
        if (w > 4f && h > 4f) {
            if (cache.effect == null || cache.width != w || cache.height != h || cache.paramA != refractionScale) {
                cache.effect = runCatching {
                    shader.setFloatUniform("resolution", w, h)
                    shader.setFloatUniform("refractionScale", refractionScale)
                    AndroidRenderEffect
                        .createRuntimeShaderEffect(shader, "composable")
                        .asComposeRenderEffect()
                }.getOrNull()
                cache.width = w
                cache.height = h
                cache.paramA = refractionScale
            }
            renderEffect = cache.effect
        }
    }
}

/**
 * GPU cylindrical X-channel pixel compression shader along the left and right 34.dp viewport edges
 * matching generateEdgeCylinderMap on Android 13+ (API 33+).
 */
@Composable
fun Modifier.liquidCylindricalEdgeWarpEffect(
    edgeWidth: Dp = 34.dp,
    warpScale: Float = 24f
): Modifier {
    val glass = SonoraTheme.glassColors
    val reduceMotion = LocalSonoraReduceMotion.current
    if (!glass.isLiquid || reduceMotion || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) return this
    val edgeWidthPx = with(LocalDensity.current) { edgeWidth.toPx() }
    val shader = remember {
        runCatching { RuntimeShader(AGSL_EDGE_CYLINDER_SHADER) }.getOrNull()
    } ?: return this
    val cache = remember { CachedShaderEffectHolder() }

    return this.graphicsLayer {
        val w = size.width
        val h = size.height
        if (w > 8f && h > 8f) {
            if (cache.effect == null || cache.width != w || cache.height != h ||
                cache.paramA != edgeWidthPx || cache.paramB != warpScale
            ) {
                cache.effect = runCatching {
                    shader.setFloatUniform("resolution", w, h)
                    shader.setFloatUniform("edgeWidthPx", edgeWidthPx)
                    shader.setFloatUniform("warpScale", warpScale)
                    AndroidRenderEffect
                        .createRuntimeShaderEffect(shader, "composable")
                        .asComposeRenderEffect()
                }.getOrNull()
                cache.width = w
                cache.height = h
                cache.paramA = edgeWidthPx
                cache.paramB = warpScale
            }
            renderEffect = cache.effect
        }
    }
}

/**
 * Tracks vertical feed scroll direction to smoothly collapse/expand the Liquid Glass bottom dock.
 */
@Composable
fun rememberLiquidScrollCollapseConnection(
    onCollapseChanged: (Boolean) -> Unit
): NestedScrollConnection {
    return remember(onCollapseChanged) {
        object : NestedScrollConnection {
            private var accumulated = 0f

            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                val dy = available.y
                if (abs(dy) < 1f) return Offset.Zero
                accumulated = (accumulated + dy).coerceIn(-64f, 64f)
                if (accumulated < -26f) {
                    onCollapseChanged(true)
                    accumulated = 0f
                } else if (accumulated > 22f) {
                    onCollapseChanged(false)
                    accumulated = 0f
                }
                return Offset.Zero
            }
        }
    }
}

@Composable
fun AmbientGlassBackdrop(
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    val reduceMotion = LocalSonoraReduceMotion.current
    val backdropState = LocalSonoraBackdropState.current

    val animatedCanvas by animateColorAsState(
        targetValue = glass.canvas,
        animationSpec = tween(durationMillis = 450, easing = FastOutSlowInEasing),
        label = "ambientCanvas"
    )
    val animatedPrimary by animateColorAsState(
        targetValue = primaryColor,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "ambientPrimary"
    )
    val animatedSecondary by animateColorAsState(
        targetValue = secondaryColor,
        animationSpec = tween(durationMillis = 900, easing = FastOutSlowInEasing),
        label = "ambientSecondary"
    )

    val driftState = if (reduceMotion) {
        remember { mutableFloatStateOf(0.2f) }
    } else {
        val infinite = rememberInfiniteTransition(label = "ambientOrbs")
        infinite.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(durationMillis = 12000, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "orbDrift"
        )
    }

    if (glass.isLiquid) {
        Box(modifier = modifier.fillMaxSize()) {
            FlowingCausticSilkCanvas(
                canvasColor = animatedCanvas,
                primaryColor = animatedPrimary,
                secondaryColor = animatedSecondary,
                isDark = glass.isDark,
                timeProvider = {
                    val d = driftState.value
                    backdropState?.framePhase = d
                    d
                },
                modifier = Modifier.fillMaxSize()
            )
        }
        return
    }

    val orbAlpha1 = if (glass.isDark) 0.36f else 0.21f
    val orbAlpha2 = if (glass.isDark) 0.28f else 0.16f
    val orbAlpha3 = if (glass.isDark) 0.17f else 0.11f

    Box(
        modifier = modifier
            .fillMaxSize()
            .background(animatedCanvas)
    ) {
        // Orb 1 — cached radial gradient moved via graphicsLayer (zero Brush allocations per frame)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val d = driftState.value
                    translationX = size.width * (-0.25f + 0.10f * d)
                    translationY = size.height * (-0.34f + 0.05f * d)
                }
                .drawWithCache {
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    val r = size.width * 0.88f
                    val brush = Brush.radialGradient(
                        0.0f to animatedPrimary.copy(alpha = orbAlpha1 * 0.85f),
                        0.28f to animatedPrimary.copy(alpha = orbAlpha1 * 0.56f),
                        0.58f to animatedPrimary.copy(alpha = orbAlpha1 * 0.22f),
                        0.82f to animatedPrimary.copy(alpha = orbAlpha1 * 0.06f),
                        1.0f to Color.Transparent,
                        center = c,
                        radius = r
                    )
                    onDrawBehind {
                        drawCircle(brush = brush, center = c, radius = r)
                    }
                }
        )

        // Orb 2
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    val d = driftState.value
                    translationX = size.width * (0.32f - 0.12f * d)
                    translationY = size.height * (-0.05f - 0.06f * d)
                }
                .drawWithCache {
                    val c = Offset(size.width * 0.5f, size.height * 0.5f)
                    val r = size.width * 0.82f
                    val brush = Brush.radialGradient(
                        0.0f to animatedSecondary.copy(alpha = orbAlpha2 * 0.85f),
                        0.28f to animatedSecondary.copy(alpha = orbAlpha2 * 0.52f),
                        0.58f to animatedSecondary.copy(alpha = orbAlpha2 * 0.20f),
                        0.82f to animatedSecondary.copy(alpha = orbAlpha2 * 0.05f),
                        1.0f to Color.Transparent,
                        center = c,
                        radius = r
                    )
                    onDrawBehind {
                        drawCircle(brush = brush, center = c, radius = r)
                    }
                }
        )

        // Orb 3 (static anchor, cached)
        Box(
            modifier = Modifier
                .fillMaxSize()
                .drawWithCache {
                    val c = Offset(size.width * 0.45f, size.height * 0.85f)
                    val r = size.width * 0.74f
                    val brush = Brush.radialGradient(
                        0.0f to animatedPrimary.copy(alpha = orbAlpha3 * 0.85f),
                        0.32f to animatedPrimary.copy(alpha = orbAlpha3 * 0.46f),
                        0.66f to animatedPrimary.copy(alpha = orbAlpha3 * 0.15f),
                        1.0f to Color.Transparent,
                        center = c,
                        radius = r
                    )
                    onDrawBehind {
                        drawCircle(brush = brush, center = c, radius = r)
                    }
                }
        )
    }
}

@Composable
fun LiquidEdgeFrostOverlay(
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    if (!glass.isLiquid) return
    val edgeTint = if (glass.isDark) Color(0x28FFFFFF) else Color(0x66FFFFFF)
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(34.dp)
                .align(Alignment.TopCenter)
                .background(Brush.verticalGradient(listOf(edgeTint, Color.Transparent)))
        )
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(42.dp)
                .align(Alignment.BottomCenter)
                .background(Brush.verticalGradient(listOf(Color.Transparent, edgeTint)))
        )
    }
}

@Composable
fun ArtworkReadabilityScrim(
    modifier: Modifier = Modifier,
    topAlpha: Float = 0.20f,
    midAlpha: Float = 0.70f,
    bottomAlpha: Float = 0.94f
) {
    Box(
        modifier = modifier
            .fillMaxSize()
            .background(
                Brush.verticalGradient(
                    colorStops = arrayOf(
                        0.0f to Color(0xFF06060C).copy(alpha = topAlpha),
                        0.45f to Color(0xFF07070E).copy(alpha = midAlpha),
                        1.0f to Color(0xFF05050A).copy(alpha = bottomAlpha)
                    )
                )
            )
    )
}

@Composable
fun GlassSurface(
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(20.dp),
    tintAlpha: Float = 0.10f,
    borderHighlight: Boolean = false,
    elevation: Dp = 0.dp,
    content: @Composable BoxScope.() -> Unit
) {
    val glass = SonoraTheme.glassColors
    val hasLiveBackdrop = LocalSonoraBackdropState.current != null &&
        glass.isLiquid &&
        Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU

    val fillBrush = remember(glass, tintAlpha, hasLiveBackdrop) {
        if (glass.isLiquid) {
            val scale = if (hasLiveBackdrop) 0.42f else 1.0f
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to glass.sheenTop(tintAlpha * 1.15f * scale),
                    0.46f to glass.sheenBottom(tintAlpha * 0.72f * scale),
                    1.0f to if (glass.isDark) {
                        Color.White.copy(alpha = 0.09f * scale)
                    } else {
                        glass.sheenBottom(tintAlpha * 0.55f * scale)
                    }
                )
            )
        } else {
            Brush.verticalGradient(
                colors = listOf(
                    glass.sheenTop(tintAlpha),
                    glass.sheenBottom(tintAlpha)
                )
            )
        }
    }

    val borderBrush = remember(glass, borderHighlight) {
        if (glass.isLiquid) {
            Brush.linearGradient(
                colorStops = arrayOf(
                    0.0f to if (borderHighlight) {
                        Color.White.copy(alpha = if (glass.isDark) 0.86f else 1.0f)
                    } else {
                        glass.glassBorderSoft.copy(alpha = 0.68f)
                    },
                    0.26f to SonoraCyan.copy(alpha = if (borderHighlight) 0.44f else 0.24f),
                    0.55f to glass.divider.copy(alpha = 0.62f),
                    0.80f to SonoraCrimson.copy(alpha = if (borderHighlight) 0.34f else 0.18f),
                    1.0f to if (borderHighlight) {
                        glass.glassBorderBright.copy(alpha = 0.76f)
                    } else {
                        glass.glassBorderSoft.copy(alpha = 0.48f)
                    }
                )
            )
        } else {
            Brush.linearGradient(
                colors = if (borderHighlight) {
                    listOf(glass.glassBorderBright, glass.glassBorderSoft)
                } else {
                    listOf(glass.glassBorderSoft, glass.divider)
                }
            )
        }
    }

    val topCatchlight = if (glass.isLiquid) {
        val isDark = glass.isDark
        Modifier.drawWithCache {
            val insetX = size.width * 0.08f
            val canDraw = size.width > insetX * 2f
            val topBrush = Brush.horizontalGradient(
                0.0f to Color.Transparent,
                0.35f to Color.White.copy(alpha = if (isDark) 0.56f else 0.86f),
                0.65f to SonoraCyan.copy(alpha = if (isDark) 0.32f else 0.22f),
                1.0f to Color.Transparent
            )
            val bottomBrush = Brush.horizontalGradient(
                0.0f to Color.Transparent,
                0.5f to Color.White.copy(alpha = if (isDark) 0.24f else 0.42f),
                1.0f to Color.Transparent
            )
            val topY = 1.dp.toPx()
            val botY = size.height - topY
            val topStroke = 1.35.dp.toPx()
            val botStroke = 1.dp.toPx()
            onDrawWithContent {
                drawContent()
                if (canDraw) {
                    drawLine(
                        brush = topBrush,
                        start = Offset(insetX, topY),
                        end = Offset(size.width - insetX, topY),
                        strokeWidth = topStroke
                    )
                    drawLine(
                        brush = bottomBrush,
                        start = Offset(insetX * 1.4f, botY),
                        end = Offset(size.width - insetX * 1.4f, botY),
                        strokeWidth = botStroke
                    )
                }
            }
        }
    } else {
        Modifier
    }

    Surface(
        modifier = modifier,
        shape = shape,
        color = if (hasLiveBackdrop) Color.Transparent else glass.glassContainer,
        tonalElevation = if (hasLiveBackdrop) 0.dp else elevation,
        border = BorderStroke(if (glass.isLiquid) 1.15.dp else 1.dp, borderBrush)
    ) {
        Box(propagateMinConstraints = true) {
            if (hasLiveBackdrop) {
                RealGlassRefractedBackdropOverlay(
                    shape = shape,
                    tintAlpha = tintAlpha,
                    borderHighlight = borderHighlight,
                    refractionPowerDp = if (elevation >= 8.dp) 24.dp else 17.dp,
                    bevelWidthDp = if (elevation >= 8.dp) 24.dp else 18.dp,
                    dispersion = if (borderHighlight) 0.32f else 0.24f,
                    modifier = Modifier.matchParentSize()
                )
            }
            Box(
                modifier = Modifier
                    .background(fillBrush)
                    .then(topCatchlight),
                content = content
            )
        }
    }
}

@Immutable
data class LiquidNavItem(
    val label: String,
    val selectedIcon: ImageVector,
    val unselectedIcon: ImageVector,
    val testTag: String
)

/**
 * Floating 4-tab Liquid Glass bottom bar featuring:
 * - Interactive horizontal finger scrubbing across tabs
 * - Critically-damped spring physics (`stiffness = 360f, dampingRatio = 0.72f`)
 * - Velocity-driven surface-tension `scaleX` / `scaleY` stretch on the refractive droplet
 * - Continuous optical lens magnification (`1.16x` scale + elevation) as the droplet passes each tab
 */
@Composable
fun LiquidGlassBottomBar(
    items: List<LiquidNavItem>,
    selectedIndex: Int,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
    continuousPosition: Float? = null
) {
    val glass = SonoraTheme.glassColors
    val reduceMotion = LocalSonoraReduceMotion.current
    val performHaptic = rememberSonoraHaptic()
    val scope = rememberCoroutineScope()
    val lastIdx = (items.size - 1).coerceAtLeast(0)
    val clampedIndex = selectedIndex.coerceIn(0, lastIdx)

    var isScrubbing by remember { mutableStateOf(false) }
    var barWidthPx by remember { mutableFloatStateOf(1f) }
    val dropletAnim = remember { Animatable(clampedIndex.toFloat()) }

    LaunchedEffect(clampedIndex, continuousPosition, isScrubbing, reduceMotion) {
        if (!isScrubbing) {
            val target = (continuousPosition ?: clampedIndex.toFloat()).coerceIn(0f, lastIdx.toFloat())
            if (reduceMotion) {
                dropletAnim.snapTo(target)
            } else if (continuousPosition != null && abs(continuousPosition - dropletAnim.value) < 0.95f) {
                dropletAnim.snapTo(target)
            } else {
                dropletAnim.animateTo(
                    targetValue = target,
                    animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f)
                )
            }
        }
    }

    val currentPos = dropletAnim.value
    val velocityStretch = if (reduceMotion) {
        0f
    } else {
        (abs(dropletAnim.velocity) / 14f).coerceIn(0f, 1f)
            .coerceAtLeast(abs(currentPos - clampedIndex).coerceIn(0f, 1f))
    }

    GlassSurface(
        shape = CircleShape,
        tintAlpha = if (glass.isLiquid) 0.26f else 0.22f,
        borderHighlight = true,
        elevation = 10.dp,
        modifier = modifier
            .height(68.dp)
            .onSizeChanged { barWidthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(items.size, reduceMotion) {
                detectHorizontalDragGestures(
                    onDragStart = { offset ->
                        isScrubbing = true
                        val relX = offset.x.coerceIn(0f, barWidthPx)
                        val contIdx = ((relX / barWidthPx) * items.size - 0.5f)
                            .coerceIn(0f, lastIdx.toFloat())
                        scope.launch { dropletAnim.snapTo(contIdx) }
                        val nearest = contIdx.roundToInt().coerceIn(0, lastIdx)
                        if (nearest != clampedIndex) {
                            performHaptic()
                            onSelect(nearest)
                        }
                    },
                    onDragEnd = {
                        isScrubbing = false
                        val target = dropletAnim.value.roundToInt().coerceIn(0, lastIdx)
                        if (target != clampedIndex) {
                            onSelect(target)
                        }
                        scope.launch {
                            dropletAnim.animateTo(
                                targetValue = target.toFloat(),
                                animationSpec = spring(dampingRatio = 0.68f, stiffness = 360f)
                            )
                        }
                    },
                    onDragCancel = {
                        isScrubbing = false
                        scope.launch {
                            dropletAnim.animateTo(
                                targetValue = clampedIndex.toFloat(),
                                animationSpec = spring(dampingRatio = 0.72f, stiffness = 360f)
                            )
                        }
                    }
                ) { change, _ ->
                    change.consume()
                    val relX = change.position.x.coerceIn(0f, barWidthPx)
                    val contIdx = ((relX / barWidthPx) * items.size - 0.5f)
                        .coerceIn(0f, lastIdx.toFloat())
                    scope.launch { dropletAnim.snapTo(contIdx) }
                    val nearest = contIdx.roundToInt().coerceIn(0, lastIdx)
                    if (nearest != clampedIndex) {
                        performHaptic()
                        onSelect(nearest)
                    }
                }
            }
    ) {
        val density = LocalDensity.current
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 5.dp, vertical = 5.dp)
        ) {
            val slotWidth = if (items.isNotEmpty()) maxWidth / items.size else maxWidth
            val slotWidthPx = with(density) { slotWidth.toPx() }
            val maxOffsetPx = with(density) { (maxWidth - slotWidth).coerceAtLeast(0.dp).toPx() }

            // Sliding 3D Liquid Lens magnifying droplet positioned via IntOffset (placement phase only)
            Box(
                modifier = Modifier
                    .offset {
                        val pos = dropletAnim.value
                        val xPx = (slotWidthPx * pos).coerceIn(0f, maxOffsetPx)
                        IntOffset(x = xPx.roundToInt(), y = 0)
                    }
                    .width(slotWidth)
                    .fillMaxHeight()
                    .graphicsLayer {
                        val pos = dropletAnim.value
                        val stretch = if (reduceMotion) 0f else {
                            (abs(dropletAnim.velocity) / 14f).coerceIn(0f, 1f)
                                .coerceAtLeast(abs(pos - clampedIndex).coerceIn(0f, 1f))
                        }
                        scaleX = 1f + 0.26f * stretch
                        scaleY = 1f - 0.11f * stretch
                    }
                    .clip(CircleShape)
            ) {
                RealGlassRefractedBackdropOverlay(
                    shape = CircleShape,
                    tintAlpha = 0.06f,
                    borderHighlight = true,
                    refractionPowerDp = 28.dp,
                    bevelWidthDp = 28.dp,
                    dispersion = 0.42f,
                    modifier = Modifier.matchParentSize()
                )
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .drawWithCache {
                            val radius = CornerRadius(size.height / 2f, size.height / 2f)
                            val fillBrush = Brush.verticalGradient(
                                0.0f to Color.White.copy(alpha = if (glass.isDark) 0.34f else 0.72f),
                                0.45f to glass.liquidThumbFill.copy(alpha = if (glass.isDark) 0.36f else 0.46f),
                                1.0f to Color.White.copy(alpha = if (glass.isDark) 0.18f else 0.34f)
                            )
                            val rimStroke = 1.6.dp.toPx()
                            val rimBrush = Brush.linearGradient(
                                colorStops = arrayOf(
                                    0.0f to Color.White.copy(alpha = if (glass.isDark) 0.98f else 1f),
                                    0.28f to SonoraCyan.copy(alpha = 0.56f),
                                    0.62f to glass.glassBorderBright,
                                    0.85f to SonoraCrimson.copy(alpha = 0.38f),
                                    1.0f to Color.White.copy(alpha = if (glass.isDark) 0.80f else 0.94f)
                                )
                            )
                            onDrawWithContent {
                                drawRoundRect(brush = fillBrush, cornerRadius = radius)
                                drawRoundRect(brush = rimBrush, cornerRadius = radius, style = Stroke(width = rimStroke))
                                drawContent()
                            }
                        }
                )
            }

            Row(modifier = Modifier.fillMaxSize()) {
                val unselectedColor = glass.textPrimary.copy(alpha = if (glass.isDark) 0.86f else 0.78f)
                items.forEachIndexed { idx, item ->
                    val isSelected = idx == clampedIndex
                    val interactionSource = remember { MutableInteractionSource() }
                    val pressed by interactionSource.collectIsPressedAsState()
                    val selectedHighlight = when {
                        isSelected && glass.isLiquid -> if (glass.isDark) Color.White else glass.textPrimary
                        isSelected -> SonoraCrimson
                        else -> unselectedColor
                    }
                    val tintColor by animateColorAsState(
                        targetValue = selectedHighlight,
                        animationSpec = tween(160),
                        label = "navTint_$idx"
                    )

                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight()
                            .liquidPressScale(pressed, pressedScale = 0.92f)
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = interactionSource,
                                indication = LocalIndication.current
                            ) {
                                performHaptic()
                                onSelect(idx)
                            }
                            .graphicsLayer {
                                val proximity = (1f - abs(dropletAnim.value - idx)).coerceIn(0f, 1f)
                                val s = if (reduceMotion) 1f else (0.98f + 0.16f * proximity)
                                scaleX = s
                                scaleY = s
                                translationY = if (reduceMotion) 0f else -1f * proximity * density.density
                                alpha = 0.86f + 0.14f * proximity
                            }
                            .testTag(item.testTag),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center
                    ) {
                        Icon(
                            imageVector = if (isSelected) item.selectedIcon else item.unselectedIcon,
                            contentDescription = item.label,
                            tint = tintColor,
                            modifier = Modifier.size(21.dp)
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = item.label.uppercase(),
                            style = MaterialTheme.typography.labelSmall.copy(
                                fontFamily = SonoraTheme.fonts.mono,
                                fontSize = 9.5.sp,
                                letterSpacing = 0.9.sp,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold
                            ),
                            color = tintColor,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }
        }
    }
}

/**
 * Circular Liquid Glass orb shown on the bottom-left when scrolling down a feed while the
 * mini-player expands smoothly into the remaining space beside it.
 */
@Composable
fun LiquidGlassCollapsedNavOrb(
    item: LiquidNavItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    val performHaptic = rememberSonoraHaptic()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    GlassSurface(
        shape = CircleShape,
        tintAlpha = 0.28f,
        borderHighlight = true,
        elevation = 10.dp,
        modifier = modifier
            .size(60.dp)
            .liquidPressScale(pressed, pressedScale = 0.90f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current
            ) {
                performHaptic()
                onClick()
            }
            .testTag(item.testTag)
    ) {
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            AnimatedContent(
                targetState = item.selectedIcon,
                transitionSpec = {
                    (fadeIn(tween(180)) + scaleIn(initialScale = 0.8f)) togetherWith
                        (fadeOut(tween(150)) + scaleOut(targetScale = 0.8f))
                },
                label = "collapsedNavIcon"
            ) { icon ->
                Icon(
                    imageVector = icon,
                    contentDescription = "Expand navigation (${item.label})",
                    tint = glass.textPrimary,
                    modifier = Modifier.size(24.dp)
                )
            }
        }
    }
}

@Composable
fun <T> LiquidSegmentedControl(
    options: List<T>,
    selected: T,
    labelOf: (T) -> String,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    itemTestTagPrefix: String = "segment"
) {
    val glass = SonoraTheme.glassColors
    val reduceMotion = LocalSonoraReduceMotion.current
    val performHaptic = rememberSonoraHaptic()
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)

    BoxWithConstraints(
        modifier = modifier
            .height(42.dp)
            .clip(CircleShape)
            .background(glass.liquidTrackFill)
            .border(
                width = 1.dp,
                brush = Brush.linearGradient(
                    listOf(
                        glass.glassBorderSoft,
                        glass.divider,
                        glass.glassBorderSoft.copy(alpha = 0.25f)
                    )
                ),
                shape = CircleShape
            )
            .padding(3.dp)
    ) {
        val segmentWidth = if (options.isNotEmpty()) maxWidth / options.size else maxWidth
        val targetOffset = segmentWidth * selectedIndex
        val thumbOffset by animateDpAsState(
            targetValue = targetOffset,
            animationSpec = if (reduceMotion) {
                tween(durationMillis = 0)
            } else {
                spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
            },
            label = "liquidThumbOffset"
        )
        val thumbFillBrush = remember(glass) {
            Brush.verticalGradient(
                listOf(
                    if (glass.isDark) Color.White.copy(alpha = 0.24f) else glass.liquidThumbFill,
                    glass.liquidThumbFill.copy(alpha = if (glass.isDark) 0.96f else 1f),
                    glass.liquidThumbFill.copy(alpha = 0.86f)
                )
            )
        }
        val thumbBorderBrush = remember(glass) {
            Brush.linearGradient(
                listOf(
                    Color.White.copy(alpha = if (glass.isDark) 0.92f else 1f),
                    SonoraCyan.copy(alpha = 0.48f),
                    glass.glassBorderBright.copy(alpha = if (glass.isDark) 0.65f else 0.75f),
                    SonoraCrimson.copy(alpha = 0.30f),
                    glass.liquidThumbGlow.copy(alpha = 0.75f)
                )
            )
        }

        // Luminous refracting sliding pill thumb positioned in placement phase
        Box(
            modifier = Modifier
                .offset { IntOffset(x = thumbOffset.toPx().roundToInt(), y = 0) }
                .width(segmentWidth)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(thumbFillBrush)
                .border(
                    width = 1.3.dp,
                    brush = thumbBorderBrush,
                    shape = CircleShape
                )
        ) {
            RealGlassRefractedBackdropOverlay(
                shape = CircleShape,
                tintAlpha = 0.08f,
                borderHighlight = true,
                refractionPowerDp = 22.dp,
                bevelWidthDp = 20.dp,
                dispersion = 0.36f,
                modifier = Modifier.matchParentSize()
            )
        }

        Row(modifier = Modifier.fillMaxSize()) {
            options.forEach { option ->
                val isSelected = option == selected
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(CircleShape)
                        .clickable {
                            if (!isSelected) {
                                performHaptic()
                                onSelect(option)
                            }
                        }
                        .testTag("${itemTestTagPrefix}_${labelOf(option)}"),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = labelOf(option),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = if (isSelected) FontWeight.Bold else FontWeight.SemiBold,
                        letterSpacing = 0.8.sp,
                        color = if (isSelected) {
                            glass.textPrimary
                        } else {
                            glass.textPrimary.copy(alpha = if (glass.isDark) 0.82f else 0.72f)
                        },
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.padding(horizontal = 6.dp)
                    )
                }
            }
        }
    }
}

@Composable
fun LiquidPillButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    leadingIcon: ImageVector? = null,
    trailingIcon: ImageVector? = null
) {
    val glass = SonoraTheme.glassColors
    val performHaptic = rememberSonoraHaptic()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    GlassSurface(
        shape = CircleShape,
        tintAlpha = 0.12f,
        borderHighlight = true,
        elevation = 8.dp,
        modifier = modifier
            .height(38.dp)
            .liquidPressScale(pressed)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current
            ) {
                performHaptic()
                onClick()
            }
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            if (leadingIcon != null) {
                Icon(
                    imageVector = leadingIcon,
                    contentDescription = null,
                    tint = glass.textPrimary,
                    modifier = Modifier.size(16.dp)
                )
            }
            Text(
                text = text,
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.0.sp,
                color = glass.textPrimary,
                maxLines = 1
            )
            if (trailingIcon != null) {
                Icon(
                    imageVector = trailingIcon,
                    contentDescription = null,
                    tint = glass.textSecondary,
                    modifier = Modifier.size(16.dp)
                )
            }
        }
    }
}

@Composable
fun TopRightMenuButton(
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    val performHaptic = rememberSonoraHaptic()
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    GlassSurface(
        shape = CircleShape,
        tintAlpha = 0.12f,
        borderHighlight = true,
        elevation = 8.dp,
        modifier = modifier
            .size(48.dp)
            .liquidPressScale(pressed, pressedScale = 0.91f)
            .clip(CircleShape)
            .clickable(
                interactionSource = interactionSource,
                indication = LocalIndication.current
            ) {
                performHaptic()
                onClick()
            }
            .testTag("top_menu_button")
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                imageVector = Icons.Rounded.Menu,
                contentDescription = "Open Settings",
                tint = glass.textPrimary,
                modifier = Modifier.size(24.dp)
            )
        }
    }
}

/**
 * Computes continuous scroll index `[0f .. (count - 1)]` from a `LazyListState`
 * for frame-accurate carousel pagination pill interpolation.
 */
@Composable
fun rememberContinuousCarouselIndex(
    listState: LazyListState
): Float {
    val continuous by remember(listState) {
        derivedStateOf {
            val first = listState.firstVisibleItemIndex.toFloat()
            val firstSize = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1
            val frac = if (firstSize > 0) {
                (listState.firstVisibleItemScrollOffset.toFloat() / firstSize.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            first + frac
        }
    }
    return continuous
}

/**
 * Dark Liquid Glass capsule-wrapped pager indicator with continuous scroll-progress width (6dp..22dp)
 * and opacity (0.35..1.0) interpolation matching RefractiveCarousel.
 */
@Composable
fun PagerIndicatorDots(
    count: Int,
    currentIndex: Int,
    modifier: Modifier = Modifier,
    continuousIndex: Float? = null,
    listState: LazyListState? = null
) {
    if (count <= 1) return
    val glass = SonoraTheme.glassColors
    val reduceMotion = LocalSonoraReduceMotion.current
    val visible = count.coerceAtMost(8)

    val totalDotsWidth = (6 * (visible - 1) + 22 + 5 * (visible - 1)).dp
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(top = 6.dp),
        contentAlignment = Alignment.Center
    ) {
        Surface(
            shape = CircleShape,
            color = glass.liquidTrackFill.copy(alpha = if (glass.isDark) 0.88f else 0.90f),
            border = BorderStroke(1.dp, glass.glassBorderSoft)
        ) {
            Canvas(
                modifier = Modifier
                    .padding(horizontal = 10.dp, vertical = 6.dp)
                    .width(totalDotsWidth)
                    .height(5.dp)
            ) {
                val smoothPos = if (listState != null && !reduceMotion) {
                    val first = listState.firstVisibleItemIndex.toFloat()
                    val firstSize = listState.layoutInfo.visibleItemsInfo.firstOrNull()?.size ?: 1
                    val frac = if (firstSize > 0) {
                        (listState.firstVisibleItemScrollOffset.toFloat() / firstSize.toFloat()).coerceIn(0f, 1f)
                    } else 0f
                    (first + frac).coerceIn(0f, (visible - 1).coerceAtLeast(1).toFloat())
                } else {
                    (continuousIndex ?: currentIndex.toFloat())
                        .coerceIn(0f, (visible - 1).coerceAtLeast(1).toFloat())
                }

                val smallPx = 6.dp.toPx()
                val activeExtraPx = 16.dp.toPx()
                val gapPx = 5.dp.toPx()
                val corner = CornerRadius(size.height * 0.5f, size.height * 0.5f)
                var xCursor = 0f

                for (i in 0 until visible) {
                    val dist = abs(smoothPos - i).coerceIn(0f, 1f)
                    val dotW = if ((listState != null || continuousIndex != null) && !reduceMotion) {
                        smallPx + (1f - dist) * activeExtraPx
                    } else if (i == (currentIndex % visible)) {
                        smallPx + activeExtraPx
                    } else {
                        smallPx
                    }
                    val dotAlpha = if ((listState != null || continuousIndex != null) && !reduceMotion) {
                        0.42f + (1f - dist) * 0.58f
                    } else if (i == (currentIndex % visible)) {
                        1f
                    } else {
                        0.42f
                    }
                    drawRoundRect(
                        color = glass.textPrimary.copy(alpha = dotAlpha),
                        topLeft = Offset(xCursor, 0f),
                        size = Size(dotW, size.height),
                        cornerRadius = corner
                    )
                    xCursor += dotW + gapPx
                }
            }
        }
    }
}

@Composable
fun AnimatedEqualizerBars(
    isPlaying: Boolean,
    color: Color = SonoraCrimson,
    modifier: Modifier = Modifier
) {
    val reduceMotion = LocalSonoraReduceMotion.current
    val factors = if (isPlaying && !reduceMotion) {
        val transition = rememberInfiniteTransition(label = "eq")
        val bar1 by transition.animateFloat(
            initialValue = 0.3f,
            targetValue = 1.0f,
            animationSpec = infiniteRepeatable(
                animation = tween(380, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "b1"
        )
        val bar2 by transition.animateFloat(
            initialValue = 0.9f,
            targetValue = 0.25f,
            animationSpec = infiniteRepeatable(
                animation = tween(460, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "b2"
        )
        val bar3 by transition.animateFloat(
            initialValue = 0.4f,
            targetValue = 0.95f,
            animationSpec = infiniteRepeatable(
                animation = tween(340, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Reverse
            ),
            label = "b3"
        )
        listOf(bar1, bar2, bar3)
    } else {
        listOf(0.4f, 0.7f, 0.5f)
    }

    Row(
        modifier = modifier.height(16.dp),
        verticalAlignment = Alignment.Bottom,
        horizontalArrangement = Arrangement.spacedBy(2.5.dp)
    ) {
        factors.forEach { factor ->
            Box(
                modifier = Modifier
                    .width(3.dp)
                    .height((14f * factor).dp.coerceAtLeast(4.dp))
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun TrackRowItem(
    track: ImportedTrack,
    isCurrentTrack: Boolean,
    isPlaying: Boolean,
    isLiked: Boolean,
    onPlayClick: () -> Unit,
    onToggleLike: () -> Unit,
    onAddToPlaylistClick: () -> Unit,
    modifier: Modifier = Modifier,
    onLongClick: (() -> Unit)? = null
) {
    val glass = SonoraTheme.glassColors
    val fallbackPainter = painterResource(id = R.drawable.img_cover_midnight_bloom)
    val haptic = LocalHapticFeedback.current
    val hapticsEnabled = LocalSonoraHapticsEnabled.current
    GlassSurface(
        modifier = modifier
            .fillMaxWidth()
            .testTag("track_item_${track.trackId}")
            .clip(RoundedCornerShape(16.dp))
            .combinedClickable(
                onClick = onPlayClick,
                onLongClick = onLongClick?.let { callback ->
                    {
                        if (hapticsEnabled) {
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        callback()
                    }
                }
            ),
        shape = RoundedCornerShape(16.dp),
        tintAlpha = if (isCurrentTrack) 0.16f else 0.06f,
        borderHighlight = isCurrentTrack
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 12.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(54.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(glass.chipFill),
                contentAlignment = Alignment.Center
            ) {
                val showArt = LocalSonoraArtistAlbumArtEnabled.current
                if (showArt && track.artworkUrl.isNotBlank()) {
                    AsyncImage(
                        model = track.artworkUrl,
                        contentDescription = "${track.title} artwork",
                        placeholder = fallbackPainter,
                        error = fallbackPainter,
                        contentScale = ContentScale.Crop,
                        modifier = Modifier.fillMaxSize()
                    )
                } else {
                    Icon(
                        imageVector = Icons.Rounded.MusicNote,
                        contentDescription = track.title,
                        tint = SonoraCrimson,
                        modifier = Modifier.size(24.dp)
                    )
                }
                if (isCurrentTrack) {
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
                    fontWeight = if (isCurrentTrack) FontWeight.Bold else FontWeight.SemiBold,
                    color = if (isCurrentTrack) SonoraCrimson else glass.textPrimary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Spacer(modifier = Modifier.height(2.dp))
                val durText = if (track.durationMs > 0L) " • ${formatDuration(track.durationMs)}" else ""
                Text(
                    text = "${track.artist}$durText",
                    style = MaterialTheme.typography.bodyMedium,
                    color = glass.textSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IconButton(
                onClick = onToggleLike,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("like_button_${track.trackId}")
            ) {
                Icon(
                    imageVector = if (isLiked) Icons.Rounded.Favorite else Icons.Rounded.FavoriteBorder,
                    contentDescription = if (isLiked) "Unlike track" else "Like track",
                    tint = if (isLiked) SonoraCrimson else glass.textSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }

            IconButton(
                onClick = onAddToPlaylistClick,
                modifier = Modifier
                    .minimumInteractiveComponentSize()
                    .testTag("add_playlist_button_${track.trackId}")
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Rounded.PlaylistAdd,
                    contentDescription = "Add to playlist",
                    tint = glass.textSecondary,
                    modifier = Modifier.size(22.dp)
                )
            }
        }
    }
}

fun formatDuration(ms: Long): String {
    val totalSeconds = (ms / 1000L).coerceAtLeast(0L)
    val minutes = totalSeconds / 60L
    val seconds = totalSeconds % 60L
    return "%d:%02d".format(minutes, seconds)
}
