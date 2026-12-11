package com.example.player

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.view.TextureView
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import com.example.data.ExtractedAudioStream
import com.example.data.FullTrackVideoResolver
import com.example.data.YouTubeApiService
import com.example.data.YouTubeAudioExtractor
import com.example.data.YouTubeMusicServerStatus
import com.example.model.ImportedTrack
import com.example.model.SonoraSettings
import com.google.common.util.concurrent.ListenableFuture
import com.google.common.util.concurrent.MoreExecutors
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

enum class SleepTimerMode {
    OFF,
    AFTER_SONG,
    DURATION
}

data class PlaybackUiState(
    val currentTrack: ImportedTrack? = null,
    val queue: List<ImportedTrack> = emptyList(),
    val upNextTracks: List<ImportedTrack> = emptyList(),
    val currentQueueIndex: Int = 0,
    val isPlaying: Boolean = false,
    val isResolvingStream: Boolean = false,
    val positionMs: Long = 0L,
    val durationMs: Long = 0L,
    val shuffleEnabled: Boolean = false,
    val repeatMode: Int = Player.REPEAT_MODE_OFF,
    val playbackSpeed: Float = 1.0f,
    val streamSourceLabel: String? = null,
    val playbackNotice: String? = null,
    val hasVideoAvailable: Boolean = false,
    val isVideoRendered: Boolean = false,
    val videoWidth: Int = 0,
    val videoHeight: Int = 0,
    val sleepTimerMode: SleepTimerMode = SleepTimerMode.OFF,
    val sleepTimerRemainingMs: Long = 0L
) {
    val hasActiveTrack: Boolean
        get() = currentTrack != null
    val activeTitle: String
        get() = currentTrack?.title ?: ""
    val activeArtist: String
        get() = currentTrack?.artist ?: ""
    val activeAlbum: String
        get() = currentTrack?.album ?: ""
}

class SonoraPlayerManager(
    context: Context,
    private val youTubeAudioExtractor: YouTubeAudioExtractor = YouTubeAudioExtractor(),
    private val fullTrackVideoResolver: FullTrackVideoResolver = FullTrackVideoResolver(),
    private val youTubeApiService: YouTubeApiService = YouTubeApiService()
) {
    var onTrackPlaybackStarted: ((ImportedTrack) -> Unit)? = null
    private val appContext = context.applicationContext
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
    private var controllerFuture: ListenableFuture<MediaController>? = null
    private var mediaController: MediaController? = null
    private var positionTickerJob: Job? = null
    private var playJob: Job? = null
    private var videoLookupJob: Job? = null
    private var trackLookup: Map<String, ImportedTrack> = emptyMap()

    private var originalQueue: List<ImportedTrack> = emptyList()
    private var activeQueue: List<ImportedTrack> = emptyList()
    private var currentQueueIndex: Int = 0
    private var shuffleEnabledState: Boolean = false
    private var fallbackAttemptCount: Int = 0
    private var activeStreamUrl: String? = null
    private var activeAdaptiveVideoUrl: String? = null
    private var lastEndedHandledTrackId: String? = null
    private var currentSettings: SonoraSettings = SonoraSettings()
    private var autoTransitioningTrackId: String? = null
    private var trackStartedElapsedMs: Long = 0L
    private var prefetchJob: Job? = null
    private var radioTopUpJob: Job? = null
    private var radioSeededTrackId: String? = null
    private var sleepTimerDeadlineMs: Long = 0L
    private var prefetchedForTrackId: String? = null
    private var boundVideoTextureView: TextureView? = null
    private var activeTrackStreams: ActiveTrackStreams? = null

    @Volatile
    private var isExtractingTrack: Boolean = false

    private val _state = MutableStateFlow(PlaybackUiState())
    val state: StateFlow<PlaybackUiState> = _state.asStateFlow()
    val youTubeMusicServerStatus: StateFlow<YouTubeMusicServerStatus> = youTubeAudioExtractor.serverStatus

    private val transportHandler = object : SonoraSessionTransportBridge.Handler {
        override fun canSkipNext(): Boolean {
            if (activeQueue.size <= 1) return false
            val repeat = _state.value.repeatMode
            return currentQueueIndex < activeQueue.lastIndex || repeat == Player.REPEAT_MODE_ALL
        }

        override fun canSkipPrevious(): Boolean {
            if (activeQueue.size <= 1) return false
            val repeat = _state.value.repeatMode
            return currentQueueIndex > 0 || repeat == Player.REPEAT_MODE_ALL
        }

        override fun onSkipNext() {
            scope.launch(Dispatchers.Main.immediate) {
                skipNext()
            }
        }

        override fun onSkipPrevious() {
            scope.launch(Dispatchers.Main.immediate) {
                skipPrevious()
            }
        }
    }

    init {
        SonoraSessionTransportBridge.handler = transportHandler
    }

    private data class ActiveTrackStreams(
        val trackId: String,
        val audioStream: ExtractedAudioStream,
        val videoStream: ExtractedAudioStream?
    )

    internal data class ResolvedPlayableStream(
        val url: String,
        val mimeType: String,
        val durationMs: Long,
        val sourceLabel: String,
        val adaptiveVideoUrl: String? = null,
        val hasVideo: Boolean = false,
        val extractedStream: ExtractedAudioStream? = null
    )

    private val playerListener = object : Player.Listener {
        override fun onIsPlayingChanged(isPlaying: Boolean) {
            val controller = mediaController
            val buffering = isExtractingTrack ||
                (controller?.playbackState == Player.STATE_BUFFERING && controller.playWhenReady)
            _state.update {
                it.copy(
                    isPlaying = isPlaying,
                    isResolvingStream = if (isPlaying) false else buffering
                )
            }
            if (isPlaying) startTicker() else stopTicker()
        }

        override fun onPlayWhenReadyChanged(playWhenReady: Boolean, reason: Int) {
            if (isExtractingTrack) return
            val controller = mediaController ?: return
            if (!playWhenReady && controller.playbackState != Player.STATE_ENDED) {
                _state.update { it.copy(isResolvingStream = false) }
            }
        }

        override fun onMediaItemTransition(mediaItem: MediaItem?, reason: Int) {
            val trackId = mediaItem?.mediaId ?: return
            val track = trackLookup[trackId]
            val idx = activeQueue.indexOfFirst { it.trackId == trackId }
            if (idx >= 0) currentQueueIndex = idx
            val controller = mediaController
            val buffering = isExtractingTrack ||
                (controller?.playbackState == Player.STATE_BUFFERING && controller.playWhenReady)
            val repeatMode = _state.value.repeatMode
            val sameTrack = _state.value.currentTrack?.trackId == trackId
            _state.update {
                it.copy(
                    currentTrack = track,
                    queue = activeQueue,
                    currentQueueIndex = currentQueueIndex,
                    upNextTracks = computeUpNextTracks(activeQueue, currentQueueIndex, repeatMode),
                    isResolvingStream = buffering,
                    positionMs = if (sameTrack) it.positionMs else 0L,
                    streamSourceLabel = if (sameTrack) {
                        it.streamSourceLabel
                    } else if (track?.sourcePlatform == "LOCAL") {
                        "ON THIS PHONE"
                    } else {
                        "YOUTUBE MUSIC SERVER"
                    },
                    hasVideoAvailable = if (sameTrack) it.hasVideoAvailable else false,
                    isVideoRendered = if (sameTrack) it.isVideoRendered else false,
                    durationMs = controller?.duration?.takeIf { d -> d > 0 }
                        ?: track?.durationMs?.takeIf { d -> d > 0 }
                        ?: 180_000L
                )
            }
        }

        override fun onVideoSizeChanged(videoSize: VideoSize) {
            if (videoSize.width > 0 && videoSize.height > 0) {
                _state.update {
                    it.copy(
                        videoWidth = videoSize.width,
                        videoHeight = videoSize.height
                    )
                }
            }
        }

        override fun onRenderedFirstFrame() {
            if (boundVideoTextureView != null && shouldDisplayVideo()) {
                _state.update { it.copy(isVideoRendered = true) }
            }
        }

        override fun onPlaybackStateChanged(playbackState: Int) {
            val controller = mediaController ?: return
            val dur = controller.duration
            when (playbackState) {
                Player.STATE_BUFFERING -> {
                    if (controller.playWhenReady || isExtractingTrack) {
                        _state.update {
                            it.copy(
                                isResolvingStream = true,
                                durationMs = if (dur > 0) dur else it.durationMs
                            )
                        }
                    }
                }
                Player.STATE_READY -> {
                    if (isExtractingTrack) return
                    val nowPlaying = controller.isPlaying
                    if (controller.playWhenReady && !nowPlaying) {
                        controller.play()
                    }
                    _state.update {
                        it.copy(
                            isResolvingStream = !nowPlaying && controller.playWhenReady,
                            isPlaying = nowPlaying,
                            durationMs = if (dur > 0) dur else it.durationMs
                        )
                    }
                    scheduleNextTrackPrefetch()
                }
                Player.STATE_ENDED -> {
                    stopTicker()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isResolvingStream = false,
                            positionMs = dur.takeIf { d -> d > 0 } ?: it.durationMs
                        )
                    }
                    advanceQueueOnEnded()
                }
                Player.STATE_IDLE -> {
                    stopTicker()
                    _state.update {
                        it.copy(
                            isPlaying = false,
                            isResolvingStream = isExtractingTrack
                        )
                    }
                }
            }
        }

        override fun onPlayerError(error: PlaybackException) {
            stopTicker()
            val current = _state.value.currentTrack ?: return
            activeStreamUrl?.let { youTubeAudioExtractor.invalidateStreamUrl(it) }
            activeAdaptiveVideoUrl?.let { youTubeAudioExtractor.invalidateStreamUrl(it) }
            if (fallbackAttemptCount < 2) {
                fallbackAttemptCount++
                recoverFromStreamError(current)
                return
            }
            _state.update {
                it.copy(
                    isPlaying = false,
                    isResolvingStream = false,
                    isVideoRendered = false,
                    playbackNotice = if (youTubeAudioExtractor.wasBotBlockedRecently()) {
                        buildPlaybackUnavailableNotice(current)
                    } else {
                        "Could not stream \"${current.title}\" from YouTube Music server: ${error.errorCodeName}"
                    }
                )
            }
        }

        override fun onShuffleModeEnabledChanged(shuffleModeEnabled: Boolean) {
            if (shuffleEnabledState != shuffleModeEnabled) {
                applyShuffleMode(shuffleModeEnabled)
            }
        }

        override fun onRepeatModeChanged(repeatMode: Int) {
            _state.update {
                it.copy(
                    repeatMode = repeatMode,
                    upNextTracks = computeUpNextTracks(activeQueue, currentQueueIndex, repeatMode)
                )
            }
        }
    }

    fun connect() {
        SonoraSessionTransportBridge.handler = transportHandler
        if (controllerFuture != null) return
        scope.launch(Dispatchers.IO) {
            runCatching { youTubeAudioExtractor.warmUp() }
            runCatching { youTubeAudioExtractor.checkServerAvailability() }
        }
        val sessionToken = SessionToken(
            appContext,
            ComponentName(appContext, SonoraPlaybackService::class.java)
        )
        val future = MediaController.Builder(appContext, sessionToken).buildAsync()
        controllerFuture = future
        future.addListener({
            runCatching {
                val controller = future.get()
                mediaController = controller
                controller.addListener(playerListener)
                syncFromController(controller)
            }
        }, MoreExecutors.directExecutor())
    }

    suspend fun checkYouTubeMusicServer(): YouTubeMusicServerStatus =
        youTubeAudioExtractor.checkServerAvailability()

    fun bindVideoTextureView(textureView: TextureView?) {
        val previous = boundVideoTextureView
        val controller = mediaController
        if (textureView == null) {
            if (previous != null) {
                controller?.clearVideoTextureView(previous)
            }
            boundVideoTextureView = null
            _state.update { it.copy(isVideoRendered = false) }
            return
        }
        if (previous !== textureView && previous != null) {
            controller?.clearVideoTextureView(previous)
        }
        boundVideoTextureView = textureView
        if (shouldDisplayVideo()) {
            controller?.setVideoTextureView(textureView)
        } else {
            controller?.clearVideoTextureView(textureView)
        }
    }

    private fun shouldDisplayVideo(): Boolean =
        currentSettings.songVideoEnabled &&
            !currentSettings.dataSaverEnabled &&
            _state.value.hasVideoAvailable

    private fun scheduleNextTrackPrefetch() {
        val currentId = _state.value.currentTrack?.trackId ?: return
        val nextTrack = _state.value.upNextTracks.firstOrNull() ?: return
        if (nextTrack.sourcePlatform == "LOCAL" || prefetchedForTrackId == nextTrack.trackId) return
        prefetchJob?.cancel()
        prefetchJob = scope.launch(Dispatchers.IO) {
            delay(1_200L)
            if (_state.value.currentTrack?.trackId != currentId) return@launch
            prefetchedForTrackId = nextTrack.trackId
            runCatching {
                val directId = fullTrackVideoResolver.extractDirectIdSync(nextTrack)
                val ids = if (directId != null) listOf(directId) else fullTrackVideoResolver.resolveCandidates(nextTrack)
                if (ids.isNotEmpty()) {
                    youTubeAudioExtractor.extractAudioStream(videoIds = ids, allowHls = true)
                }
            }
        }
    }

    fun updateTrackLookup(tracks: Map<String, ImportedTrack>) {
        trackLookup = trackLookup + tracks
    }

    fun updateSettings(settings: SonoraSettings) {
        val previous = currentSettings
        currentSettings = settings
        if (settings.crossfadeSeconds == 0 && !settings.automixEnabled &&
            (previous.crossfadeSeconds > 0 || previous.automixEnabled)
        ) {
            mediaController?.volume = 1.0f
        }
        val wasVideoDesired = previous.songVideoEnabled && !previous.dataSaverEnabled
        val nowVideoDesired = settings.songVideoEnabled && !settings.dataSaverEnabled
        if (wasVideoDesired != nowVideoDesired) {
            handleVideoPreferenceToggled(nowVideoDesired)
        }
    }

    private fun handleVideoPreferenceToggled(videoDesired: Boolean) {
        val currentTrack = _state.value.currentTrack ?: return
        if (currentTrack.sourcePlatform == "LOCAL") return
        val streams = activeTrackStreams?.takeIf { it.trackId == currentTrack.trackId } ?: return
        val controller = mediaController

        if (videoDesired) {
            if (streams.videoStream != null) {
                val chosen = selectPlaybackSpec(
                    audioStream = streams.audioStream,
                    videoStream = streams.videoStream,
                    videoDesired = true
                )
                scope.launch {
                    swapActiveMediaStream(
                        track = currentTrack,
                        resolved = chosen,
                        seekPositionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs,
                        shouldPlay = controller?.playWhenReady ?: _state.value.isPlaying
                    )
                }
            } else {
                launchMusicVideoLookupIfNeeded(currentTrack, streams.audioStream)
            }
        } else {
            boundVideoTextureView?.let { controller?.clearVideoTextureView(it) }
            val audioOnly = selectPlaybackSpec(
                audioStream = streams.audioStream,
                videoStream = streams.videoStream,
                videoDesired = false
            )
            _state.update { it.copy(isVideoRendered = false) }
            if (activeAdaptiveVideoUrl != null || activeStreamUrl != audioOnly.url) {
                scope.launch {
                    swapActiveMediaStream(
                        track = currentTrack,
                        resolved = audioOnly,
                        seekPositionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs,
                        shouldPlay = controller?.playWhenReady ?: _state.value.isPlaying
                    )
                }
            }
        }
    }

    fun clearNotice() {
        _state.update { it.copy(playbackNotice = null) }
    }

    fun pausePlayback() {
        mediaController?.pause()
    }

    fun retryTrack(track: ImportedTrack) {
        activeStreamUrl?.let { youTubeAudioExtractor.invalidateStreamUrl(it) }
        activeAdaptiveVideoUrl?.let { youTubeAudioExtractor.invalidateStreamUrl(it) }
        startPlayingFromActiveQueue(track, preserveActiveOrder = true)
    }

    fun playTrack(
        track: ImportedTrack,
        queue: List<ImportedTrack>
    ) {
        val orderedOriginal = if (queue.any { it.trackId == track.trackId }) {
            queue.distinctBy { it.trackId }
        } else {
            (listOf(track) + queue).distinctBy { it.trackId }
        }
        originalQueue = orderedOriginal
        activeQueue = if (shuffleEnabledState) {
            listOf(track) + orderedOriginal.filterNot { it.trackId == track.trackId }.shuffled()
        } else {
            orderedOriginal
        }
        startPlayingFromActiveQueue(track, preserveActiveOrder = true)
    }

    fun playFromQueue(track: ImportedTrack) {
        if (activeQueue.none { it.trackId == track.trackId }) {
            playTrack(track, activeQueue)
            return
        }
        startPlayingFromActiveQueue(track, preserveActiveOrder = true)
    }

    fun playNextInQueue(track: ImportedTrack) {
        if (_state.value.currentTrack == null || activeQueue.isEmpty()) {
            playTrack(track, listOf(track))
            return
        }
        if (_state.value.currentTrack?.trackId == track.trackId) return
        trackLookup = trackLookup + (track.trackId to track)

        val mutable = activeQueue.toMutableList()
        val existingIdx = mutable.indexOfFirst { it.trackId == track.trackId }
        if (existingIdx >= 0) {
            mutable.removeAt(existingIdx)
            if (existingIdx < currentQueueIndex) {
                currentQueueIndex = (currentQueueIndex - 1).coerceAtLeast(0)
            }
        }
        val insertIdx = (currentQueueIndex + 1).coerceIn(0, mutable.size)
        mutable.add(insertIdx, track)
        activeQueue = mutable

        if (originalQueue.none { it.trackId == track.trackId }) {
            originalQueue = originalQueue + track
        }
        publishQueueState()
    }

    fun addToQueue(track: ImportedTrack) {
        if (_state.value.currentTrack == null || activeQueue.isEmpty()) {
            playTrack(track, listOf(track))
            return
        }
        trackLookup = trackLookup + (track.trackId to track)
        val mutable = activeQueue.toMutableList()
        if (mutable.none { it.trackId == track.trackId }) {
            mutable.add(track)
            activeQueue = mutable
        }
        if (originalQueue.none { it.trackId == track.trackId }) {
            originalQueue = originalQueue + track
        }
        publishQueueState()
    }

    fun moveUpNextTrackUp(trackId: String) {
        val currentIdx = activeQueue.indexOfFirst { it.trackId == trackId }
        if (currentIdx <= currentQueueIndex + 1) return
        val mutable = activeQueue.toMutableList()
        val item = mutable.removeAt(currentIdx)
        mutable.add(currentIdx - 1, item)
        activeQueue = mutable
        publishQueueState()
    }

    fun removeFromQueue(trackId: String) {
        val removeIdx = activeQueue.indexOfFirst { it.trackId == trackId }
        if (removeIdx < 0 || removeIdx == currentQueueIndex) return
        val mutable = activeQueue.toMutableList()
        mutable.removeAt(removeIdx)
        if (removeIdx < currentQueueIndex) {
            currentQueueIndex = (currentQueueIndex - 1).coerceAtLeast(0)
        }
        activeQueue = mutable
        originalQueue = originalQueue.filterNot { it.trackId == trackId }
        publishQueueState()
    }

    private fun startPlayingFromActiveQueue(
        track: ImportedTrack,
        preserveActiveOrder: Boolean
    ) {
        playJob?.cancel()
        videoLookupJob?.cancel()
        fallbackAttemptCount = 0
        activeStreamUrl = null
        activeAdaptiveVideoUrl = null
        activeTrackStreams = null
        lastEndedHandledTrackId = null

        if (!preserveActiveOrder || activeQueue.none { it.trackId == track.trackId }) {
            activeQueue = (listOf(track) + activeQueue).distinctBy { it.trackId }
        }
        currentQueueIndex = activeQueue.indexOfFirst { it.trackId == track.trackId }.coerceAtLeast(0)
        trackLookup = trackLookup + activeQueue.associateBy { it.trackId }

        val upNext = computeUpNextTracks(activeQueue, currentQueueIndex, _state.value.repeatMode)
        playJob = scope.launch {
            isExtractingTrack = true
            stopTicker()
            mediaController?.pause()

            _state.update {
                it.copy(
                    currentTrack = track,
                    queue = activeQueue,
                    currentQueueIndex = currentQueueIndex,
                    upNextTracks = upNext,
                    isResolvingStream = true,
                    isPlaying = false,
                    durationMs = track.durationMs.takeIf { d -> d > 0 } ?: 180_000L,
                    positionMs = 0L,
                    streamSourceLabel = if (track.sourcePlatform == "LOCAL") "ON THIS PHONE" else "YOUTUBE MUSIC SERVER",
                    playbackNotice = null,
                    hasVideoAvailable = false,
                    isVideoRendered = false,
                    videoWidth = 0,
                    videoHeight = 0
                )
            }

            try {
                if (track.sourcePlatform == "LOCAL" && !track.previewUrl.isNullOrBlank()) {
                    val startedLocal = startExoPlayerTrack(
                        track = track,
                        targetUri = Uri.parse(track.previewUrl),
                        mimeType = null,
                        durationOverrideMs = track.durationMs,
                        sourceLabel = "ON THIS PHONE"
                    )
                    if (startedLocal) return@launch
                }

                val resolved = resolvePlayableStreamForTrack(track, forceRefresh = false)
                if (resolved != null) {
                    val baseStream = resolved.extractedStream
                    if (baseStream != null) {
                        activeTrackStreams = ActiveTrackStreams(
                            trackId = track.trackId,
                            audioStream = baseStream,
                            videoStream = if (baseStream.hasVideo) baseStream else null
                        )
                    }
                    val started = startExoPlayerTrack(
                        track = track,
                        targetUri = Uri.parse(resolved.url),
                        mimeType = resolved.mimeType,
                        durationOverrideMs = resolved.durationMs,
                        sourceLabel = resolved.sourceLabel,
                        adaptiveVideoUrl = resolved.adaptiveVideoUrl,
                        hasVideoAvailable = resolved.hasVideo
                    )
                    if (started) {
                        if (baseStream != null && !baseStream.hasVideo &&
                            currentSettings.songVideoEnabled && !currentSettings.dataSaverEnabled
                        ) {
                            launchMusicVideoLookupIfNeeded(track, baseStream)
                        }
                        scheduleAutoPlayRadioTopUpIfNeeded(track)
                        return@launch
                    }
                }

                isExtractingTrack = false
                _state.update {
                    it.copy(
                        isResolvingStream = false,
                        isPlaying = false,
                        streamSourceLabel = null,
                        playbackNotice = buildPlaybackUnavailableNotice(track)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                isExtractingTrack = false
                _state.update {
                    it.copy(
                        isResolvingStream = false,
                        isPlaying = false,
                        playbackNotice = "Unable to connect to YouTube Music server right now. Check your connection."
                    )
                }
            }
        }
    }

    private fun launchMusicVideoLookupIfNeeded(
        track: ImportedTrack,
        audioStream: ExtractedAudioStream
    ) {
        videoLookupJob?.cancel()
        videoLookupJob = scope.launch {
            val videoStream = kotlinx.coroutines.withContext(Dispatchers.IO) {
                val candidates = fullTrackVideoResolver.resolveMusicVideoCandidates(track)
                    .filterNot { it == audioStream.videoId }
                    .take(2)
                if (candidates.isEmpty()) return@withContext null
                val extracted = youTubeAudioExtractor.extractAudioStream(
                    videoIds = candidates,
                    allowHls = true
                ) ?: return@withContext null
                if (!extracted.hasVideo) return@withContext null
                if (track.durationMs > 0L && extracted.durationMs > 0L &&
                    kotlin.math.abs(extracted.durationMs - track.durationMs) > 60_000L
                ) {
                    return@withContext null
                }
                extracted
            } ?: return@launch

            if (_state.value.currentTrack?.trackId != track.trackId) return@launch
            activeTrackStreams = ActiveTrackStreams(
                trackId = track.trackId,
                audioStream = audioStream,
                videoStream = videoStream
            )
            _state.update { it.copy(hasVideoAvailable = true) }

            if (currentSettings.songVideoEnabled && !currentSettings.dataSaverEnabled) {
                val controller = mediaController
                val chosen = selectPlaybackSpec(
                    audioStream = audioStream,
                    videoStream = videoStream,
                    videoDesired = true
                )
                swapActiveMediaStream(
                    track = track,
                    resolved = chosen,
                    seekPositionMs = controller?.currentPosition?.coerceAtLeast(0L) ?: _state.value.positionMs,
                    shouldPlay = controller?.playWhenReady ?: _state.value.isPlaying
                )
            }
        }
    }

    private fun buildPlaybackUnavailableNotice(track: ImportedTrack): String {
        val botBlocked = youTubeAudioExtractor.wasBotBlockedRecently()
        return if (botBlocked) {
            "YouTube Music requested bot verification on this network. Switch Wi-Fi or mobile data and tap Retry."
        } else {
            "Could not find a playable stream for \"${track.title}\" on YouTube Music server."
        }
    }

    private fun recoverFromStreamError(track: ImportedTrack) {
        playJob?.cancel()
        videoLookupJob?.cancel()
        playJob = scope.launch {
            isExtractingTrack = true
            _state.update {
                it.copy(
                    isResolvingStream = true,
                    isPlaying = false,
                    isVideoRendered = false,
                    playbackNotice = null
                )
            }
            try {
                val resolved = resolvePlayableStreamForTrack(track, forceRefresh = true)
                if (resolved != null) {
                    val baseStream = resolved.extractedStream
                    if (baseStream != null) {
                        activeTrackStreams = ActiveTrackStreams(
                            trackId = track.trackId,
                            audioStream = baseStream,
                            videoStream = if (baseStream.hasVideo) baseStream else null
                        )
                    }
                    val started = startExoPlayerTrack(
                        track = track,
                        targetUri = Uri.parse(resolved.url),
                        mimeType = resolved.mimeType,
                        durationOverrideMs = resolved.durationMs,
                        sourceLabel = resolved.sourceLabel,
                        adaptiveVideoUrl = resolved.adaptiveVideoUrl,
                        hasVideoAvailable = resolved.hasVideo
                    )
                    if (started) return@launch
                }

                isExtractingTrack = false
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isResolvingStream = false,
                        playbackNotice = buildPlaybackUnavailableNotice(track)
                    )
                }
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                isExtractingTrack = false
                _state.update {
                    it.copy(
                        isPlaying = false,
                        isResolvingStream = false,
                        playbackNotice = "Unable to stream \"${track.title}\" from YouTube Music right now."
                    )
                }
            }
        }
    }

    internal suspend fun resolvePlayableStreamForTrack(
        track: ImportedTrack,
        forceRefresh: Boolean
    ): ResolvedPlayableStream? {
        val videoDesired = currentSettings.songVideoEnabled && !currentSettings.dataSaverEnabled

        if (forceRefresh) {
            youTubeAudioExtractor.resetBotBlockState()
        }

        // 1. Direct YouTube Music video ID extraction (exact clicked song/video)
        val directId = fullTrackVideoResolver.extractDirectIdSync(track)
        if (directId != null) {
            val directStream = youTubeAudioExtractor.extractAudioStream(
                videoIds = listOf(directId),
                allowHls = true
            )
            if (directStream != null) {
                return selectPlaybackSpec(
                    audioStream = directStream,
                    videoStream = if (directStream.hasVideo) directStream else null,
                    videoDesired = videoDesired
                )
            }
        }

        // 2. YouTube Music Songs search (for Spotify imports, local fallback, or fresh stream lookup)
        val skipAlternateYtSearch = directId != null &&
            !forceRefresh &&
            youTubeAudioExtractor.wasBotBlockedRecently()

        val ytCandidateIds = if (skipAlternateYtSearch) {
            emptyList()
        } else {
            fullTrackVideoResolver.resolveCandidates(
                track = track,
                allowAlternateSongs = true
            ).let { ids ->
                if (directId != null && !forceRefresh) ids.filterNot { it == directId } else ids
            }
        }
        if (ytCandidateIds.isNotEmpty()) {
            val ytStream = youTubeAudioExtractor.extractAudioStream(
                videoIds = ytCandidateIds,
                allowHls = true
            )
            if (ytStream != null) {
                return selectPlaybackSpec(
                    audioStream = ytStream,
                    videoStream = if (ytStream.hasVideo) ytStream else null,
                    videoDesired = videoDesired
                )
            }
        }

        return null
    }

    internal fun selectPlaybackSpec(
        audioStream: ExtractedAudioStream,
        videoStream: ExtractedAudioStream?,
        videoDesired: Boolean
    ): ResolvedPlayableStream {
        val hasVideo = videoStream != null && videoStream.hasVideo
        if (videoDesired && videoStream != null && hasVideo) {
            val videoQualityLabel = formatSourceQualityLabel(
                base = "YOUTUBE MUSIC VIDEO",
                bitrateKbps = videoStream.bitrateKbps,
                codecLabel = videoStream.codecLabel
            )
            val muxedUrl = videoStream.videoUrl
            if (!muxedUrl.isNullOrBlank()) {
                return ResolvedPlayableStream(
                    url = muxedUrl,
                    mimeType = "video/mp4",
                    durationMs = videoStream.durationMs.takeIf { it > 0L } ?: audioStream.durationMs,
                    sourceLabel = videoQualityLabel,
                    adaptiveVideoUrl = null,
                    hasVideo = true,
                    extractedStream = audioStream
                )
            }
            val adaptiveVideo = videoStream.adaptiveVideoUrl
            if (!adaptiveVideo.isNullOrBlank()) {
                return ResolvedPlayableStream(
                    url = videoStream.url,
                    mimeType = videoStream.mimeType,
                    durationMs = videoStream.durationMs.takeIf { it > 0L } ?: audioStream.durationMs,
                    sourceLabel = videoQualityLabel,
                    adaptiveVideoUrl = adaptiveVideo,
                    hasVideo = true,
                    extractedStream = audioStream
                )
            }
            val hlsVideo = videoStream.hlsVideoUrl
            if (!hlsVideo.isNullOrBlank()) {
                return ResolvedPlayableStream(
                    url = hlsVideo,
                    mimeType = "application/x-mpegURL",
                    durationMs = videoStream.durationMs.takeIf { it > 0L } ?: audioStream.durationMs,
                    sourceLabel = videoQualityLabel,
                    adaptiveVideoUrl = null,
                    hasVideo = true,
                    extractedStream = audioStream
                )
            }
        }
        val audioQualityLabel = if (audioStream.bitrateKbps > 0) {
            formatSourceQualityLabel(
                base = "YOUTUBE MUSIC",
                bitrateKbps = audioStream.bitrateKbps,
                codecLabel = audioStream.codecLabel
            )
        } else {
            audioStream.sourceServerLabel
        }
        return ResolvedPlayableStream(
            url = audioStream.url,
            mimeType = audioStream.mimeType,
            durationMs = audioStream.durationMs,
            sourceLabel = audioQualityLabel,
            adaptiveVideoUrl = null,
            hasVideo = hasVideo,
            extractedStream = audioStream
        )
    }

    private suspend fun swapActiveMediaStream(
        track: ImportedTrack,
        resolved: ResolvedPlayableStream,
        seekPositionMs: Long,
        shouldPlay: Boolean
    ) {
        val controller = awaitController() ?: return
        if (_state.value.currentTrack?.trackId != track.trackId) return
        val firstItem = buildMediaItem(
            track = track,
            uri = Uri.parse(resolved.url),
            mimeType = resolved.mimeType,
            adaptiveVideoUrl = resolved.adaptiveVideoUrl
        )
        activeStreamUrl = resolved.url
        activeAdaptiveVideoUrl = resolved.adaptiveVideoUrl
        _state.update {
            it.copy(
                hasVideoAvailable = resolved.hasVideo,
                isVideoRendered = false,
                streamSourceLabel = resolved.sourceLabel
            )
        }
        val useVideoSurface = resolved.hasVideo && currentSettings.songVideoEnabled && !currentSettings.dataSaverEnabled
        val tv = boundVideoTextureView
        if (tv != null) {
            if (useVideoSurface) controller.setVideoTextureView(tv)
            else controller.clearVideoTextureView(tv)
        }
        controller.setMediaItem(firstItem, seekPositionMs.coerceAtLeast(0L))
        controller.playWhenReady = shouldPlay
        controller.prepare()
        if (shouldPlay) controller.play()
    }

    private suspend fun startExoPlayerTrack(
        track: ImportedTrack,
        targetUri: Uri,
        mimeType: String?,
        durationOverrideMs: Long,
        sourceLabel: String,
        adaptiveVideoUrl: String? = null,
        hasVideoAvailable: Boolean = false
    ): Boolean {
        val controller = awaitController() ?: run {
            isExtractingTrack = false
            return false
        }

        val firstItem = buildMediaItem(track, targetUri, mimeType, adaptiveVideoUrl)
        activeStreamUrl = targetUri.toString()
        activeAdaptiveVideoUrl = adaptiveVideoUrl
        val repeatMode = _state.value.repeatMode
        _state.update {
            it.copy(
                currentTrack = track,
                queue = activeQueue,
                currentQueueIndex = currentQueueIndex,
                upNextTracks = computeUpNextTracks(activeQueue, currentQueueIndex, repeatMode),
                isResolvingStream = true,
                durationMs = durationOverrideMs.takeIf { d -> d > 0L }
                    ?: track.durationMs.takeIf { d -> d > 0L }
                    ?: 180_000L,
                positionMs = 0L,
                streamSourceLabel = sourceLabel,
                playbackNotice = null,
                hasVideoAvailable = hasVideoAvailable,
                isVideoRendered = false,
                videoWidth = 0,
                videoHeight = 0
            )
        }
        isExtractingTrack = false
        val fadeActive = currentSettings.crossfadeSeconds > 0 || currentSettings.automixEnabled
        autoTransitioningTrackId = null
        trackStartedElapsedMs = System.currentTimeMillis()
        controller.volume = if (fadeActive) 0.25f else 1.0f

        val tv = boundVideoTextureView
        val useVideoSurface = hasVideoAvailable && currentSettings.songVideoEnabled && !currentSettings.dataSaverEnabled
        if (tv != null) {
            if (useVideoSurface) controller.setVideoTextureView(tv)
            else controller.clearVideoTextureView(tv)
        }

        controller.setMediaItem(firstItem, true)
        controller.playWhenReady = true
        controller.prepare()
        controller.play()
        SonoraResumptionStore.saveLastTrack(
            context = appContext,
            mediaId = track.trackId,
            title = track.title,
            artist = track.artist,
            album = track.album,
            artworkUri = track.artworkUrl,
            mediaUri = targetUri.toString(),
            positionMs = 0L
        )
        onTrackPlaybackStarted?.invoke(track)
        return true
    }

    private fun buildMediaItem(
        track: ImportedTrack,
        uri: Uri,
        mimeType: String?,
        adaptiveVideoUrl: String? = null
    ): MediaItem {
        val extras = if (!adaptiveVideoUrl.isNullOrBlank()) {
            Bundle().apply {
                putString(SonoraPlaybackService.EXTRA_ADAPTIVE_VIDEO_URL, adaptiveVideoUrl)
            }
        } else {
            null
        }
        val builder = MediaItem.Builder()
            .setMediaId(track.trackId)
            .setUri(uri)
            .setMediaMetadata(
                MediaMetadata.Builder()
                    .setTitle(track.title)
                    .setArtist(track.artist)
                    .setAlbumTitle(track.album)
                    .apply {
                        if (track.artworkUrl.isNotBlank()) {
                            setArtworkUri(Uri.parse(track.artworkUrl))
                        }
                    }
                    .setExtras(extras)
                    .build()
            )
        if (mimeType?.contains("mpegurl", ignoreCase = true) == true ||
            uri.toString().contains(".m3u8", ignoreCase = true)
        ) {
            builder.setMimeType(MimeTypes.APPLICATION_M3U8)
        }
        return builder.build()
    }

    private fun scheduleAutoPlayRadioTopUpIfNeeded(track: ImportedTrack) {
        if (track.sourcePlatform == "LOCAL") return
        if (_state.value.repeatMode != Player.REPEAT_MODE_OFF) return
        if (currentQueueIndex < activeQueue.lastIndex) return
        if (radioSeededTrackId == track.trackId) return
        val seedVideoId = fullTrackVideoResolver.extractDirectIdSync(track) ?: return
        radioSeededTrackId = track.trackId
        radioTopUpJob?.cancel()
        radioTopUpJob = scope.launch(Dispatchers.IO) {
            delay(1_800L)
            if (_state.value.currentTrack?.trackId != track.trackId) return@launch
            val radioTracks = runCatching {
                youTubeApiService.fetchUpNextRadio(seedVideoId, maxResults = 25)
            }.getOrDefault(emptyList())
            val existingIds = activeQueue.map { it.trackId }.toSet()
            val fresh = radioTracks.filterNot { it.trackId in existingIds }
            if (fresh.isEmpty()) return@launch
            scope.launch(Dispatchers.Main.immediate) {
                if (_state.value.currentTrack?.trackId != track.trackId) return@launch
                activeQueue = activeQueue + fresh
                originalQueue = originalQueue + fresh
                trackLookup = trackLookup + fresh.associateBy { it.trackId }
                publishQueueState()
            }
        }
    }

    private fun advanceQueueOnEnded() {
        val current = _state.value.currentTrack ?: return
        if (_state.value.sleepTimerMode == SleepTimerMode.AFTER_SONG) {
            lastEndedHandledTrackId = current.trackId
            completeSleepTimer()
            return
        }
        if (lastEndedHandledTrackId == current.trackId) return
        if (activeQueue.isEmpty()) return

        val repeat = _state.value.repeatMode
        if (repeat == Player.REPEAT_MODE_ONE) return

        val nextIdx = when {
            currentQueueIndex < activeQueue.lastIndex -> currentQueueIndex + 1
            repeat == Player.REPEAT_MODE_ALL -> 0
            else -> null
        } ?: return

        lastEndedHandledTrackId = current.trackId
        startPlayingFromActiveQueue(activeQueue[nextIdx], preserveActiveOrder = true)
    }

    fun setSleepTimerMinutes(minutes: Int) {
        val clamped = minutes.coerceIn(1, 720)
        val durationMs = clamped * 60_000L
        sleepTimerDeadlineMs = System.currentTimeMillis() + durationMs
        _state.update {
            it.copy(
                sleepTimerMode = SleepTimerMode.DURATION,
                sleepTimerRemainingMs = durationMs
            )
        }
    }

    fun setSleepTimerAfterSong() {
        sleepTimerDeadlineMs = 0L
        _state.update {
            it.copy(
                sleepTimerMode = SleepTimerMode.AFTER_SONG,
                sleepTimerRemainingMs = 0L
            )
        }
    }

    fun cancelSleepTimer() {
        sleepTimerDeadlineMs = 0L
        _state.update {
            it.copy(
                sleepTimerMode = SleepTimerMode.OFF,
                sleepTimerRemainingMs = 0L
            )
        }
        mediaController?.let { controller ->
            if (controller.volume < 0.99f && effectiveFadeSeconds(currentSettings) == 0) {
                controller.volume = 1.0f
            }
        }
    }

    private fun completeSleepTimer() {
        sleepTimerDeadlineMs = 0L
        mediaController?.let { controller ->
            controller.pause()
            controller.volume = 1.0f
        }
        _state.update {
            it.copy(
                isPlaying = false,
                sleepTimerMode = SleepTimerMode.OFF,
                sleepTimerRemainingMs = 0L,
                playbackNotice = "Sleep timer paused playback."
            )
        }
    }

    fun togglePlayPause() {
        val controller = mediaController
        val current = _state.value.currentTrack
        if (controller == null || controller.mediaItemCount == 0 ||
            controller.playbackState == Player.STATE_IDLE
        ) {
            if (current != null) {
                startPlayingFromActiveQueue(current, preserveActiveOrder = true)
            }
            return
        }
        if (controller.isPlaying) {
            controller.pause()
        } else {
            if (controller.playbackState == Player.STATE_ENDED) {
                controller.seekTo(0L)
            }
            controller.playWhenReady = true
            controller.play()
        }
    }

    fun seekTo(positionMs: Long) {
        mediaController?.seekTo(positionMs)
        _state.update { it.copy(positionMs = positionMs) }
    }

    fun skipNext() {
        if (activeQueue.size > 1) {
            val repeat = _state.value.repeatMode
            val nextIdx = if (currentQueueIndex < activeQueue.lastIndex) {
                currentQueueIndex + 1
            } else if (repeat == Player.REPEAT_MODE_ALL) {
                0
            } else {
                return
            }
            startPlayingFromActiveQueue(activeQueue[nextIdx], preserveActiveOrder = true)
            return
        }
        val controller = mediaController ?: return
        if (controller.hasNextMediaItem()) {
            controller.seekToNextMediaItem()
            controller.play()
        }
    }

    fun skipPrevious() {
        val controller = mediaController
        if (controller != null && controller.currentPosition > 4000L) {
            controller.seekTo(0L)
            return
        }
        if (currentQueueIndex > 0 && activeQueue.isNotEmpty()) {
            startPlayingFromActiveQueue(activeQueue[currentQueueIndex - 1], preserveActiveOrder = true)
        } else if (_state.value.repeatMode == Player.REPEAT_MODE_ALL && activeQueue.size > 1) {
            startPlayingFromActiveQueue(activeQueue.last(), preserveActiveOrder = true)
        } else {
            controller?.seekTo(0L)
        }
    }

    fun toggleShuffle() {
        val newShuffle = !shuffleEnabledState
        applyShuffleMode(newShuffle)
        mediaController?.shuffleModeEnabled = newShuffle
    }

    private fun applyShuffleMode(enabled: Boolean) {
        shuffleEnabledState = enabled
        val current = _state.value.currentTrack
        activeQueue = if (enabled) {
            if (current != null) {
                listOf(current) + originalQueue.filterNot { it.trackId == current.trackId }.shuffled()
            } else {
                originalQueue.shuffled()
            }
        } else {
            originalQueue.ifEmpty { activeQueue }
        }
        currentQueueIndex = current?.let { c ->
            activeQueue.indexOfFirst { it.trackId == c.trackId }
        }?.coerceAtLeast(0) ?: 0
        _state.update {
            it.copy(
                shuffleEnabled = enabled,
                queue = activeQueue,
                currentQueueIndex = currentQueueIndex,
                upNextTracks = computeUpNextTracks(activeQueue, currentQueueIndex, it.repeatMode)
            )
        }
    }

    fun cycleRepeatMode() {
        val controller = mediaController ?: return
        val next = when (controller.repeatMode) {
            Player.REPEAT_MODE_OFF -> Player.REPEAT_MODE_ALL
            Player.REPEAT_MODE_ALL -> Player.REPEAT_MODE_ONE
            else -> Player.REPEAT_MODE_OFF
        }
        controller.repeatMode = next
    }

    fun cyclePlaybackSpeed() {
        val next = when (_state.value.playbackSpeed) {
            1.0f -> 1.25f
            1.25f -> 1.5f
            1.5f -> 0.85f
            else -> 1.0f
        }
        val controller = mediaController ?: return
        controller.setPlaybackSpeed(next)
        _state.update { it.copy(playbackSpeed = next) }
    }

    private fun publishQueueState() {
        _state.update {
            it.copy(
                queue = activeQueue,
                currentQueueIndex = currentQueueIndex,
                upNextTracks = computeUpNextTracks(activeQueue, currentQueueIndex, it.repeatMode)
            )
        }
    }

    private suspend fun awaitController(): MediaController? {
        mediaController?.let { return it }
        connect()
        repeat(60) {
            mediaController?.let { return it }
            delay(50)
        }
        return mediaController
    }

    private fun syncFromController(controller: MediaController) {
        val currentId = controller.currentMediaItem?.mediaId
        val track = currentId?.let { trackLookup[it] }
        val buffering = controller.playbackState == Player.STATE_BUFFERING && controller.playWhenReady
        boundVideoTextureView?.let { tv ->
            if (shouldDisplayVideo()) controller.setVideoTextureView(tv)
            else controller.clearVideoTextureView(tv)
        }
        _state.update {
            it.copy(
                currentTrack = track,
                queue = activeQueue,
                currentQueueIndex = currentQueueIndex,
                upNextTracks = computeUpNextTracks(activeQueue, currentQueueIndex, controller.repeatMode),
                isPlaying = controller.isPlaying,
                isResolvingStream = buffering,
                positionMs = controller.currentPosition.coerceAtLeast(0L),
                durationMs = controller.duration.takeIf { d -> d > 0 }
                    ?: track?.durationMs
                    ?: 0L,
                shuffleEnabled = shuffleEnabledState,
                repeatMode = controller.repeatMode
            )
        }
        if (controller.isPlaying) startTicker()
    }

    private fun startTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = scope.launch {
            while (isActive) {
                mediaController?.let { controller ->
                    val pos = controller.currentPosition.coerceAtLeast(0L)
                    val dur = controller.duration.takeIf { d -> d > 0 } ?: _state.value.durationMs
                    _state.update { it.copy(positionMs = pos, durationMs = dur) }

                    val fadeSeconds = effectiveFadeSeconds(currentSettings)
                    var desiredVolume = 1.0f
                    if (fadeSeconds > 0) {
                        val fadeInMs = (fadeSeconds.coerceAtMost(4) * 550L)
                        val elapsedSinceStart = System.currentTimeMillis() - trackStartedElapsedMs
                        val fadeInGain = if (elapsedSinceStart < fadeInMs) {
                            (0.25f + 0.75f * (elapsedSinceStart.toFloat() / fadeInMs.toFloat())).coerceIn(0.25f, 1.0f)
                        } else {
                            1.0f
                        }

                        val fadeOutMs = fadeSeconds * 1000L
                        val remainingMs = dur - pos
                        val repeat = _state.value.repeatMode
                        val hasUpcoming = _state.value.upNextTracks.isNotEmpty() && repeat != Player.REPEAT_MODE_ONE
                        if (hasUpcoming && dur > fadeOutMs + 4000L && remainingMs in 1L..fadeOutMs) {
                            val fadeOutGain = (remainingMs.toFloat() / fadeOutMs.toFloat()).coerceIn(0.12f, 1.0f)
                            desiredVolume = minOf(fadeInGain, fadeOutGain)
                            val activeId = _state.value.currentTrack?.trackId
                            if (remainingMs <= 650L && activeId != null && autoTransitioningTrackId != activeId) {
                                autoTransitioningTrackId = activeId
                                skipNext()
                            }
                        } else {
                            desiredVolume = fadeInGain
                        }
                    }

                    // Sleep timer countdown + gentle 10-second fade-out
                    val timerMode = _state.value.sleepTimerMode
                    if (timerMode == SleepTimerMode.DURATION && sleepTimerDeadlineMs > 0L) {
                        val remainingTimerMs = (sleepTimerDeadlineMs - System.currentTimeMillis()).coerceAtLeast(0L)
                        if (remainingTimerMs <= 0L) {
                            completeSleepTimer()
                            break
                        } else {
                            _state.update { it.copy(sleepTimerRemainingMs = remainingTimerMs) }
                            if (remainingTimerMs <= 10_000L) {
                                val sleepGain = (remainingTimerMs.toFloat() / 10_000f).coerceIn(0.08f, 1.0f)
                                desiredVolume = minOf(desiredVolume, sleepGain)
                            }
                        }
                    } else if (timerMode == SleepTimerMode.AFTER_SONG &&
                        _state.value.repeatMode == Player.REPEAT_MODE_ONE &&
                        dur > 2_000L &&
                        (dur - pos) <= 300L
                    ) {
                        completeSleepTimer()
                        break
                    }

                    if (kotlin.math.abs(controller.volume - desiredVolume) > 0.01f) {
                        controller.volume = desiredVolume
                    }
                }
                delay(50L)
            }
        }
    }

    private fun stopTicker() {
        positionTickerJob?.cancel()
        positionTickerJob = null
        val track = _state.value.currentTrack
        val uri = activeStreamUrl
        if (track != null && !uri.isNullOrBlank()) {
            SonoraResumptionStore.saveLastTrack(
                context = appContext,
                mediaId = track.trackId,
                title = track.title,
                artist = track.artist,
                album = track.album,
                artworkUri = track.artworkUrl,
                mediaUri = uri,
                positionMs = _state.value.positionMs
            )
        }
    }

    fun release() {
        if (SonoraSessionTransportBridge.handler === transportHandler) {
            SonoraSessionTransportBridge.handler = null
        }
        prefetchJob?.cancel()
        radioTopUpJob?.cancel()
        playJob?.cancel()
        videoLookupJob?.cancel()
        stopTicker()
        boundVideoTextureView?.let { mediaController?.clearVideoTextureView(it) }
        boundVideoTextureView = null
        mediaController?.removeListener(playerListener)
        controllerFuture?.let { MediaController.releaseFuture(it) }
        controllerFuture = null
        mediaController = null
    }

    internal companion object {
        fun effectiveFadeSeconds(settings: SonoraSettings): Int = when {
            settings.crossfadeSeconds > 0 -> settings.crossfadeSeconds
            settings.automixEnabled -> 6
            else -> 0
        }

        fun formatSourceQualityLabel(
            base: String,
            bitrateKbps: Int,
            codecLabel: String
        ): String = if (bitrateKbps > 0) {
            val cleanCodec = codecLabel.ifBlank { "AUDIO" }.uppercase()
            "$base • ${bitrateKbps} KBPS $cleanCodec"
        } else {
            base
        }

        fun computeUpNextTracks(
            queue: List<ImportedTrack>,
            currentIndex: Int,
            repeatMode: Int
        ): List<ImportedTrack> {
            if (queue.isEmpty()) return emptyList()
            val safeIndex = currentIndex.coerceIn(0, queue.lastIndex)
            val tail = if (safeIndex + 1 < queue.size) {
                queue.subList(safeIndex + 1, queue.size)
            } else {
                emptyList()
            }
            return if (repeatMode == Player.REPEAT_MODE_ALL && safeIndex > 0) {
                tail + queue.subList(0, safeIndex)
            } else {
                tail
            }
        }
    }
}
