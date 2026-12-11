package com.example.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowLeft
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.RestartAlt
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.player.EqBand
import com.example.player.EqPreset
import com.example.player.EqualizerUiState
import com.example.player.SonoraEqualizerEngine
import com.example.ui.components.GlassSurface
import com.example.ui.components.LiquidSegmentedControl
import com.example.ui.components.RealGlassBackdropContainer
import com.example.ui.components.rememberSonoraHaptic
import com.example.ui.theme.LocalSonoraReduceMotion
import com.example.ui.theme.SonoraCrimson
import com.example.ui.theme.SonoraTheme
import com.example.ui.theme.SonoraViolet
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt

@Composable
fun EqualiserScreen(
    state: EqualizerUiState,
    onBack: () -> Unit,
    onToggleEnabled: (Boolean) -> Unit,
    onSelectPreset: (EqPreset) -> Unit,
    onUpdateBand: (Int, Float) -> Unit
) {
    BackHandler(onBack = onBack)

    val glass = SonoraTheme.glassColors
    val performHaptic = rememberSonoraHaptic()

    RealGlassBackdropContainer(
        primaryColor = SonoraCrimson,
        secondaryColor = SonoraViolet,
        backgroundOverlay = {
            if (glass.isDark) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color(0x36040407))
                )
            }
        }
    ) {

        Box(
            modifier = Modifier
                .fillMaxSize()
                .safeDrawingPadding()
        ) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .widthIn(max = 720.dp)
                    .align(Alignment.TopCenter)
                    .testTag("equaliser_screen"),
                contentPadding = PaddingValues(
                    start = 22.dp,
                    end = 22.dp,
                    top = 56.dp,
                    bottom = 44.dp
                )
            ) {
                // Editorial Calligraphy Header & Subtitle matching reference
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 26.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Text(
                            text = "Equaliser",
                            style = MaterialTheme.typography.displaySmall.copy(
                                fontFamily = SonoraTheme.fonts.display,
                                fontWeight = FontWeight.SemiBold,
                                fontSize = 56.sp,
                                lineHeight = 60.sp
                            ),
                            color = glass.textPrimary,
                            textAlign = TextAlign.Center
                        )
                        Text(
                            text = "Keep your headphones on their default sound, and turn off every other equaliser on this phone. Everything here assumes nothing else is shaping the music.",
                            style = MaterialTheme.typography.bodyLarge.copy(
                                fontFamily = SonoraTheme.fonts.headline,
                                fontStyle = FontStyle.Italic,
                                fontSize = 15.sp,
                                lineHeight = 22.sp
                            ),
                            color = glass.textSecondary,
                            textAlign = TextAlign.Center,
                            modifier = Modifier.padding(horizontal = 8.dp)
                        )
                    }
                }

                // Active Tuning Summary + OFF | ON Pill
                item {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 14.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .padding(end = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(2.dp)
                        ) {
                            Text(
                                text = state.selectedPreset.uppercase(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 0.8.sp,
                                color = glass.textPrimary,
                                modifier = Modifier.testTag("eq_active_title")
                            )
                            Text(
                                text = state.selectedDescription,
                                style = MaterialTheme.typography.bodyMedium,
                                color = glass.textSecondary
                            )
                        }

                        LiquidSegmentedControl(
                            options = listOf(false, true),
                            selected = state.enabled,
                            labelOf = { if (it) "ON" else "OFF" },
                            onSelect = { enabled ->
                                performHaptic()
                                onToggleEnabled(enabled)
                            },
                            itemTestTagPrefix = "eq_power",
                            modifier = Modifier.width(126.dp)
                        )
                    }
                }

                // Calibrated Frequency Response Graph (100 • 1K • 10K)
                item {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        CalibratedFrequencyGraph(state = state)

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = if (state.enabled) {
                                    "${state.selectedPreset.uppercase()} active"
                                } else {
                                    "The music as it was mastered"
                                },
                                style = MaterialTheme.typography.bodyMedium.copy(
                                    fontFamily = SonoraTheme.fonts.headline,
                                    fontSize = 13.sp
                                ),
                                color = if (state.enabled) glass.textPrimary else glass.textTertiary
                            )
                            if (state.enabled) {
                                TextButton(
                                    onClick = {
                                        performHaptic()
                                        val flat = EqualizerUiState.PRESETS.first { it.name == "Flat" }
                                        onSelectPreset(flat)
                                        onToggleEnabled(false)
                                    },
                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    modifier = Modifier.testTag("eq_reset_flat")
                                ) {
                                    Icon(
                                        imageVector = Icons.Rounded.RestartAlt,
                                        contentDescription = null,
                                        tint = glass.textSecondary,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text(
                                        text = "Reset",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = glass.textSecondary
                                    )
                                }
                            }
                        }
                        HorizontalDivider(color = glass.divider)
                    }
                }

                // 6 Calibrated Studio Tuning Profiles
                items(EqualizerUiState.STUDIO_TUNINGS, key = { it.name }) { preset ->
                    val isSelected = state.enabled && state.selectedPreset.equals(preset.name, ignoreCase = true)
                    val titleColor by animateColorAsState(
                        targetValue = if (isSelected) Color.White.takeIf { glass.isDark } ?: SonoraCrimson else glass.textPrimary,
                        animationSpec = tween(180),
                        label = "eqRowTitle"
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                performHaptic()
                                onSelectPreset(preset)
                            }
                            .testTag("eq_preset_${preset.name.uppercase().replace(" ", "_")}")
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .minimumInteractiveComponentSize()
                                .padding(vertical = 15.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(
                                modifier = Modifier
                                    .weight(1f)
                                    .padding(end = 12.dp),
                                verticalArrangement = Arrangement.spacedBy(3.dp)
                            ) {
                                Text(
                                    text = preset.name,
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 0.7.sp,
                                    color = titleColor
                                )
                                Text(
                                    text = preset.description,
                                    style = MaterialTheme.typography.bodyMedium.copy(
                                        fontFamily = SonoraTheme.fonts.headline,
                                        fontSize = 14.sp
                                    ),
                                    color = if (isSelected) glass.textPrimary.copy(alpha = 0.85f) else glass.textSecondary
                                )
                            }

                            if (isSelected) {
                                Surface(
                                    shape = CircleShape,
                                    color = SonoraCrimson.copy(alpha = 0.18f),
                                    border = BorderStroke(1.dp, SonoraCrimson)
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                                    ) {
                                        Icon(
                                            imageVector = Icons.Rounded.Check,
                                            contentDescription = "Selected tuning",
                                            tint = SonoraCrimson,
                                            modifier = Modifier.size(14.dp)
                                        )
                                        Text(
                                            text = "ACTIVE",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = SonoraCrimson
                                        )
                                    }
                                }
                            }
                        }
                        HorizontalDivider(color = glass.divider)
                    }
                }

                // Manual 5-Band Studio Fine Calibration Faders
                item {
                    Spacer(modifier = Modifier.height(20.dp))
                    GlassSurface(
                        shape = RoundedCornerShape(22.dp),
                        tintAlpha = 0.10f,
                        borderHighlight = state.enabled,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = "MANUAL 5-BAND TRIM",
                                    style = MaterialTheme.typography.labelMedium,
                                    letterSpacing = 1.4.sp,
                                    color = glass.textSecondary
                                )
                                Text(
                                    text = if (state.selectedPreset == "Custom") "Custom Curve" else state.selectedPreset,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = if (state.enabled) SonoraCrimson else glass.textTertiary
                                )
                            }

                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                state.bands.forEach { band ->
                                    EqualiserBandSlider(
                                        band = band,
                                        enabled = state.enabled,
                                        onValueChange = { levelDb -> onUpdateBand(band.index, levelDb) },
                                        modifier = Modifier.weight(1f)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // Floating Circular Liquid Glass '<' Back Button (Top-Left)
            GlassSurface(
                shape = CircleShape,
                tintAlpha = 0.20f,
                borderHighlight = true,
                elevation = 8.dp,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(horizontal = 16.dp, vertical = 10.dp)
                    .size(48.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack)
                    .testTag("equaliser_back_button")
            ) {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Rounded.KeyboardArrowLeft,
                        contentDescription = "Back",
                        tint = glass.textPrimary,
                        modifier = Modifier.size(26.dp)
                    )
                }
            }
        }
    }
}

@Composable
private fun CalibratedFrequencyGraph(
    state: EqualizerUiState
) {
    val glass = SonoraTheme.glassColors
    val reduceMotion = LocalSonoraReduceMotion.current

    val animatedGains = state.bands.mapIndexed { idx, band ->
        val target = if (state.enabled) band.levelDb else 0f
        animateFloatAsState(
            targetValue = target,
            animationSpec = if (reduceMotion) tween(0) else tween(260, easing = FastOutSlowInEasing),
            label = "eqGraphBand_$idx"
        ).value
    }
    val animatedBands = remember(animatedGains, state.bands) {
        state.bands.mapIndexed { i, b -> b.copy(levelDb = animatedGains.getOrElse(i) { 0f }) }
    }

    val minHz = 25f
    val maxHz = 18000f
    val logMin = log10(minHz)
    val logMax = log10(maxHz)
    fun freqToFrac(hz: Float): Float = ((log10(hz) - logMin) / (logMax - logMin)).coerceIn(0f, 1f)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("eq_frequency_graph"),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(140.dp)
        ) {
            val w = size.width
            val h = size.height
            val padY = 12.dp.toPx()
            val spanY = (h - padY * 2f).coerceAtLeast(1f)
            val zeroY = padY + spanY * 0.5f

            val subtleLine = glass.divider.copy(alpha = if (glass.isDark) 0.45f else 0.55f)
            val zeroAxisColor = if (state.enabled) {
                glass.divider.copy(alpha = 0.75f)
            } else {
                glass.textSecondary.copy(alpha = 0.65f)
            }

            // Horizontal dB lines (+6 dB, 0 dB, -6 dB)
            listOf(0.25f, 0.75f).forEach { yFrac ->
                val y = padY + spanY * yFrac
                drawLine(subtleLine, Offset(0f, y), Offset(w, y), strokeWidth = 1.dp.toPx())
            }
            drawLine(zeroAxisColor, Offset(0f, zeroY), Offset(w, zeroY), strokeWidth = 1.5.dp.toPx())

            // Vertical log-frequency grid lines at 100 Hz, 1K Hz, 10K Hz
            listOf(100f, 1000f, 10000f).forEach { freqHz ->
                val x = freqToFrac(freqHz) * w
                drawLine(subtleLine, Offset(x, 0f), Offset(x, h), strokeWidth = 1.dp.toPx())
            }

            // Continuous calibrated response curve across [25Hz .. 18000Hz]
            val sampleCount = 88
            val pts = (0..sampleCount).map { step ->
                val frac = step.toFloat() / sampleCount.toFloat()
                val freq = 10f.pow(logMin + frac * (logMax - logMin))
                val db = SonoraEqualizerEngine.interpolateGainDbForFreqHz(freq, animatedBands)
                val y = zeroY - (db / 12f).coerceIn(-1f, 1f) * (spanY * 0.48f)
                Offset(frac * w, y)
            }

            if (pts.size >= 2) {
                val strokePath = Path().apply {
                    moveTo(pts.first().x, pts.first().y)
                    for (i in 1 until pts.size) {
                        val prev = pts[i - 1]
                        val curr = pts[i]
                        val midX = (prev.x + curr.x) * 0.5f
                        quadraticTo(prev.x, prev.y, midX, (prev.y + curr.y) * 0.5f)
                    }
                    lineTo(pts.last().x, pts.last().y)
                }

                if (state.enabled) {
                    val fillPath = Path().apply {
                        addPath(strokePath)
                        lineTo(w, zeroY)
                        lineTo(0f, zeroY)
                        close()
                    }
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                SonoraCrimson.copy(alpha = 0.28f),
                                Color.Transparent,
                                SonoraViolet.copy(alpha = 0.16f)
                            )
                        )
                    )
                }

                drawPath(
                    path = strokePath,
                    color = if (state.enabled) glass.textPrimary else glass.textTertiary.copy(alpha = 0.55f),
                    style = Stroke(width = if (state.enabled) 2.4.dp.toPx() else 1.4.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
                )

                // Anchor dots at our 5 calibrated center frequencies
                if (state.enabled) {
                    EqualizerUiState.BAND_FREQUENCIES_HZ.forEachIndexed { idx, freqHz ->
                        val x = freqToFrac(freqHz) * w
                        val db = animatedBands.getOrNull(idx)?.levelDb ?: 0f
                        val y = zeroY - (db / 12f).coerceIn(-1f, 1f) * (spanY * 0.48f)
                        drawCircle(color = SonoraCrimson, radius = 4.dp.toPx(), center = Offset(x, y))
                        drawCircle(color = Color.White, radius = 1.8.dp.toPx(), center = Offset(x, y))
                    }
                }
            }
        }

        // Bottom Frequency Legend aligned to the vertical grid lines (100 • 1K • 10K)
        Box(modifier = Modifier.fillMaxWidth()) {
            val tickLabels = listOf(100f to "100", 1000f to "1K", 10000f to "10K")
            Row(modifier = Modifier.fillMaxWidth()) {
                tickLabels.forEachIndexed { index, (hz, label) ->
                    val frac = freqToFrac(hz)
                    val prevFrac = if (index == 0) 0f else freqToFrac(tickLabels[index - 1].first)
                    Spacer(modifier = Modifier.weight((frac - prevFrac).coerceAtLeast(0.05f)))
                    Text(
                        text = label,
                        style = MaterialTheme.typography.labelSmall.copy(
                            fontFamily = SonoraTheme.fonts.mono,
                            fontSize = 10.sp
                        ),
                        color = glass.textTertiary
                    )
                }
                Spacer(modifier = Modifier.weight((1f - freqToFrac(10000f)).coerceAtLeast(0.05f)))
            }
        }
    }
}

@Composable
private fun EqualiserBandSlider(
    band: EqBand,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val glass = SonoraTheme.glassColors
    var trackHeightPx by remember { mutableFloatStateOf(1f) }
    val normalized = ((band.levelDb + 12f) / 24f).coerceIn(0f, 1f)
    val accent = if (enabled) SonoraCrimson else glass.textTertiary

    fun updateFromY(y: Float) {
        val ratio = (1f - (y / trackHeightPx.coerceAtLeast(1f))).coerceIn(0f, 1f)
        val db = (ratio * 24f) - 12f
        val snapped = (db * 2f).roundToInt() / 2f
        onValueChange(snapped)
    }

    Column(
        modifier = modifier.padding(horizontal = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Text(
            text = if (band.levelDb >= 0f) "+${band.levelDb.roundToInt()}" else "${band.levelDb.roundToInt()}",
            style = MaterialTheme.typography.labelSmall.copy(fontFamily = SonoraTheme.fonts.mono),
            fontWeight = FontWeight.SemiBold,
            color = if (enabled) glass.textPrimary else glass.textTertiary
        )

        Box(
            modifier = Modifier
                .width(44.dp)
                .height(108.dp)
                .onSizeChanged { trackHeightPx = it.height.toFloat().coerceAtLeast(1f) }
                .pointerInput(band.index) {
                    detectTapGestures { offset -> updateFromY(offset.y) }
                }
                .pointerInput(band.index) {
                    detectVerticalDragGestures { change, _ ->
                        change.consume()
                        updateFromY(change.position.y)
                    }
                }
                .testTag("eq_band_${band.index}"),
            contentAlignment = Alignment.Center
        ) {
            Canvas(modifier = Modifier.fillMaxSize()) {
                val cx = size.width / 2f
                val pad = 12f
                val topY = pad
                val bottomY = size.height - pad
                val span = (bottomY - topY).coerceAtLeast(1f)
                val midY = topY + span * 0.5f
                val thumbY = bottomY - normalized * span

                drawLine(glass.chipFill, Offset(cx, topY), Offset(cx, bottomY), strokeWidth = 8.5f, cap = StrokeCap.Round)
                drawLine(accent, Offset(cx, midY), Offset(cx, thumbY), strokeWidth = 8.5f, cap = StrokeCap.Round)
                drawCircle(color = accent, radius = 13f, center = Offset(cx, thumbY))
                drawCircle(color = Color.White, radius = 6f, center = Offset(cx, thumbY))
            }
        }

        Text(
            text = band.label,
            style = MaterialTheme.typography.labelSmall,
            color = glass.textSecondary,
            maxLines = 1
        )
    }
}
