package com.example.ui.components

import android.graphics.RenderEffect as AndroidRenderEffect
import android.graphics.RuntimeShader
import android.os.Build
import androidx.annotation.RequiresApi
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.Stable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asComposeRenderEffect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.example.ui.theme.SonoraTheme
import kotlin.math.min

/**
 * Shared capture target representing the live scene behind any Real Glass surface.
 * Child glass surfaces read `layer` + `rootWindowOffset` during the draw phase (zero recompositions)
 * and pass their sliced backdrop region through an optical refraction + chromatic dispersion shader.
 */
@Stable
class RealGlassBackdropState(
    val layer: GraphicsLayer
) {
    var rootWindowOffset: Offset by mutableStateOf(Offset.Zero)
    var backdropSize: IntSize by mutableStateOf(IntSize.Zero)
    var framePhase: Float by mutableFloatStateOf(0f)
}

val LocalSonoraBackdropState = compositionLocalOf<RealGlassBackdropState?> { null }
val LocalSonoraForegroundScrollBackdrop = compositionLocalOf<RealGlassBackdropState?> { null }

@Composable
fun rememberRealGlassBackdropState(): RealGlassBackdropState {
    val layer = rememberGraphicsLayer()
    return remember(layer) { RealGlassBackdropState(layer) }
}

/**
 * Records this composable's visual output into [state] while still drawing it normally on screen.
 * Sibling or overlay glass surfaces positioned above this layer can sample [state] without feedback loops.
 */
fun Modifier.recordRealGlassBackdrop(
    state: RealGlassBackdropState?
): Modifier {
    if (state == null) return this
    return this
        .onGloballyPositioned { coords ->
            state.rootWindowOffset = coords.positionInWindow()
            state.backdropSize = coords.size
        }
        .drawWithContent {
            if (size.width > 2f && size.height > 2f) {
                state.layer.record {
                    this@drawWithContent.drawContent()
                }
                drawLayer(state.layer)
            } else {
                drawContent()
            }
        }
}

/**
 * Hosts a live caustic/ambient backdrop recorded into a [RealGlassBackdropState] and provides it
 * to all foreground [GlassSurface] components in [content].
 */
@Composable
fun RealGlassBackdropContainer(
    primaryColor: Color,
    secondaryColor: Color,
    modifier: Modifier = Modifier,
    includeEdgeFrost: Boolean = true,
    backgroundOverlay: (@Composable BoxScope.() -> Unit)? = null,
    content: @Composable BoxScope.() -> Unit
) {
    val backdropState = rememberRealGlassBackdropState()
    Box(modifier = modifier.fillMaxSize()) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .recordRealGlassBackdrop(backdropState)
        ) {
            AmbientGlassBackdrop(
                primaryColor = primaryColor,
                secondaryColor = secondaryColor
            )
            backgroundOverlay?.invoke(this)
        }
        if (includeEdgeFrost) {
            LiquidEdgeFrostOverlay()
        }
        CompositionLocalProvider(
            LocalSonoraBackdropState provides backdropState,
            LocalSonoraForegroundScrollBackdrop provides null
        ) {
            content()
        }
    }
}

/**
 * AGSL flowing caustic silk-wave backdrop shader so every curved glass rim visibly bends
 * crisp ribbons of light & color across the canvas (inspired by optical liquid glass).
 */
private const val AGSL_CAUSTIC_SILK_BACKDROP_SHADER = """
uniform float2 resolution;
uniform float time;
uniform float4 canvasColor;
uniform float4 primaryColor;
uniform float4 secondaryColor;
uniform float isDark;

half4 main(float2 fragCoord) {
    float2 res = max(resolution, float2(2.0, 2.0));
    float2 uv = fragCoord / res;
    float aspect = res.x / res.y;
    float2 p = float2((uv.x - 0.5) * aspect, uv.y - 0.5);

    float t = time * 6.2831853;
    float foldA = sin(p.x * 3.1 - p.y * 2.4 + 0.55 * sin(t + p.y * 1.8) + 0.32 * cos(t * 0.5 + p.x * 2.1));
    float foldB = cos(p.x * 2.2 + p.y * 3.3 - 0.50 * cos(t - p.x * 1.9) + 0.25 * sin(t * 0.5 + p.y * 2.6));
    float foldC = sin((p.x + p.y) * 4.4 + 0.65 * foldA - 0.45 * foldB + 0.28 * sin(t));

    // Sharpened silk ridges like diagonal caustic waves
    float ribbonA = pow(clamp(0.5 + 0.5 * foldA, 0.0, 1.0), 2.3);
    float ribbonB = pow(clamp(0.5 + 0.5 * foldB, 0.0, 1.0), 2.6);
    float caustic = pow(clamp(0.5 + 0.5 * foldC, 0.0, 1.0), 4.2);

    float radialMask = clamp(1.15 - length(p) * 0.52, 0.25, 1.0);
    float3 base = canvasColor.rgb;
    float3 pCol = primaryColor.rgb;
    float3 sCol = secondaryColor.rgb;

    float3 col;
    if (isDark > 0.5) {
        float3 highlight = mix(pCol, float3(1.0, 0.96, 0.98), 0.22);
        col = base
            + pCol * (ribbonA * 0.34 * radialMask)
            + sCol * (ribbonB * 0.28 * radialMask)
            + highlight * (caustic * 0.17 * radialMask);
        // Deepen contrast troughs so refracted edges pop crisply
        col *= (0.82 + 0.26 * clamp(ribbonA * 0.6 + ribbonB * 0.5, 0.0, 1.0));
    } else {
        float3 tintA = mix(base, pCol, 0.22);
        float3 tintB = mix(base, sCol, 0.20);
        col = mix(base, tintA, ribbonA * 0.72 * radialMask);
        col = mix(col, tintB, ribbonB * 0.58 * radialMask);
        col = mix(col, float3(1.0, 1.0, 1.0), caustic * 0.42 * radialMask);
    }

    return half4(clamp(col, float3(0.0, 0.0, 0.0), float3(1.0, 1.0, 1.0)), 1.0);
}
"""

/**
 * Real optical SDF Liquid Glass shader (Android 13+ / API 33+):
 * - Computes exact C1-smooth RoundedBox SDF + surface gradient normal
 * - Keeps interior flat glass sharp ("Glass stays sharp")
 * - Bends backdrop pixels sharply inward along the curved bevel rim via Snell refraction
 * - Splits R/G/B along the surface normal for chromatic dispersion at every rim
 * - Adds directional Fresnel specular key + bounce rim reflections & subtle glass tint
 */
private const val AGSL_REAL_GLASS_SHADER = """
uniform shader composable;
uniform float2 resolution;
uniform float cornerRadiusPx;
uniform float bevelWidthPx;
uniform float refractionPower;
uniform float dispersion;
uniform float tintAlpha;
uniform float isDark;
uniform float highlightBoost;

float sdRoundedBox(float2 p, float2 b, float r) {
    float2 q = abs(p) - b + float2(r, r);
    return length(max(q, float2(0.0, 0.0))) + min(max(q.x, q.y), 0.0) - r;
}

half4 main(float2 fragCoord) {
    float2 res = max(resolution, float2(4.0, 4.0));
    float2 halfSize = res * 0.5;
    float r = clamp(cornerRadiusPx, 1.0, min(halfSize.x, halfSize.y));
    float2 p = fragCoord - halfSize;

    float sdf = sdRoundedBox(p, halfSize, r);
    float distInward = max(0.0, -sdf);

    // Smooth finite-difference outward SDF normal (zero corner/axis artifacts)
    float2 eps = float2(1.5, 0.0);
    float gx = sdRoundedBox(p + eps.xy, halfSize, r) - sdRoundedBox(p - eps.xy, halfSize, r);
    float gy = sdRoundedBox(p + eps.yx, halfSize, r) - sdRoundedBox(p - eps.yx, halfSize, r);
    float2 grad = float2(gx, gy);
    float gLen = length(grad);
    float2 n2 = gLen > 0.0001 ? (grad / gLen) : float2(0.0, -1.0);

    float bevel = clamp(bevelWidthPx, 4.0, min(halfSize.x, halfSize.y) * 0.96);
    float t = clamp(distInward / bevel, 0.0, 1.0);

    // Steep optical curvature at the outer rim transitioning smoothly to sharp flat center
    float edgeSlope = pow(1.0 - t, 1.75);
    float innerDome = (bevel > min(halfSize.x, halfSize.y) * 0.65)
        ? (1.0 - smoothstep(0.0, 1.0, t)) * 0.14
        : 0.0;
    float bendMag = (edgeSlope + innerDome) * refractionPower;

    // Convex glass bends sample rays inward (-n2) so coordinates remain cleanly inside card bounds
    float2 dispBase = -n2 * bendMag;
    float dispScale = dispersion * (0.45 + 0.85 * edgeSlope);
    float2 dispR = dispBase * (1.0 + dispScale);
    float2 dispG = dispBase;
    float2 dispB = dispBase * (1.0 - dispScale);

    float2 maxPt = res - float2(0.5, 0.5);
    half4 cR = composable.eval(clamp(fragCoord + dispR, float2(0.5, 0.5), maxPt));
    half4 cG = composable.eval(clamp(fragCoord + dispG, float2(0.5, 0.5), maxPt));
    half4 cB = composable.eval(clamp(fragCoord + dispB, float2(0.5, 0.5), maxPt));

    half baseAlpha = cG.a;
    // Un-premultiply if alpha < 1 so RGB tint & dispersion blend cleanly without darkening
    half3 sampleRgb = baseAlpha > 0.004h
        ? half3(cR.r, cG.g, cB.b) / max(baseAlpha, 0.004h)
        : half3(0.0h, 0.0h, 0.0h);

    // Subtle optical brightness boost right inside the curved caustic rim
    float rimCaustic = pow(1.0 - t, 2.6) * 0.16;
    sampleRgb = clamp(sampleRgb * half(1.0 + rimCaustic), half3(0.0h, 0.0h, 0.0h), half3(1.0h, 1.0h, 1.0h));

    // Directional studio key light (top-left) + opposite internal bounce catchlight
    float2 lightDir = normalize(float2(-0.68, -0.73));
    float keyAlign = pow(max(dot(n2, lightDir), 0.0), 2.1);
    float bounceAlign = pow(max(dot(n2, -lightDir), 0.0), 2.8) * 0.52;
    float rimBand = exp(-distInward / max(2.2, bevel * 0.15));
    float innerGlowBand = exp(-distInward / max(7.0, bevel * 0.55));

    float fresnelSpec = rimBand * (0.20 + 0.80 * keyAlign + bounceAlign) * highlightBoost;
    float bodySpec = innerGlowBand * keyAlign * 0.14 * highlightBoost;

    // Micro chromatic edge shimmer along specular bevel highlight
    half3 prismTint = half3(
        half(1.0 + 0.06 * keyAlign),
        half(0.99),
        half(1.0 + 0.08 * bounceAlign)
    );

    half3 glassBody = isDark > 0.5 ? half3(0.04h, 0.045h, 0.07h) : half3(0.96h, 0.975h, 1.0h);
    half effectiveTint = half(clamp(tintAlpha * (0.85 - 0.25 * edgeSlope), 0.04, 0.78));

    half3 composed = mix(sampleRgb, glassBody, effectiveTint);
    composed += prismTint * half(fresnelSpec * (isDark > 0.5 ? 0.52 : 0.72));
    composed += half3(1.0h, 1.0h, 1.0h) * half(bodySpec);

    half outAlpha = half(clamp(max(float(baseAlpha), float(effectiveTint)) + fresnelSpec * 0.35, 0.0, 1.0));
    composed = clamp(composed, half3(0.0h, 0.0h, 0.0h), half3(1.0h, 1.0h, 1.0h));
    return half4(composed * outAlpha, outAlpha);
}
"""

internal class CachedRealGlassEffect {
    var width: Float = -1f
    var height: Float = -1f
    var cornerRadiusPx: Float = -1f
    var bevelWidthPx: Float = -1f
    var refractionPower: Float = -1f
    var tintAlpha: Float = -1f
    var isDark: Boolean = true
    var highlightBoost: Float = -1f
    var effect: androidx.compose.ui.graphics.RenderEffect? = null
}

/**
 * Renders the flowing silk caustic wave backdrop used by [AmbientGlassBackdrop] in Liquid mode.
 */
@Composable
internal fun FlowingCausticSilkCanvas(
    canvasColor: Color,
    primaryColor: Color,
    secondaryColor: Color,
    isDark: Boolean,
    timeProvider: () -> Float,
    modifier: Modifier = Modifier
) {
    val isPreview = LocalInspectionMode.current
    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU && !isPreview) {
        val shader = remember {
            runCatching { RuntimeShader(AGSL_CAUSTIC_SILK_BACKDROP_SHADER) }.getOrNull()
        }
        if (shader != null) {
            val brush = remember(shader) { ShaderBrush(shader) }
            Canvas(modifier = modifier.fillMaxSize()) {
                shader.setFloatUniform("resolution", size.width.coerceAtLeast(2f), size.height.coerceAtLeast(2f))
                shader.setFloatUniform("time", timeProvider())
                shader.setFloatUniform("canvasColor", canvasColor.red, canvasColor.green, canvasColor.blue, 1f)
                shader.setFloatUniform("primaryColor", primaryColor.red, primaryColor.green, primaryColor.blue, 1f)
                shader.setFloatUniform("secondaryColor", secondaryColor.red, secondaryColor.green, secondaryColor.blue, 1f)
                shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
                drawRect(brush = brush)
            }
            return
        }
    }

    // Smooth vector ribbon fallback for API < 33 and Studio Previews
    Canvas(
        modifier = modifier
            .fillMaxSize()
            .drawWithCache {
                val diagA = Brush.linearGradient(
                    0.0f to canvasColor,
                    0.32f to primaryColor.copy(alpha = if (isDark) 0.28f else 0.16f),
                    0.62f to secondaryColor.copy(alpha = if (isDark) 0.22f else 0.14f),
                    1.0f to canvasColor
                )
                onDrawBehind {
                    drawRect(brush = diagA)
                }
            }
    ) {}
}

/**
 * Draws the live captured [backdropState] behind the caller's size, refracting and dispersing light
 * along the rounded boundary [shape] on Android 13+ (API 33+) without distorting foreground text/icons.
 */
@Composable
internal fun RealGlassRefractedBackdropOverlay(
    shape: Shape,
    tintAlpha: Float,
    borderHighlight: Boolean,
    refractionPowerDp: Dp = 18.dp,
    bevelWidthDp: Dp = 20.dp,
    dispersion: Float = 0.28f,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    val backdropState = LocalSonoraBackdropState.current ?: return
    val overlayState = LocalSonoraForegroundScrollBackdrop.current
    if (!glass.isLiquid || LocalInspectionMode.current || Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
        return
    }

    val density = LocalDensity.current
    val layoutDirection = LocalLayoutDirection.current
    val shader = remember {
        runCatching { RuntimeShader(AGSL_REAL_GLASS_SHADER) }.getOrNull()
    } ?: return
    val cache = remember { CachedRealGlassEffect() }

    var selfWindowPos by remember { mutableStateOf(Offset.Zero) }
    val refractionPx = with(density) { refractionPowerDp.toPx() }
    val bevelPx = with(density) { bevelWidthDp.toPx() }
    val highlightBoost = if (borderHighlight) 1.25f else 0.85f
    val normalizedTint = when {
        glass.isDark -> (tintAlpha * 1.85f + 0.18f).coerceIn(0.20f, 0.62f)
        else -> (tintAlpha * 1.45f + 0.34f).coerceIn(0.36f, 0.76f)
    }

    androidx.compose.foundation.layout.Box(
        modifier = modifier
            .fillMaxSize()
            .onGloballyPositioned { coords ->
                selfWindowPos = coords.positionInWindow()
            }
            .graphicsLayer {
                clip = true
                this.shape = shape
                val w = size.width
                val h = size.height
                if (w > 4f && h > 4f) {
                    val cornerPx = extractShapeCornerRadiusPx(shape, size, layoutDirection, density)
                    val effectiveBevel = min(bevelPx, min(w, h) * 0.48f)
                    if (cache.effect == null ||
                        cache.width != w ||
                        cache.height != h ||
                        cache.cornerRadiusPx != cornerPx ||
                        cache.bevelWidthPx != effectiveBevel ||
                        cache.refractionPower != refractionPx ||
                        cache.tintAlpha != normalizedTint ||
                        cache.isDark != glass.isDark ||
                        cache.highlightBoost != highlightBoost
                    ) {
                        cache.effect = createRealGlassRenderEffect(
                            shader = shader,
                            width = w,
                            height = h,
                            cornerRadiusPx = cornerPx,
                            bevelWidthPx = effectiveBevel,
                            refractionPower = refractionPx,
                            dispersion = dispersion,
                            tintAlpha = normalizedTint,
                            isDark = glass.isDark,
                            highlightBoost = highlightBoost
                        )
                        cache.width = w
                        cache.height = h
                        cache.cornerRadiusPx = cornerPx
                        cache.bevelWidthPx = effectiveBevel
                        cache.refractionPower = refractionPx
                        cache.tintAlpha = normalizedTint
                        cache.isDark = glass.isDark
                        cache.highlightBoost = highlightBoost
                    }
                    renderEffect = cache.effect
                }
            }
            .drawWithContent {
                // Read animated phase so draw invalidates synchronously when backdrop ribbons drift
                @Suppress("UNUSED_VARIABLE")
                val phase = backdropState.framePhase
                if (backdropState.backdropSize.width > 0 && backdropState.backdropSize.height > 0) {
                    val offsetInBackdrop = selfWindowPos - backdropState.rootWindowOffset
                    translate(left = -offsetInBackdrop.x, top = -offsetInBackdrop.y) {
                        drawLayer(backdropState.layer)
                    }
                }
                if (overlayState != null && overlayState.backdropSize.width > 0 && overlayState.backdropSize.height > 0) {
                    val offsetInOverlay = selfWindowPos - overlayState.rootWindowOffset
                    translate(left = -offsetInOverlay.x, top = -offsetInOverlay.y) {
                        drawLayer(overlayState.layer)
                    }
                }
            }
    )
}

@RequiresApi(Build.VERSION_CODES.TIRAMISU)
private fun createRealGlassRenderEffect(
    shader: RuntimeShader,
    width: Float,
    height: Float,
    cornerRadiusPx: Float,
    bevelWidthPx: Float,
    refractionPower: Float,
    dispersion: Float,
    tintAlpha: Float,
    isDark: Boolean,
    highlightBoost: Float
): androidx.compose.ui.graphics.RenderEffect? = runCatching {
    shader.setFloatUniform("resolution", width, height)
    shader.setFloatUniform("cornerRadiusPx", cornerRadiusPx)
    shader.setFloatUniform("bevelWidthPx", bevelWidthPx)
    shader.setFloatUniform("refractionPower", refractionPower)
    shader.setFloatUniform("dispersion", dispersion)
    shader.setFloatUniform("tintAlpha", tintAlpha)
    shader.setFloatUniform("isDark", if (isDark) 1f else 0f)
    shader.setFloatUniform("highlightBoost", highlightBoost)
    AndroidRenderEffect
        .createRuntimeShaderEffect(shader, "composable")
        .asComposeRenderEffect()
}.getOrNull()

private fun extractShapeCornerRadiusPx(
    shape: Shape,
    size: Size,
    layoutDirection: LayoutDirection,
    density: androidx.compose.ui.unit.Density
): Float {
    return when (val outline = shape.createOutline(size, layoutDirection, density)) {
        is Outline.Rounded -> {
            val r = outline.roundRect.topLeftCornerRadius.x
            if (r > 0f) r else min(size.width, size.height) * 0.5f
        }
        is Outline.Rectangle -> 0f
        is Outline.Generic -> with(density) { 18.dp.toPx() }
    }
}
