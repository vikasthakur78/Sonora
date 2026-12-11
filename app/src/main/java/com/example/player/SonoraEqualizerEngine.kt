package com.example.player

import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import com.example.data.SavedEqualizerConfig
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import java.nio.ByteBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.math.tanh

data class EqBand(
    val index: Int,
    val label: String,
    val levelDb: Float
)

data class EqPreset(
    val name: String,
    val bandLevelsDb: List<Float>,
    val description: String = ""
)

data class EqualizerUiState(
    val enabled: Boolean = false,
    val selectedPreset: String = "BASS",
    val selectedDescription: String = "Weight underneath, nothing else moved",
    val bands: List<EqBand> = DEFAULT_BANDS,
    val dspAttached: Boolean = false,
    val calibrationStatus: String = "The music as it was mastered"
) {
    companion object {
        val BAND_LABELS = listOf("60Hz", "230Hz", "910Hz", "3.6kHz", "14kHz")
        val BAND_FREQUENCIES_HZ = floatArrayOf(60f, 230f, 910f, 3600f, 14000f)
        val DEFAULT_BANDS = BAND_LABELS.mapIndexed { idx, label -> EqBand(idx, label, 0f) }

        val STUDIO_TUNINGS = listOf(
            EqPreset(
                name = "BASS",
                bandLevelsDb = listOf(5.5f, 2.5f, 0.0f, 0.0f, 0.0f),
                description = "Weight underneath, nothing else moved"
            ),
            EqPreset(
                name = "WARM",
                bandLevelsDb = listOf(3.0f, 4.0f, 1.0f, -1.5f, -3.5f),
                description = "A fuller body and a softer top"
            ),
            EqPreset(
                name = "VOCAL",
                bandLevelsDb = listOf(-1.5f, 1.5f, 4.5f, 3.5f, 1.0f),
                description = "Voices brought forward"
            ),
            EqPreset(
                name = "BRIGHT",
                bandLevelsDb = listOf(-0.5f, 0.0f, 1.5f, 4.0f, 5.5f),
                description = "More air and detail"
            ),
            EqPreset(
                name = "QUIET ROOM",
                bandLevelsDb = listOf(4.5f, 1.5f, -1.5f, 2.0f, 4.5f),
                description = "Bass and treble lifted, for listening low"
            ),
            EqPreset(
                name = "LATE NIGHT",
                bandLevelsDb = listOf(2.5f, 1.5f, 0.5f, -1.5f, -3.5f),
                description = "Easier on the ears"
            )
        )

        val PRESETS = STUDIO_TUNINGS + listOf(
            EqPreset("Flat", listOf(0f, 0f, 0f, 0f, 0f), "The music as it was mastered"),
            EqPreset("Spatial", listOf(3.5f, 1.5f, -0.5f, 2.5f, 4.0f), "Wider stereo stage and clarity"),
            EqPreset("Bass Boost", listOf(7.0f, 4.5f, 0f, 1.0f, 1.5f), "Maximum low-end sub punch")
        )

        fun descriptionFor(presetName: String): String {
            return when {
                presetName.equals("Custom", ignoreCase = true) ->
                    "Custom 5-band room and headphone curve"
                else -> PRESETS.firstOrNull { it.name.equals(presetName, ignoreCase = true) }?.description
                    ?: STUDIO_TUNINGS.first().description
            }
        }
    }
}

private data class BiquadCoeffs(
    val b0: Double,
    val b1: Double,
    val b2: Double,
    val a1: Double,
    val a2: Double
) {
    companion object {
        val IDENTITY = BiquadCoeffs(1.0, 0.0, 0.0, 0.0, 0.0)
    }
}

private data class FilterBankSnapshot(
    val active: Boolean,
    val preampGain: Double,
    val bands: List<BiquadCoeffs>
)

/**
 * Real-time calibrated 5-band IIR Biquad DSP AudioProcessor running directly inside ExoPlayer's
 * audio pipeline. Eliminates OS AudioFlinger EffectBundle mute bugs on emulators and devices,
 * ensures instant glitch-free preset switching, and guarantees non-zero output with soft headroom.
 */
@OptIn(UnstableApi::class)
class SonoraEqAudioProcessor : BaseAudioProcessor() {
    private val bandCount = EqualizerUiState.BAND_FREQUENCIES_HZ.size
    private val maxChannels = 8

    @Volatile
    private var configuredEnabled: Boolean = false

    @Volatile
    private var configuredBandsDb: FloatArray = FloatArray(bandCount)

    @Volatile
    private var snapshot: FilterBankSnapshot = FilterBankSnapshot(
        active = false,
        preampGain = 1.0,
        bands = List(bandCount) { BiquadCoeffs.IDENTITY }
    )

    private var currentSampleRate: Int = 44100
    // Direct Form II Transposed delay elements: [bandIndex * maxChannels + ch]
    private val z1 = DoubleArray(bandCount * maxChannels)
    private val z2 = DoubleArray(bandCount * maxChannels)

    @Synchronized
    fun updateConfig(enabled: Boolean, bandLevelsDb: List<Float>) {
        configuredEnabled = enabled
        val copy = FloatArray(bandCount) { i ->
            val v = bandLevelsDb.getOrElse(i) { 0f }
            if (v.isFinite()) v.coerceIn(-12f, 12f) else 0f
        }
        configuredBandsDb = copy
        rebuildSnapshotLocked(currentSampleRate)
    }

    override fun onConfigure(inputAudioFormat: AudioFormat): AudioFormat {
        val supported = (inputAudioFormat.encoding == C.ENCODING_PCM_16BIT ||
            inputAudioFormat.encoding == C.ENCODING_PCM_FLOAT) &&
            inputAudioFormat.channelCount in 1..maxChannels &&
            inputAudioFormat.sampleRate > 0
        if (!supported) {
            return AudioFormat.NOT_SET
        }
        synchronized(this) {
            currentSampleRate = inputAudioFormat.sampleRate
            z1.fill(0.0)
            z2.fill(0.0)
            rebuildSnapshotLocked(currentSampleRate)
        }
        return inputAudioFormat
    }

    override fun onFlush() {
        z1.fill(0.0)
        z2.fill(0.0)
    }

    override fun onReset() {
        z1.fill(0.0)
        z2.fill(0.0)
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val remaining = inputBuffer.remaining()
        if (remaining == 0) return

        val out = replaceOutputBuffer(remaining)
        val snap = snapshot
        if (!snap.active) {
            out.put(inputBuffer)
            out.flip()
            return
        }

        val channels = inputAudioFormat.channelCount.coerceIn(1, maxChannels)
        val bands = snap.bands
        val preamp = snap.preampGain

        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> {
                var ch = 0
                while (inputBuffer.remaining() >= 2) {
                    val sampleNorm = inputBuffer.getShort().toDouble() / 32768.0
                    val processed = processSample(sampleNorm * preamp, ch, bands)
                    val limited = if (abs(processed) > 0.94) tanh(processed) else processed
                    val outShort = (limited.coerceIn(-1.0, 1.0) * 32767.0).roundToInt().coerceIn(-32768, 32767).toShort()
                    out.putShort(outShort)
                    ch++
                    if (ch >= channels) ch = 0
                }
                while (inputBuffer.hasRemaining()) {
                    out.put(inputBuffer.get())
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                var ch = 0
                while (inputBuffer.remaining() >= 4) {
                    val raw = inputBuffer.getFloat()
                    val safe = if (raw.isFinite()) raw.toDouble() else 0.0
                    val processed = processSample(safe * preamp, ch, bands)
                    val limited = if (abs(processed) > 0.94) tanh(processed) else processed
                    out.putFloat(limited.coerceIn(-1.0, 1.0).toFloat())
                    ch++
                    if (ch >= channels) ch = 0
                }
                while (inputBuffer.hasRemaining()) {
                    out.put(inputBuffer.get())
                }
            }
            else -> out.put(inputBuffer)
        }
        out.flip()
    }

    private fun processSample(input: Double, channel: Int, bands: List<BiquadCoeffs>): Double {
        var x = if (input.isFinite()) input else 0.0
        for (b in 0 until bandCount) {
            val c = bands[b]
            val idx = b * maxChannels + channel
            val y = c.b0 * x + z1[idx]
            val nextZ1 = c.b1 * x - c.a1 * y + z2[idx]
            val nextZ2 = c.b2 * x - c.a2 * y
            if (y.isFinite() && nextZ1.isFinite() && nextZ2.isFinite()) {
                z1[idx] = nextZ1
                z2[idx] = nextZ2
                x = y
            } else {
                z1[idx] = 0.0
                z2[idx] = 0.0
            }
        }
        return x
    }

    private fun rebuildSnapshotLocked(sampleRate: Int) {
        if (!configuredEnabled || sampleRate <= 0) {
            snapshot = FilterBankSnapshot(
                active = false,
                preampGain = 1.0,
                bands = List(bandCount) { BiquadCoeffs.IDENTITY }
            )
            return
        }
        val dbs = configuredBandsDb
        val hasNonZero = dbs.any { abs(it) >= 0.05f }
        if (!hasNonZero) {
            snapshot = FilterBankSnapshot(
                active = false,
                preampGain = 1.0,
                bands = List(bandCount) { BiquadCoeffs.IDENTITY }
            )
            return
        }

        val maxPositiveDb = dbs.maxOrNull()?.coerceAtLeast(0f) ?: 0f
        // Gentle headroom attenuation so +7 dB bass boosts retain punch without clipping or zeroing
        val preamp = 10.0.pow(-(0.35 * maxPositiveDb) / 20.0).coerceIn(0.45, 1.0)
        val coeffs = EqualizerUiState.BAND_FREQUENCIES_HZ.mapIndexed { idx, hz ->
            val gainDb = dbs.getOrElse(idx) { 0f }.toDouble()
            val nyquistSafeHz = hz.toDouble().coerceIn(25.0, sampleRate * 0.44)
            when (idx) {
                0 -> lowShelfCoeffs(sampleRate.toDouble(), nyquistSafeHz, gainDb, q = 0.707)
                bandCount - 1 -> highShelfCoeffs(sampleRate.toDouble(), nyquistSafeHz, gainDb, q = 0.707)
                else -> peakingCoeffs(sampleRate.toDouble(), nyquistSafeHz, gainDb, q = 1.05)
            }
        }
        snapshot = FilterBankSnapshot(
            active = true,
            preampGain = preamp,
            bands = coeffs
        )
    }

    private fun peakingCoeffs(fs: Double, f0: Double, gainDb: Double, q: Double): BiquadCoeffs {
        if (abs(gainDb) < 0.05) return BiquadCoeffs.IDENTITY
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f0 / fs
        val sinW = sin(w0)
        val cosW = cos(w0)
        val alpha = sinW / (2.0 * q)

        val b0 = 1.0 + alpha * a
        val b1 = -2.0 * cosW
        val b2 = 1.0 - alpha * a
        val a0 = 1.0 + alpha / a
        val a1 = -2.0 * cosW
        val a2 = 1.0 - alpha / a
        return normalize(b0, b1, b2, a0, a1, a2)
    }

    private fun lowShelfCoeffs(fs: Double, f0: Double, gainDb: Double, q: Double): BiquadCoeffs {
        if (abs(gainDb) < 0.05) return BiquadCoeffs.IDENTITY
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f0 / fs
        val sinW = sin(w0)
        val cosW = cos(w0)
        val alpha = sinW / (2.0 * q)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val b0 = a * ((a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha)
        val b1 = 2.0 * a * ((a - 1.0) - (a + 1.0) * cosW)
        val b2 = a * ((a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha)
        val a0 = (a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha
        val a1 = -2.0 * ((a - 1.0) + (a + 1.0) * cosW)
        val a2 = (a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha
        return normalize(b0, b1, b2, a0, a1, a2)
    }

    private fun highShelfCoeffs(fs: Double, f0: Double, gainDb: Double, q: Double): BiquadCoeffs {
        if (abs(gainDb) < 0.05) return BiquadCoeffs.IDENTITY
        val a = 10.0.pow(gainDb / 40.0)
        val w0 = 2.0 * PI * f0 / fs
        val sinW = sin(w0)
        val cosW = cos(w0)
        val alpha = sinW / (2.0 * q)
        val twoSqrtAAlpha = 2.0 * sqrt(a) * alpha

        val b0 = a * ((a + 1.0) + (a - 1.0) * cosW + twoSqrtAAlpha)
        val b1 = -2.0 * a * ((a - 1.0) + (a + 1.0) * cosW)
        val b2 = a * ((a + 1.0) + (a - 1.0) * cosW - twoSqrtAAlpha)
        val a0 = (a + 1.0) - (a - 1.0) * cosW + twoSqrtAAlpha
        val a1 = 2.0 * ((a - 1.0) - (a + 1.0) * cosW)
        val a2 = (a + 1.0) - (a - 1.0) * cosW - twoSqrtAAlpha
        return normalize(b0, b1, b2, a0, a1, a2)
    }

    private fun normalize(
        b0: Double,
        b1: Double,
        b2: Double,
        a0: Double,
        a1: Double,
        a2: Double
    ): BiquadCoeffs {
        if (abs(a0) < 1e-12) return BiquadCoeffs.IDENTITY
        val inv = 1.0 / a0
        val out = BiquadCoeffs(b0 * inv, b1 * inv, b2 * inv, a1 * inv, a2 * inv)
        return if (out.b0.isFinite() && out.b1.isFinite() && out.b2.isFinite() &&
            out.a1.isFinite() && out.a2.isFinite()
        ) {
            out
        } else {
            BiquadCoeffs.IDENTITY
        }
    }
}

object SonoraEqualizerEngine {
    val audioProcessor = SonoraEqAudioProcessor()

    private val _state = MutableStateFlow(EqualizerUiState())
    val state: StateFlow<EqualizerUiState> = _state.asStateFlow()

    private var attachedSessionId: Int = 0

    @Synchronized
    fun attachAudioSession(audioSessionId: Int) {
        if (audioSessionId <= 0) return
        attachedSessionId = audioSessionId
        pushToProcessor(_state.value)
        _state.update {
            it.copy(
                dspAttached = it.enabled,
                calibrationStatus = calibratedCaption(it)
            )
        }
    }

    @Synchronized
    fun restoreConfig(config: SavedEqualizerConfig) {
        val safePresetName = config.presetName.ifBlank { "BASS" }
        val bands = EqualizerUiState.BAND_LABELS.mapIndexed { idx, label ->
            val raw = config.bandLevelsDb.getOrElse(idx) { 0f }
            val safe = if (raw.isFinite()) raw.coerceIn(-12f, 12f) else 0f
            EqBand(index = idx, label = label, levelDb = safe)
        }
        val next = _state.value.copy(
            enabled = config.enabled,
            selectedPreset = safePresetName,
            selectedDescription = EqualizerUiState.descriptionFor(safePresetName),
            bands = bands,
            dspAttached = config.enabled && attachedSessionId > 0
        ).let { s ->
            s.copy(calibrationStatus = calibratedCaption(s))
        }
        _state.value = next
        pushToProcessor(next)
    }

    @Synchronized
    fun setEnabled(enabled: Boolean): SavedEqualizerConfig {
        val current = _state.value
        val activePreset = current.selectedPreset
        val resolvedBands = if (enabled && current.bands.all { it.levelDb == 0f } && !activePreset.equals("Flat", true)) {
            val presetObj = EqualizerUiState.PRESETS.firstOrNull { it.name.equals(activePreset, true) }
            if (presetObj != null) {
                EqualizerUiState.BAND_LABELS.mapIndexed { idx, label ->
                    EqBand(idx, label, presetObj.bandLevelsDb.getOrElse(idx) { 0f })
                }
            } else current.bands
        } else {
            current.bands
        }

        val next = current.copy(
            enabled = enabled,
            bands = resolvedBands,
            selectedDescription = EqualizerUiState.descriptionFor(activePreset),
            dspAttached = enabled
        ).let { s ->
            s.copy(calibrationStatus = calibratedCaption(s))
        }
        _state.value = next
        pushToProcessor(next)
        return toSavedConfig(next)
    }

    @Synchronized
    fun selectPreset(preset: EqPreset): SavedEqualizerConfig {
        val bands = EqualizerUiState.BAND_LABELS.mapIndexed { idx, label ->
            val raw = preset.bandLevelsDb.getOrElse(idx) { 0f }
            val safe = if (raw.isFinite()) raw.coerceIn(-12f, 12f) else 0f
            EqBand(idx, label, safe)
        }
        val desc = preset.description.ifBlank { EqualizerUiState.descriptionFor(preset.name) }
        val next = _state.value.copy(
            enabled = true,
            selectedPreset = preset.name,
            selectedDescription = desc,
            bands = bands,
            dspAttached = true
        ).let { s ->
            s.copy(calibrationStatus = calibratedCaption(s))
        }
        _state.value = next
        pushToProcessor(next)
        return toSavedConfig(next)
    }

    @Synchronized
    fun updateBand(bandIndex: Int, levelDb: Float): SavedEqualizerConfig {
        val safeDb = if (levelDb.isFinite()) levelDb.coerceIn(-12f, 12f) else 0f
        val updatedBands = _state.value.bands.map { band ->
            if (band.index == bandIndex) band.copy(levelDb = safeDb) else band
        }
        val next = _state.value.copy(
            enabled = true,
            selectedPreset = "Custom",
            selectedDescription = EqualizerUiState.descriptionFor("Custom"),
            bands = updatedBands,
            dspAttached = true
        ).let { s ->
            s.copy(calibrationStatus = calibratedCaption(s))
        }
        _state.value = next
        pushToProcessor(next)
        return toSavedConfig(next)
    }

    private fun pushToProcessor(state: EqualizerUiState) {
        audioProcessor.updateConfig(
            enabled = state.enabled,
            bandLevelsDb = state.bands.map { it.levelDb }
        )
    }

    private fun toSavedConfig(state: EqualizerUiState): SavedEqualizerConfig =
        SavedEqualizerConfig(
            enabled = state.enabled,
            presetName = state.selectedPreset,
            bandLevelsDb = state.bands.map { it.levelDb }
        )

    /**
     * Log-frequency calibrated band interpolation against our 5 frequency anchors [60, 230, 910, 3600, 14000 Hz].
     */
    internal fun interpolateGainDbForFreqHz(freqHz: Float, bands: List<EqBand>): Float {
        if (bands.isEmpty()) return 0f
        val anchors = EqualizerUiState.BAND_FREQUENCIES_HZ
        val safeFreq = freqHz.coerceIn(anchors.first(), anchors.last())
        val targetLog = log10(safeFreq.toDouble())
        for (i in 0 until anchors.lastIndex) {
            val f0 = anchors[i]
            val f1 = anchors[i + 1]
            if (safeFreq <= f1 || i == anchors.lastIndex - 1) {
                val log0 = log10(f0.toDouble())
                val log1 = log10(f1.toDouble())
                val t = ((targetLog - log0) / (log1 - log0).coerceAtLeast(1e-6)).toFloat().coerceIn(0f, 1f)
                val g0 = bands.getOrNull(i)?.levelDb ?: 0f
                val g1 = bands.getOrNull(i + 1)?.levelDb ?: g0
                return (g0 + (g1 - g0) * t).coerceIn(-12f, 12f)
            }
        }
        return bands.lastOrNull()?.levelDb ?: 0f
    }

    private fun calibratedCaption(state: EqualizerUiState): String {
        if (!state.enabled) return "The music as it was mastered"
        return "${state.selectedPreset.uppercase()} active • ${state.selectedDescription}"
    }

    @Synchronized
    fun releaseDsp() {
        attachedSessionId = 0
        _state.update {
            it.copy(
                dspAttached = false,
                calibrationStatus = if (it.enabled) calibratedCaption(it) else "The music as it was mastered"
            )
        }
    }
}
