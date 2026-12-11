package com.example.player

import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import androidx.annotation.OptIn
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.ForwardingPlayer
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.DefaultDataSource
import androidx.media3.datasource.ResolvingDataSource
import androidx.media3.datasource.okhttp.OkHttpDataSource
import androidx.media3.exoplayer.DefaultLoadControl
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.source.DefaultMediaSourceFactory
import androidx.media3.exoplayer.source.MediaSource
import androidx.media3.exoplayer.source.MergingMediaSource
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.LibraryResult
import androidx.media3.session.MediaLibraryService
import androidx.media3.session.MediaSession
import androidx.media3.session.SessionError
import com.example.MainActivity
import com.example.R
import com.example.data.YouTubeAudioExtractor
import com.google.common.collect.ImmutableList
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import okhttp3.OkHttpClient
import java.lang.reflect.InvocationTargetException
import java.lang.reflect.Proxy
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

internal object SonoraSessionTransportBridge {
    interface Handler {
        fun canSkipNext(): Boolean
        fun canSkipPrevious(): Boolean
        fun onSkipNext()
        fun onSkipPrevious()
    }

    @Volatile
    var handler: Handler? = null
}

internal object SonoraResumptionStore {
    private const val PREFS_NAME = "sonora_playback_resumption"
    private const val KEY_MEDIA_ID = "media_id"
    private const val KEY_TITLE = "title"
    private const val KEY_ARTIST = "artist"
    private const val KEY_ALBUM = "album"
    private const val KEY_ARTWORK_URI = "artwork_uri"
    private const val KEY_MEDIA_URI = "media_uri"
    private const val KEY_POSITION_MS = "position_ms"

    fun saveLastTrack(
        context: Context,
        mediaId: String,
        title: String,
        artist: String,
        album: String,
        artworkUri: String,
        mediaUri: String,
        positionMs: Long = 0L
    ) {
        if (mediaId.isBlank() || title.isBlank() || mediaUri.isBlank()) return
        context.applicationContext
            .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_MEDIA_ID, mediaId)
            .putString(KEY_TITLE, title)
            .putString(KEY_ARTIST, artist)
            .putString(KEY_ALBUM, album)
            .putString(KEY_ARTWORK_URI, artworkUri)
            .putString(KEY_MEDIA_URI, mediaUri)
            .putLong(KEY_POSITION_MS, positionMs.coerceAtLeast(0L))
            .apply()
    }

    fun loadLastMediaItem(context: Context): Pair<MediaItem, Long>? {
        val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val mediaId = prefs.getString(KEY_MEDIA_ID, null)?.takeIf { it.isNotBlank() } ?: return null
        val title = prefs.getString(KEY_TITLE, null)?.takeIf { it.isNotBlank() } ?: return null
        val artist = prefs.getString(KEY_ARTIST, "") ?: ""
        val album = prefs.getString(KEY_ALBUM, "") ?: ""
        val artworkUri = prefs.getString(KEY_ARTWORK_URI, "") ?: ""
        val mediaUri = prefs.getString(KEY_MEDIA_URI, null)?.takeIf { it.isNotBlank() } ?: return null
        val posMs = prefs.getLong(KEY_POSITION_MS, 0L).coerceAtLeast(0L)

        val metadata = MediaMetadata.Builder()
            .setTitle(title)
            .setArtist(artist)
            .setAlbumTitle(album)
            .setIsBrowsable(false)
            .setIsPlayable(true)
            .apply {
                if (artworkUri.isNotBlank()) {
                    setArtworkUri(Uri.parse(artworkUri))
                }
            }
            .build()

        val item = MediaItem.Builder()
            .setMediaId(mediaId)
            .setUri(mediaUri)
            .setMediaMetadata(metadata)
            .build()

        return item to posMs
    }
}

@UnstableApi
internal class SonoraSessionPlayer(
    player: Player
) : ForwardingPlayer(player) {

    private val listenerProxies = ConcurrentHashMap<Player.Listener, Player.Listener>()

    override fun getAvailableCommands(): Player.Commands =
        enhanceCommands(super.getAvailableCommands())

    override fun isCommandAvailable(command: Int): Boolean {
        if (wrappedPlayer.mediaItemCount > 0 && isTransportCommand(command)) {
            return true
        }
        return super.isCommandAvailable(command)
    }

    override fun hasNextMediaItem(): Boolean =
        wrappedPlayer.mediaItemCount > 0

    override fun hasPreviousMediaItem(): Boolean {
        if (wrappedPlayer.mediaItemCount == 0) return false
        return SonoraSessionTransportBridge.handler?.canSkipPrevious() == true ||
            super.hasPreviousMediaItem()
    }

    override fun seekToNext() {
        performNextAction()
    }

    override fun seekToNextMediaItem() {
        performNextAction()
    }

    override fun seekToPrevious() {
        performPreviousAction()
    }

    override fun seekToPreviousMediaItem() {
        performPreviousAction()
    }

    override fun addListener(listener: Player.Listener) {
        val proxy = listenerProxies.getOrPut(listener) {
            createForwardingListenerProxy(listener)
        }
        wrappedPlayer.addListener(proxy)
    }

    override fun removeListener(listener: Player.Listener) {
        val proxy = listenerProxies.remove(listener)
        if (proxy != null) {
            wrappedPlayer.removeListener(proxy)
        } else {
            wrappedPlayer.removeListener(listener)
        }
    }

    private fun performNextAction() {
        val bridge = SonoraSessionTransportBridge.handler
        if (bridge != null && bridge.canSkipNext()) {
            bridge.onSkipNext()
            return
        }
        if (super.hasNextMediaItem()) {
            super.seekToNext()
            return
        }
        seekForwardStep()
    }

    private fun performPreviousAction() {
        val bridge = SonoraSessionTransportBridge.handler
        if (wrappedPlayer.currentPosition <= PREV_RESTART_THRESHOLD_MS &&
            bridge != null &&
            bridge.canSkipPrevious()
        ) {
            bridge.onSkipPrevious()
            return
        }
        if (super.hasPreviousMediaItem()) {
            super.seekToPrevious()
            return
        }
        wrappedPlayer.seekTo(0L)
    }

    private fun seekForwardStep() {
        val dur = wrappedPlayer.duration
        val pos = wrappedPlayer.currentPosition.coerceAtLeast(0L)
        val step = wrappedPlayer.seekForwardIncrement.takeIf { it > 0L } ?: DEFAULT_SEEK_STEP_MS
        val target = if (dur > 0L && dur != C.TIME_UNSET) {
            (pos + step).coerceAtMost((dur - 500L).coerceAtLeast(0L))
        } else {
            pos + step
        }
        wrappedPlayer.seekTo(target)
    }

    private fun enhanceCommands(base: Player.Commands): Player.Commands {
        if (wrappedPlayer.mediaItemCount == 0) return base
        return base.buildUpon()
            .add(Player.COMMAND_SEEK_TO_NEXT)
            .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS)
            .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
            .add(Player.COMMAND_SEEK_FORWARD)
            .add(Player.COMMAND_SEEK_BACK)
            .build()
    }

    private fun isTransportCommand(command: Int): Boolean =
        command == Player.COMMAND_SEEK_TO_NEXT ||
            command == Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM ||
            command == Player.COMMAND_SEEK_TO_PREVIOUS ||
            command == Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM ||
            command == Player.COMMAND_SEEK_FORWARD ||
            command == Player.COMMAND_SEEK_BACK

    private fun createForwardingListenerProxy(delegate: Player.Listener): Player.Listener {
        return Proxy.newProxyInstance(
            Player.Listener::class.java.classLoader,
            arrayOf(Player.Listener::class.java)
        ) { _, method, args ->
            val adjustedArgs = when (method.name) {
                "onAvailableCommandsChanged" if args != null && args.size == 1 && args[0] is Player.Commands -> {
                    arrayOf<Any?>(enhanceCommands(args[0] as Player.Commands))
                }
                "onEvents" if args != null && args.size == 2 -> {
                    arrayOf<Any?>(this@SonoraSessionPlayer, args[1])
                }
                else -> args
            }
            try {
                if (adjustedArgs == null) {
                    method.invoke(delegate)
                } else {
                    method.invoke(delegate, *adjustedArgs)
                }
            } catch (e: InvocationTargetException) {
                throw e.cause ?: e
            }
        } as Player.Listener
    }

    companion object {
        private const val PREV_RESTART_THRESHOLD_MS = 4_000L
        private const val DEFAULT_SEEK_STEP_MS = 15_000L
    }
}

@UnstableApi
private class SonoraMergingMediaSourceFactory(
    private val delegate: DefaultMediaSourceFactory
) : MediaSource.Factory by delegate {
    override fun createMediaSource(mediaItem: MediaItem): MediaSource {
        val primarySource = delegate.createMediaSource(mediaItem)
        val adaptiveVideoUrl = mediaItem.mediaMetadata.extras
            ?.getString(SonoraPlaybackService.EXTRA_ADAPTIVE_VIDEO_URL)
            ?.takeIf { it.startsWith("http") }
            ?: return primarySource

        val videoSource = delegate.createMediaSource(MediaItem.fromUri(adaptiveVideoUrl))
        // Keep primarySource (audio mediaItem with mediaId & metadata) first so timeline MediaItem stays intact
        return MergingMediaSource(true, primarySource, videoSource)
    }
}

class SonoraPlaybackService : MediaLibraryService() {
    private var mediaLibrarySession: MediaLibrarySession? = null

    @OptIn(UnstableApi::class)
    override fun onCreate() {
        super.onCreate()
        val notificationProvider = DefaultMediaNotificationProvider.Builder(this)
            .build()
            .apply {
                setSmallIcon(R.drawable.ic_stat_sonora)
            }
        setMediaNotificationProvider(notificationProvider)

        val audioAttributes = AudioAttributes.Builder()
            .setUsage(C.USAGE_MEDIA)
            .setContentType(C.AUDIO_CONTENT_TYPE_MUSIC)
            .build()

        val streamingClient = OkHttpClient.Builder()
            .connectTimeout(8, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .followRedirects(true)
            .followSslRedirects(true)
            .build()

        val httpFactory = OkHttpDataSource.Factory(streamingClient)
            .setDefaultRequestProperties(
                mapOf("User-Agent" to YouTubeAudioExtractor.CHROME_UA)
            )
        val chunkedHttpFactory = ChunkedRangeDataSource.Factory(httpFactory)
        val baseDataSourceFactory = DefaultDataSource.Factory(this, chunkedHttpFactory)
        val resolvingFactory = ResolvingDataSource.Factory(baseDataSourceFactory) { dataSpec ->
            val ytHeaders = YouTubeAudioExtractor.resolveRequestHeaders(dataSpec.uri)
            if (ytHeaders.isEmpty()) {
                dataSpec
            } else {
                dataSpec.withAdditionalHeaders(ytHeaders)
            }
        }
        val baseMediaSourceFactory = DefaultMediaSourceFactory(resolvingFactory)
        val mediaSourceFactory = SonoraMergingMediaSourceFactory(baseMediaSourceFactory)

        val renderersFactory = object : DefaultRenderersFactory(this) {
            override fun buildAudioSink(
                context: Context,
                enableFloatOutput: Boolean,
                enableAudioTrackPlaybackParams: Boolean
            ): AudioSink {
                return DefaultAudioSink.Builder(context)
                    .setEnableFloatOutput(true)
                    .setEnableAudioTrackPlaybackParams(true)
                    .setAudioProcessors(arrayOf(SonoraEqualizerEngine.audioProcessor))
                    .build()
            }
        }.setEnableAudioFloatOutput(true)
            .setEnableAudioTrackPlaybackParams(true)

        val loadControl = DefaultLoadControl.Builder()
            .setBufferDurationsMs(
                12_000, // minBufferMs
                45_000, // maxBufferMs
                350,    // bufferForPlaybackMs (fast start)
                1_000   // bufferForPlaybackAfterRebufferMs
            )
            .setPrioritizeTimeOverSizeThresholds(true)
            .build()

        val exoPlayer = ExoPlayer.Builder(this, renderersFactory)
            .setLoadControl(loadControl)
            .setMediaSourceFactory(mediaSourceFactory)
            .setAudioAttributes(audioAttributes, true)
            .setHandleAudioBecomingNoisy(true)
            .setWakeMode(C.WAKE_MODE_NETWORK)
            .setSeekBackIncrementMs(15_000L)
            .setSeekForwardIncrementMs(15_000L)
            .setVideoScalingMode(C.VIDEO_SCALING_MODE_SCALE_TO_FIT_WITH_CROPPING)
            .build()

        exoPlayer.addListener(object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                SonoraEqualizerEngine.attachAudioSession(audioSessionId)
            }
        })
        if (exoPlayer.audioSessionId != C.AUDIO_SESSION_ID_UNSET && exoPlayer.audioSessionId > 0) {
            SonoraEqualizerEngine.attachAudioSession(exoPlayer.audioSessionId)
        }

        val sessionPlayer = SonoraSessionPlayer(exoPlayer)
        val openAppIntent = Intent(this, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val sessionActivityPendingIntent = PendingIntent.getActivity(
            this,
            0,
            openAppIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val callback = object : MediaLibrarySession.Callback {
            override fun onConnect(
                session: MediaSession,
                controller: MediaSession.ControllerInfo
            ): MediaSession.ConnectionResult {
                val playerCommands = MediaSession.ConnectionResult.DEFAULT_PLAYER_COMMANDS
                    .buildUpon()
                    .add(Player.COMMAND_SEEK_TO_NEXT)
                    .add(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS)
                    .add(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM)
                    .add(Player.COMMAND_SEEK_FORWARD)
                    .add(Player.COMMAND_SEEK_BACK)
                    .build()
                val sessionCommands = MediaSession.ConnectionResult.DEFAULT_SESSION_AND_LIBRARY_COMMANDS
                return MediaSession.ConnectionResult.AcceptedResultBuilder(session)
                    .setAvailableSessionCommands(sessionCommands)
                    .setAvailablePlayerCommands(playerCommands)
                    .build()
            }

            override fun onGetLibraryRoot(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<MediaItem>> {
                val isRecent = params?.isRecent == true
                val rootId = if (isRecent) ROOT_RECENTS_ID else ROOT_BROWSE_ID
                val rootItem = MediaItem.Builder()
                    .setMediaId(rootId)
                    .setMediaMetadata(
                        MediaMetadata.Builder()
                            .setTitle("Sonora")
                            .setIsBrowsable(true)
                            .setIsPlayable(false)
                            .build()
                    )
                    .build()
                val rootParams = LibraryParams.Builder()
                    .setRecent(isRecent)
                    .build()
                return Futures.immediateFuture(LibraryResult.ofItem(rootItem, rootParams))
            }

            override fun onGetChildren(
                session: MediaLibrarySession,
                browser: MediaSession.ControllerInfo,
                parentId: String,
                page: Int,
                pageSize: Int,
                params: LibraryParams?
            ): ListenableFuture<LibraryResult<ImmutableList<MediaItem>>> {
                val last = SonoraResumptionStore.loadLastMediaItem(this@SonoraPlaybackService)?.first
                val items = if (last != null) ImmutableList.of(last) else ImmutableList.of()
                return Futures.immediateFuture(LibraryResult.ofItemList(items, params))
            }

            override fun onPlaybackResumption(
                mediaSession: MediaSession,
                controller: MediaSession.ControllerInfo
            ): ListenableFuture<MediaSession.MediaItemsWithStartPosition> {
                val restored = SonoraResumptionStore.loadLastMediaItem(this@SonoraPlaybackService)
                    ?: return Futures.immediateFailedFuture(
                        IllegalStateException("No recent Sonora track available to resume.")
                    )
                val (item, positionMs) = restored
                return Futures.immediateFuture(
                    MediaSession.MediaItemsWithStartPosition(
                        listOf(item),
                        0,
                        positionMs
                    )
                )
            }
        }

        mediaLibrarySession = MediaLibrarySession.Builder(this, sessionPlayer, callback)
            .setSessionActivity(sessionActivityPendingIntent)
            .build()
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaLibrarySession? {
        return mediaLibrarySession
    }

    override fun onTaskRemoved(rootIntent: Intent?) {
        val player = mediaLibrarySession?.player
        if (player == null || !player.playWhenReady || player.mediaItemCount == 0 || player.playbackState == Player.STATE_ENDED) {
            stopSelf()
        }
    }

    override fun onDestroy() {
        SonoraEqualizerEngine.releaseDsp()
        mediaLibrarySession?.run {
            player.release()
            release()
            mediaLibrarySession = null
        }
        super.onDestroy()
    }

    companion object {
        const val EXTRA_ADAPTIVE_VIDEO_URL = "sonora_adaptive_video_url"
        const val ROOT_BROWSE_ID = "sonora_root"
        const val ROOT_RECENTS_ID = "sonora_recents"
    }
}
