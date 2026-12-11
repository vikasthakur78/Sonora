package com.example.data

import android.net.Uri
import androidx.compose.runtime.Immutable
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.cancelChildren
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

enum class YouTubeMusicServerAvailability {
    CHECKING,
    AVAILABLE,
    LIMITED,
    UNAVAILABLE
}

@Immutable
data class YouTubeMusicServerStatus(
    val availability: YouTubeMusicServerAvailability = YouTubeMusicServerAvailability.CHECKING,
    val activeServerName: String = "YouTube Music Server",
    val reachableEndpoints: Int = 0,
    val lastLatencyMs: Long? = null,
    val detail: String = "Checking YouTube Music server availability…"
)

data class ExtractedAudioStream(
    val videoId: String,
    val url: String,
    val mimeType: String,
    val durationMs: Long,
    val isM4a: Boolean,
    val userAgent: String = YouTubeAudioExtractor.CHROME_UA,
    val sourceServerLabel: String = "YOUTUBE MUSIC SERVER",
    val bitrateKbps: Int = 0,
    val codecLabel: String = if (isM4a) "AAC" else "OPUS",
    val videoUrl: String? = null,
    val adaptiveVideoUrl: String? = null,
    val hlsVideoUrl: String? = null,
    val videoUserAgent: String? = null,
    val musicVideoType: String? = null
) {
    val hasVideo: Boolean
        get() = !musicVideoType.equals("MUSIC_VIDEO_TYPE_ATV", ignoreCase = true) &&
            (!videoUrl.isNullOrBlank() || !adaptiveVideoUrl.isNullOrBlank() || !hlsVideoUrl.isNullOrBlank())
}

class YouTubeAudioExtractor(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(4500, TimeUnit.MILLISECONDS)
        .readTimeout(6500, TimeUnit.MILLISECONDS)
        .callTimeout(9000, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build()
) {
    private data class CachedEntry(
        val stream: ExtractedAudioStream,
        val expiresAtMs: Long
    )

    private sealed interface WorkerOutcome {
        data class Success(val clientName: String, val stream: ExtractedAudioStream) : WorkerOutcome
        data class Failed(val clientName: String, val botBlocked: Boolean) : WorkerOutcome
    }

    private val streamCache = ConcurrentHashMap<String, CachedEntry>()
    private val failedStreamUrls = ConcurrentHashMap.newKeySet<String>()
    @Volatile
    private var botBlockedAtMs: Long = 0L
    @Volatile
    private var cachedVisitorData: Pair<String, Long>? = null

    private val _serverStatus = MutableStateFlow(YouTubeMusicServerStatus())
    val serverStatus: StateFlow<YouTubeMusicServerStatus> = _serverStatus.asStateFlow()

    fun invalidateStreamUrl(url: String) {
        failedStreamUrls.add(url)
        streamCache.entries.removeAll {
            it.value.stream.url == url ||
                it.value.stream.videoUrl == url ||
                it.value.stream.adaptiveVideoUrl == url ||
                it.value.stream.hlsVideoUrl == url
        }
    }

    fun wasBotBlockedRecently(): Boolean =
        botBlockedAtMs > 0L && (System.currentTimeMillis() - botBlockedAtMs) < BOT_BLOCK_COOLDOWN_MS

    fun resetBotBlockState() {
        botBlockedAtMs = 0L
        cachedVisitorData = null
    }

    suspend fun warmUp() = withContext(Dispatchers.IO) {
        runCatching { getOrFetchVisitorData() }
        Unit
    }

    suspend fun checkServerAvailability(): YouTubeMusicServerStatus = withContext(Dispatchers.IO) {
        _serverStatus.value = _serverStatus.value.copy(
            availability = YouTubeMusicServerAvailability.CHECKING,
            detail = "Checking YouTube Music server availability…"
        )
        val startedMs = System.currentTimeMillis()
        val visitorData = runCatching { getOrFetchVisitorData(forceRefresh = true) }.getOrNull()
        val directYtmOk = !visitorData.isNullOrBlank()

        val playerProbeOutcome = if (directYtmOk) {
            runCatching {
                val probeVideoId = "fHI8X4OXluQ"
                val firstOutcome = tryInnertubePlayerOutcome(
                    probeVideoId,
                    INNERTUBE_PROFILES.first(),
                    allowHls = true,
                    visitorData = visitorData
                )
                if (firstOutcome is WorkerOutcome.Success) {
                    firstOutcome
                } else {
                    val secondOutcome = tryInnertubePlayerOutcome(
                        probeVideoId,
                        INNERTUBE_PROFILES[1],
                        allowHls = true,
                        visitorData = visitorData
                    )
                    if (secondOutcome is WorkerOutcome.Success) secondOutcome else firstOutcome
                }
            }.getOrNull()
        } else {
            null
        }

        val directPlayerOk = playerProbeOutcome is WorkerOutcome.Success
        val directPlayerBotBlocked = (playerProbeOutcome as? WorkerOutcome.Failed)?.botBlocked == true
        if (directPlayerBotBlocked) {
            botBlockedAtMs = System.currentTimeMillis()
        } else if (directPlayerOk) {
            botBlockedAtMs = 0L
        }

        val latencyMs = (System.currentTimeMillis() - startedMs).coerceAtLeast(1L)
        val status = when {
            directPlayerOk -> YouTubeMusicServerStatus(
                availability = YouTubeMusicServerAvailability.AVAILABLE,
                activeServerName = "YouTube Music Server",
                reachableEndpoints = 1,
                lastLatencyMs = latencyMs,
                detail = "music.youtube.com online"
            )
            directYtmOk && directPlayerBotBlocked -> YouTubeMusicServerStatus(
                availability = YouTubeMusicServerAvailability.LIMITED,
                activeServerName = "YouTube Music (Bot Check)",
                reachableEndpoints = 1,
                lastLatencyMs = latencyMs,
                detail = "YouTube Music catalog online, but this network IP is bot-checked for media playback. Switch Wi-Fi or mobile data."
            )
            directYtmOk -> YouTubeMusicServerStatus(
                availability = YouTubeMusicServerAvailability.AVAILABLE,
                activeServerName = "YouTube Music Server",
                reachableEndpoints = 1,
                lastLatencyMs = latencyMs,
                detail = "music.youtube.com online"
            )
            else -> YouTubeMusicServerStatus(
                availability = YouTubeMusicServerAvailability.UNAVAILABLE,
                activeServerName = "YouTube Music Server",
                reachableEndpoints = 0,
                lastLatencyMs = latencyMs,
                detail = "YouTube Music server unreachable right now"
            )
        }
        _serverStatus.value = status
        status
    }

    suspend fun extractAudioStream(
        videoIds: List<String>,
        allowHls: Boolean = true
    ): ExtractedAudioStream? = withContext(Dispatchers.IO) {
        for (rawId in videoIds.take(3)) {
            val videoId = rawId.trim()
            if (!videoId.matches(VIDEO_ID_REGEX)) continue
            val cacheKey = if (allowHls) videoId else "${videoId}_direct"
            val cached = streamCache[cacheKey]
            if (cached != null &&
                System.currentTimeMillis() < cached.expiresAtMs - 60_000L &&
                !failedStreamUrls.contains(cached.stream.url)
            ) {
                registerStreamHeaders(cached.stream)
                markServerAvailable(cached.stream.sourceServerLabel)
                return@withContext cached.stream
            } else if (cached != null && failedStreamUrls.contains(cached.stream.url)) {
                streamCache.remove(cacheKey)
            }

            val resolved = extractForSingleVideoConcurrent(videoId, allowHls = allowHls)
            if (resolved != null) {
                botBlockedAtMs = 0L
                registerStreamHeaders(resolved)
                val expiry = parseExpireMs(resolved.url)
                    ?: (System.currentTimeMillis() + 3_600_000L)
                streamCache[cacheKey] = CachedEntry(resolved, expiry)
                markServerAvailable(resolved.sourceServerLabel)
                return@withContext resolved
            }
        }
        null
    }

    private fun markServerAvailable(serverLabel: String) {
        val current = _serverStatus.value
        _serverStatus.value = current.copy(
            availability = YouTubeMusicServerAvailability.AVAILABLE,
            activeServerName = "YouTube Music Server",
            reachableEndpoints = current.reachableEndpoints.coerceAtLeast(1),
            detail = "Streaming via $serverLabel"
        )
    }

    private suspend fun extractForSingleVideoConcurrent(
        videoId: String,
        allowHls: Boolean
    ): ExtractedAudioStream? = coroutineScope {
        val visitorData = withTimeoutOrNull(1_500L) {
            getOrFetchVisitorData()
        } ?: cachedVisitorData?.first
        val totalWorkers = INNERTUBE_PROFILES.size
        val channel = Channel<WorkerOutcome>(totalWorkers)

        // Direct YouTube Music InnerTube clients only (VISIONOS first per ytmusic-verification §4)
        for (profile in INNERTUBE_PROFILES) {
            launch(Dispatchers.IO) {
                val outcome = runCatching {
                    val res = tryInnertubePlayerOutcome(videoId, profile, allowHls, visitorData)
                    if (res is WorkerOutcome.Success) {
                        if (!failedStreamUrls.contains(res.stream.url) && verifyStreamReachable(res.stream)) {
                            res
                        } else {
                            WorkerOutcome.Failed(profile.clientName, botBlocked = false)
                        }
                    } else {
                        res
                    }
                }.getOrElse {
                    WorkerOutcome.Failed(profile.clientName, botBlocked = false)
                }
                channel.trySend(outcome)
            }
        }

        var fallbackProgressive: ExtractedAudioStream? = null
        var fallbackHls: ExtractedAudioStream? = null
        var progressiveGraceDeadlineMs = 0L
        var hlsDeadlineMs = 0L
        var botBlocks = 0
        var visionOsFinished = false

        for (idx in 0 until totalWorkers) {
            val now = System.currentTimeMillis()
            val timeoutMs = when {
                fallbackProgressive != null && !visionOsFinished ->
                    (progressiveGraceDeadlineMs - now).coerceAtLeast(1L)
                fallbackProgressive == null && fallbackHls != null ->
                    (hlsDeadlineMs - now).coerceAtLeast(1L)
                else -> -1L
            }
            val outcome = if (timeoutMs > 0L) {
                withTimeoutOrNull(timeoutMs) { channel.receive() } ?: break
            } else {
                channel.receive()
            }
            when (outcome) {
                is WorkerOutcome.Success -> {
                    if (outcome.clientName == "VISIONOS") visionOsFinished = true
                    val stream = outcome.stream
                    val isHls = stream.mimeType.equals("application/x-mpegURL", ignoreCase = true) ||
                        stream.url.contains(".m3u8", ignoreCase = true)
                    if (!isHls) {
                        if (outcome.clientName == "VISIONOS") {
                            coroutineContext.cancelChildren()
                            return@coroutineScope stream
                        }
                        if (fallbackProgressive == null ||
                            stream.bitrateKbps > fallbackProgressive.bitrateKbps
                        ) {
                            fallbackProgressive = stream
                        }
                        if (visionOsFinished) {
                            coroutineContext.cancelChildren()
                            return@coroutineScope fallbackProgressive
                        }
                        if (progressiveGraceDeadlineMs == 0L) {
                            progressiveGraceDeadlineMs = System.currentTimeMillis() + 260L
                        }
                    } else if (fallbackHls == null) {
                        fallbackHls = stream
                        hlsDeadlineMs = System.currentTimeMillis() + 450L
                    }
                }
                is WorkerOutcome.Failed -> {
                    if (outcome.clientName == "VISIONOS") {
                        visionOsFinished = true
                        if (fallbackProgressive != null) {
                            coroutineContext.cancelChildren()
                            return@coroutineScope fallbackProgressive
                        }
                    }
                    if (outcome.botBlocked) {
                        botBlocks++
                    }
                }
            }
        }
        coroutineContext.cancelChildren()
        if (fallbackProgressive != null) {
            return@coroutineScope fallbackProgressive
        }
        if (fallbackHls == null && botBlocks >= 2) {
            botBlockedAtMs = System.currentTimeMillis()
        }
        fallbackHls
    }

    private fun getOrFetchVisitorData(forceRefresh: Boolean = false): String? {
        val existing = cachedVisitorData
        if (!forceRefresh && existing != null && System.currentTimeMillis() - existing.second < 600_000L) {
            return existing.first
        }
        val fetched = runCatching {
            val ytmPayload =
                """{"context":{"client":{"clientName":"WEB_REMIX","clientVersion":"1.20261031.09.00","hl":"en","gl":"US"}}}"""
            val ytmReq = Request.Builder()
                .url("https://music.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
                .header("User-Agent", CHROME_UA)
                .header("Origin", "https://music.youtube.com")
                .header("Referer", "https://music.youtube.com/")
                .header("Content-Type", "application/json")
                .post(ytmPayload.toRequestBody("application/json".toMediaType()))
                .build()
            client.newCall(ytmReq).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val json = JSONObject(resp.body?.string() ?: return@use null)
                json.optJSONObject("responseContext")?.optString("visitorData")
                    ?.takeIf { it.isNotBlank() && it.length <= MAX_VISITOR_DATA_LEN }
            }
        }.getOrNull()
        if (fetched != null) {
            cachedVisitorData = fetched to System.currentTimeMillis()
        }
        return fetched
    }

    private fun tryInnertubePlayerOutcome(
        videoId: String,
        profile: ClientProfile,
        allowHls: Boolean,
        visitorData: String? = null
    ): WorkerOutcome {
        return runCatching {
            val clientJson = JSONObject().apply {
                put("clientName", profile.clientName)
                put("clientVersion", profile.clientVersion)
                put("hl", "en")
                put("gl", "US")
                visitorData?.let { put("visitorData", it) }
                profile.osName?.let { put("osName", it) }
                profile.osVersion?.let { put("osVersion", it) }
                profile.deviceMake?.let { put("deviceMake", it) }
                profile.deviceModel?.let { put("deviceModel", it) }
                profile.androidSdkVersion?.let { put("androidSdkVersion", it) }
            }
            val contextJson = JSONObject().apply {
                put("client", clientJson)
            }
            val payload = JSONObject().apply {
                put("videoId", videoId)
                put("contentCheckOk", true)
                put("racyCheckOk", true)
                put("context", contextJson)
            }.toString()

            val endpoint = "${profile.host}/youtubei/v1/player?prettyPrint=false"
            val reqBuilder = Request.Builder()
                .url(endpoint)
                .header("User-Agent", profile.userAgent)
                .header("Content-Type", "application/json")
                .header("Accept", "application/json")
                .header("Origin", profile.host)
                .header("Referer", "${profile.host}/")
                .header("X-YouTube-Client-Name", profile.clientHeaderId)
                .header("X-YouTube-Client-Version", profile.clientVersion)
            visitorData?.let { reqBuilder.header("X-Goog-Visitor-Id", it) }

            client.newCall(reqBuilder.post(payload.toRequestBody("application/json".toMediaType())).build()).execute().use { response ->
                if (!response.isSuccessful) {
                    return WorkerOutcome.Failed(profile.clientName, botBlocked = false)
                }
                val body = response.body?.string()
                    ?: return WorkerOutcome.Failed(profile.clientName, botBlocked = false)
                val root = JSONObject(body)
                if (isPlayerBotBlocked(root)) {
                    return WorkerOutcome.Failed(profile.clientName, botBlocked = true)
                }
                val parsed = parseInnertubePlayerResponse(
                    videoId = videoId,
                    root = root,
                    allowHls = allowHls,
                    userAgent = profile.userAgent
                )
                if (parsed != null) {
                    WorkerOutcome.Success(profile.clientName, parsed)
                } else {
                    WorkerOutcome.Failed(profile.clientName, botBlocked = false)
                }
            }
        }.getOrElse {
            WorkerOutcome.Failed(profile.clientName, botBlocked = false)
        }
    }

    internal fun isPlayerBotBlocked(root: JSONObject): Boolean {
        val playability = root.optJSONObject("playabilityStatus") ?: return false
        val status = playability.optString("status")
        val reason = playability.optString("reason")
        if (status.equals("LOGIN_REQUIRED", ignoreCase = true)) return true
        return reason.contains("not a bot", ignoreCase = true) ||
            reason.contains("Sign in to confirm", ignoreCase = true)
    }

    internal fun parseInnertubePlayerResponse(
        videoId: String,
        root: JSONObject,
        allowHls: Boolean = true,
        userAgent: String = CHROME_UA
    ): ExtractedAudioStream? {
        val status = root.optJSONObject("playabilityStatus")?.optString("status").orEmpty()
        if (status.isNotEmpty() && !status.equals("OK", ignoreCase = true)) {
            return null
        }

        val streamingData = root.optJSONObject("streamingData") ?: return null
        val adaptive = streamingData.optJSONArray("adaptiveFormats") ?: JSONArray()
        val formats = streamingData.optJSONArray("formats") ?: JSONArray()
        val videoDetails = root.optJSONObject("videoDetails")
        val videoDurationMs = videoDetails
            ?.optString("lengthSeconds")
            ?.toLongOrNull()
            ?.times(1000L)
            ?: 0L
        val musicVideoType = videoDetails
            ?.optString("musicVideoType")
            ?.takeIf { it.isNotBlank() }

        // 1. Best muxed video+audio format (e.g. itag 22 720p or itag 18 360p)
        var bestMuxedVideoUrl: String? = null
        var bestMuxedScore = Int.MIN_VALUE
        var fallbackMuxedStream: ExtractedAudioStream? = null
        for (i in 0 until formats.length()) {
            val fmt = formats.optJSONObject(i) ?: continue
            val directUrl = fmt.optString("url").trim()
            if (!directUrl.startsWith("http") || failedStreamUrls.contains(directUrl)) continue
            val mime = fmt.optString("mimeType").lowercase()
            val height = fmt.optInt("height", 0)
            val approxMs = fmt.optString("approxDurationMs").toLongOrNull() ?: 0L
            val durMs = approxMs.takeIf { it > 0L } ?: videoDurationMs.takeIf { it > 0L } ?: 180_000L

            if (mime.startsWith("video/")) {
                val score = when {
                    height in 360..720 -> 1000 + height
                    height > 720 -> 900 - (height - 720)
                    else -> height
                } + if (mime.contains("mp4")) 200 else 0
                if (score > bestMuxedScore) {
                    bestMuxedScore = score
                    bestMuxedVideoUrl = directUrl
                }
            }
            if (fallbackMuxedStream == null) {
                fallbackMuxedStream = ExtractedAudioStream(
                    videoId = videoId,
                    url = directUrl,
                    mimeType = mime.substringBefore(';').ifBlank { "video/mp4" },
                    durationMs = durMs,
                    isM4a = mime.contains("mp4"),
                    userAgent = userAgent,
                    videoUrl = directUrl.takeIf { mime.startsWith("video/") },
                    videoUserAgent = userAgent.takeIf { mime.startsWith("video/") },
                    musicVideoType = musicVideoType
                )
            }
        }

        // 2. Best non-DRC adaptive audio (prefer highest bitrate: Opus ~160kbps itag 251 >= AAC ~128kbps itag 140)
        //    + best adaptive video (prefer 360p-720p H.264/MP4)
        var bestAudio: ExtractedAudioStream? = null
        var bestAudioScore = Long.MIN_VALUE
        var bestAdaptiveVideoUrl: String? = null
        var bestAdaptiveVideoScore = Int.MIN_VALUE

        for (i in 0 until adaptive.length()) {
            val fmt = adaptive.optJSONObject(i) ?: continue
            val mime = fmt.optString("mimeType").lowercase()
            val directUrl = fmt.optString("url").trim()
            if (!directUrl.startsWith("http") || failedStreamUrls.contains(directUrl)) continue

            if (mime.startsWith("audio/")) {
                // Exclude dynamic-range-compressed variants per ytmusic-verification §4
                val isDrc = fmt.optBoolean("isDrc", false) ||
                    directUrl.contains("xtags=drc", ignoreCase = true) ||
                    fmt.optJSONObject("audioTrack")?.optString("id")?.contains("drc", ignoreCase = true) == true
                if (isDrc) continue

                val bitrate = fmt.optLong("bitrate", 0L)
                val bitrateKbps = (bitrate / 1000L).toInt().coerceAtLeast(0)
                val approxMs = fmt.optString("approxDurationMs").toLongOrNull() ?: 0L
                val durMs = approxMs.takeIf { it > 0L } ?: videoDurationMs.takeIf { it > 0L } ?: 180_000L
                val isMp4 = mime.startsWith("audio/mp4")
                val codec = when {
                    mime.contains("opus") || mime.startsWith("audio/webm") -> "OPUS"
                    isMp4 -> "AAC"
                    else -> "AUDIO"
                }

                // Rank primarily by bitrate (quantized to ~8kbps bands) and prefer Opus/AAC cleanly
                val band = (bitrate / 8_000L) * 10L
                val codecTieBreaker = if (codec == "OPUS") 2L else if (isMp4) 1L else 0L
                val score = band + codecTieBreaker

                if (score > bestAudioScore) {
                    bestAudioScore = score
                    bestAudio = ExtractedAudioStream(
                        videoId = videoId,
                        url = directUrl,
                        mimeType = mime.substringBefore(';'),
                        durationMs = durMs,
                        isM4a = isMp4,
                        userAgent = userAgent,
                        bitrateKbps = bitrateKbps,
                        codecLabel = codec,
                        musicVideoType = musicVideoType
                    )
                }
            } else if (mime.startsWith("video/")) {
                val height = fmt.optInt("height", 0)
                if (height > 1080) continue
                val isMp4Avc = mime.contains("video/mp4") && mime.contains("avc")
                val isMp4 = mime.contains("video/mp4")
                val score = when {
                    isMp4Avc -> 2000
                    isMp4 -> 1500
                    else -> 500
                } + when {
                    height in 480..720 -> 500 + height
                    height in 360..479 -> 300 + height
                    height > 720 -> 200 + (1080 - height)
                    else -> height
                }
                if (score > bestAdaptiveVideoScore) {
                    bestAdaptiveVideoScore = score
                    bestAdaptiveVideoUrl = directUrl
                }
            }
        }

        val hlsUrl = if (allowHls) {
            streamingData.optString("hlsManifestUrl").trim()
                .takeIf { it.startsWith("http") && !failedStreamUrls.contains(it) }
        } else {
            null
        }

        val chosenAudio = bestAudio
        if (chosenAudio != null) {
            return chosenAudio.copy(
                videoUrl = bestMuxedVideoUrl,
                adaptiveVideoUrl = bestAdaptiveVideoUrl,
                hlsVideoUrl = hlsUrl,
                videoUserAgent = userAgent.takeIf {
                    bestMuxedVideoUrl != null || bestAdaptiveVideoUrl != null || hlsUrl != null
                }
            )
        }

        if (hlsUrl != null) {
            return ExtractedAudioStream(
                videoId = videoId,
                url = hlsUrl,
                mimeType = "application/x-mpegURL",
                durationMs = videoDurationMs.takeIf { it > 0L } ?: 180_000L,
                isM4a = false,
                userAgent = userAgent,
                codecLabel = "HLS",
                videoUrl = bestMuxedVideoUrl,
                adaptiveVideoUrl = bestAdaptiveVideoUrl,
                hlsVideoUrl = hlsUrl,
                videoUserAgent = userAgent,
                musicVideoType = musicVideoType
            )
        }

        return fallbackMuxedStream
    }

    private fun verifyStreamReachable(stream: ExtractedAudioStream): Boolean {
        return runCatching {
            val isHls = stream.mimeType.equals("application/x-mpegURL", ignoreCase = true) ||
                stream.url.contains(".m3u8", ignoreCase = true)
            if (!isHls) {
                return@runCatching probeMediaSegment(stream.url, stream.userAgent)
            }

            var playlistUrl = stream.url
            for (hop in 0 until 2) {
                val req = Request.Builder()
                    .url(playlistUrl)
                    .header("User-Agent", stream.userAgent)
                    .build()
                val bodyText = client.newCall(req).execute().use { resp ->
                    val ctype = resp.header("Content-Type").orEmpty().lowercase()
                    if (!resp.isSuccessful || ctype.contains("text/html")) return@runCatching false
                    resp.body?.string()
                } ?: return@runCatching false

                if (!bodyText.contains("#EXTM3U")) return@runCatching false

                val nextUrl = extractHlsChildUri(bodyText, playlistUrl) ?: return@runCatching false
                if (nextUrl.contains(".m3u8", ignoreCase = true) ||
                    nextUrl.contains("/hls_playlist/", ignoreCase = true)
                ) {
                    playlistUrl = nextUrl
                } else {
                    return@runCatching probeMediaSegment(nextUrl, stream.userAgent)
                }
            }
            false
        }.getOrDefault(false)
    }

    internal fun extractHlsChildUri(playlistText: String, basePlaylistUrl: String? = null): String? {
        fun resolveCandidate(raw: String?): String? {
            val trimmed = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (trimmed.startsWith("http://") || trimmed.startsWith("https://")) return trimmed
            if (basePlaylistUrl.isNullOrBlank()) return null
            return runCatching { java.net.URI(basePlaylistUrl).resolve(trimmed).toString() }.getOrNull()
        }

        val audioUriMatch = Regex("""#EXT-X-MEDIA:[^\n]*TYPE=AUDIO[^\n]*URI="([^"]+)"""")
            .find(playlistText)
            ?.groupValues
            ?.getOrNull(1)
        resolveCandidate(audioUriMatch)?.let { return it }

        val mapUriMatch = Regex("""#EXT-X-MAP:[^\n]*URI="([^"]+)"""")
            .find(playlistText)
            ?.groupValues
            ?.getOrNull(1)
        resolveCandidate(mapUriMatch)?.let { return it }

        return playlistText.lineSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .mapNotNull(::resolveCandidate)
            .firstOrNull()
    }

    private fun probeMediaSegment(
        url: String,
        userAgent: String
    ): Boolean {
        val urlHasInlineRange = url.contains("/range/", ignoreCase = true) ||
            url.contains("range=", ignoreCase = true) ||
            url.contains("/sq/", ignoreCase = true) ||
            url.contains("sq=", ignoreCase = true)

        if (!urlHasInlineRange) {
            val headOk = executeByteProbe(url, userAgent, rangeHeader = "bytes=0-16383")
            if (headOk) {
                val clen = parseClen(url)
                if (clen != null && clen > 32_768L) {
                    return executeByteProbe(url, userAgent, rangeHeader = "bytes=${clen - 2}-${clen - 1}")
                }
                return true
            }
        }
        return executeByteProbe(url, userAgent, rangeHeader = null)
    }

    private fun parseClen(url: String): Long? {
        val uri = runCatching { Uri.parse(url) }.getOrNull() ?: return null
        uri.getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }?.let { return it }
        val segs = uri.pathSegments
        val idx = segs.indexOf("clen")
        if (idx >= 0 && idx + 1 < segs.size) {
            return segs[idx + 1].toLongOrNull()?.takeIf { it > 0L }
        }
        return null
    }

    private fun executeByteProbe(
        url: String,
        userAgent: String,
        rangeHeader: String?
    ): Boolean {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", userAgent)
        if (rangeHeader != null) {
            builder.header("Range", rangeHeader)
        }
        return client.newCall(builder.build()).execute().use { resp ->
            val ctype = resp.header("Content-Type").orEmpty().lowercase()
            if (!resp.isSuccessful || ctype.contains("text/html")) return@use false
            val bytes = resp.body?.byteStream()?.use { stream ->
                val buf = ByteArray(16)
                stream.read(buf)
            } ?: -1
            bytes > 0
        }
    }

    private fun parseExpireMs(url: String): Long? {
        val raw = Regex("[?&/](?:expire|expire%3D)(\\d+)").find(url)?.groupValues?.getOrNull(1)
        return raw?.toLongOrNull()?.times(1000L)
    }

    private data class ClientProfile(
        val clientName: String,
        val clientVersion: String,
        val clientHeaderId: String,
        val userAgent: String,
        val host: String = YOUTUBE_MUSIC_HOST,
        val osName: String? = null,
        val osVersion: String? = null,
        val deviceMake: String? = null,
        val deviceModel: String? = null,
        val androidSdkVersion: Int? = null
    )

    companion object {
        private const val YOUTUBE_MUSIC_HOST = "https://music.youtube.com"
        private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
        internal const val CHROME_UA =
            "Mozilla/5.0 (Linux; Android 14; Pixel 8) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Mobile Safari/537.36"
        internal const val DESKTOP_CHROME_UA =
            "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/126.0.0.0 Safari/537.36"
        private const val VISIONOS_UA =
            "com.google.ios.youtube/1.02 (RealityDevice14,1; U; CPU visionOS 25_6_0 like Mac OS X)"
        private const val ANDROID_VR_UA =
            "com.google.android.apps.youtube.vr.oculus/1.65.10 (Linux; U; Android 12L; eureka-user Build/SQ3A.220605.009.A1) gzip"
        private const val ANDROID_UA =
            "com.google.android.youtube/21.03.36 (Linux; U; Android 16; en_US) gzip"
        private const val IOS_UA =
            "com.google.ios.youtube/21.03.2 (iPhone16,2; U; CPU iOS 18_7_2 like Mac OS X)"
        private const val ANDROID_CREATOR_UA =
            "com.google.android.apps.youtube.creator/24.42.100 (Linux; U; Android 14; Pixel 8) gzip"
        private const val IOS_MUSIC_UA =
            "com.google.ios.youtubemusic/7.29.52 (iPhone16,2; U; CPU iOS 18_3_1 like Mac OS X)"
        private const val ANDROID_MUSIC_UA =
            "com.google.android.apps.youtube.music/8.02.53 (Linux; U; Android 14; Pixel 8) gzip"
        private const val TVHTML5_UA =
            "Mozilla/5.0 (ChromiumStylePlatform) Cobalt/Version"

        private val activeUrlUserAgents = ConcurrentHashMap<String, String>()
        private val activeStreamTokensToUa = ConcurrentHashMap<String, String>()
        @Volatile
        private var lastGoogleVideoUa: String? = null

        private val INNERTUBE_PROFILES = listOf(
            ClientProfile(
                clientName = "VISIONOS",
                clientVersion = "1.02",
                clientHeaderId = "101",
                userAgent = VISIONOS_UA,
                host = YOUTUBE_MUSIC_HOST,
                osName = "visionOS",
                osVersion = "25.6.0.23O471",
                deviceMake = "Apple",
                deviceModel = "RealityDevice14,1"
            ),
            ClientProfile(
                clientName = "ANDROID_VR",
                clientVersion = "1.65.10",
                clientHeaderId = "28",
                userAgent = ANDROID_VR_UA,
                host = YOUTUBE_MUSIC_HOST,
                osName = "Android",
                osVersion = "12L",
                deviceMake = "Oculus",
                deviceModel = "Quest 3",
                androidSdkVersion = 32
            ),
            ClientProfile(
                clientName = "IOS",
                clientVersion = "21.03.2",
                clientHeaderId = "5",
                userAgent = IOS_UA,
                host = YOUTUBE_MUSIC_HOST,
                osName = "iOS",
                osVersion = "18.7.2.22H124",
                deviceMake = "Apple",
                deviceModel = "iPhone16,2"
            ),
            ClientProfile(
                clientName = "ANDROID",
                clientVersion = "21.03.36",
                clientHeaderId = "3",
                userAgent = ANDROID_UA,
                host = YOUTUBE_MUSIC_HOST,
                osName = "Android",
                osVersion = "16",
                androidSdkVersion = 36
            )
        )

        private const val BOT_BLOCK_COOLDOWN_MS = 15_000L
        private const val MAX_VISITOR_DATA_LEN = 2_000

        internal fun registerExternalHeaders(url: String, userAgent: String) {
            if (activeUrlUserAgents.size > 64) {
                activeUrlUserAgents.clear()
            }
            activeUrlUserAgents[url] = userAgent
            extractStreamTokenKey(url)?.let { token ->
                if (activeStreamTokensToUa.size > 64) {
                    activeStreamTokensToUa.clear()
                }
                activeStreamTokensToUa[token] = userAgent
            }
        }

        private fun extractStreamTokenKey(urlString: String): String? {
            val uri = runCatching { Uri.parse(urlString) }.getOrNull() ?: return null
            val ei = uri.getQueryParameter("ei")?.takeIf { it.isNotBlank() }
                ?: run {
                    val segs = uri.pathSegments
                    val idx = segs.indexOf("ei")
                    if (idx >= 0 && idx + 1 < segs.size) segs[idx + 1] else null
                }
            if (!ei.isNullOrBlank()) return "ei:$ei"
            val id = uri.getQueryParameter("id")?.takeIf { it.isNotBlank() }
                ?: run {
                    val segs = uri.pathSegments
                    val idx = segs.indexOf("id")
                    if (idx >= 0 && idx + 1 < segs.size) segs[idx + 1] else null
                }
            return id?.let { "id:$it" }
        }

        private fun registerStreamHeaders(stream: ExtractedAudioStream) {
            registerExternalHeaders(stream.url, stream.userAgent)
            val videoUa = stream.videoUserAgent ?: stream.userAgent
            stream.videoUrl?.let { registerExternalHeaders(it, videoUa) }
            stream.adaptiveVideoUrl?.let { registerExternalHeaders(it, videoUa) }
            stream.hlsVideoUrl?.let { registerExternalHeaders(it, videoUa) }
            val host = runCatching { Uri.parse(stream.url).host.orEmpty() }.getOrDefault("")
            if (host.contains("googlevideo.com", ignoreCase = true)) {
                lastGoogleVideoUa = stream.userAgent
            }
        }

        private fun userAgentForClientTag(tag: String?): String? = when (tag?.uppercase()) {
            "VISIONOS" -> VISIONOS_UA
            "ANDROID_VR" -> ANDROID_VR_UA
            "ANDROID" -> ANDROID_UA
            "IOS" -> IOS_UA
            "IOS_MUSIC" -> IOS_MUSIC_UA
            "ANDROID_MUSIC" -> ANDROID_MUSIC_UA
            "ANDROID_CREATOR" -> ANDROID_CREATOR_UA
            "TVHTML5_SIMPLY_EMBEDDED_PLAYER" -> TVHTML5_UA
            "WEB", "WEB_REMIX", "WEB_EMBEDDED_PLAYER", "MWEB" -> CHROME_UA
            else -> null
        }

        fun resolveUserAgentForUrl(urlString: String): String? {
            val uri = runCatching { Uri.parse(urlString) }.getOrNull() ?: return null
            userAgentForClientTag(uri.getQueryParameter("c"))?.let { return it }
            val segments = uri.pathSegments
            val cIdx = segments.indexOf("c")
            if (cIdx >= 0 && cIdx + 1 < segments.size) {
                userAgentForClientTag(segments[cIdx + 1])?.let { return it }
            }
            return null
        }

        fun resolveRequestHeaders(uri: Uri): Map<String, String> {
            val urlString = uri.toString()
            activeUrlUserAgents[urlString]?.let { ua ->
                return mapOf("User-Agent" to ua)
            }
            extractStreamTokenKey(urlString)?.let { token ->
                activeStreamTokensToUa[token]?.let { ua ->
                    return mapOf("User-Agent" to ua)
                }
            }
            val host = uri.host.orEmpty()
            if (!host.contains("googlevideo.com", ignoreCase = true)) return emptyMap()

            resolveUserAgentForUrl(urlString)?.let { ua ->
                return mapOf("User-Agent" to ua)
            }
            lastGoogleVideoUa?.let { ua ->
                return mapOf("User-Agent" to ua)
            }
            return emptyMap()
        }
    }
}
