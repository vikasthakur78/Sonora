package com.example.data

import com.example.model.ExternalPlatform
import com.example.model.FetchedExternalPlaylist
import com.example.model.ImportedTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit
import java.util.regex.Pattern

class ExternalPlaylistImporter(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(15, TimeUnit.SECONDS)
        .readTimeout(20, TimeUnit.SECONDS)
        .followRedirects(true)
        .build(),
    private val audioStreamResolver: AudioStreamResolver = AudioStreamResolver(client),
    private val youTubeApiService: YouTubeApiService = YouTubeApiService(client = client)
) {
    suspend fun importFromInput(
        rawInput: String,
        platformHint: ExternalPlatform
    ): Result<FetchedExternalPlaylist> = withContext(Dispatchers.IO) {
        try {
            val input = rawInput.trim()
            if (input.isEmpty()) {
                return@withContext Result.failure(
                    IllegalArgumentException("Paste a YouTube or Spotify playlist link.")
                )
            }

            val detected = detectPlatformAndId(input, platformHint)
                ?: return@withContext Result.failure(
                    IllegalArgumentException(
                        "Could not recognize a YouTube or Spotify playlist URL or ID. " +
                            "Example: open.spotify.com/playlist/... or youtube.com/playlist?list=..."
                    )
                )

            when (detected.first) {
                "SPOTIFY" -> Result.success(fetchSpotifyPlaylist(detected.second))
                "YOUTUBE" -> Result.success(fetchYouTubePlaylist(detected.second))
                else -> Result.failure(IllegalArgumentException("Unsupported platform"))
            }
        } catch (e: Exception) {
            Result.failure(e)
        }
    }

    private fun detectPlatformAndId(
        input: String,
        hint: ExternalPlatform
    ): Pair<String, String>? {
        // Spotify URI or URL
        val spUriRegex = Pattern.compile("spotify:playlist:([a-zA-Z0-9]+)")
        val spUriMatch = spUriRegex.matcher(input)
        if (spUriMatch.find()) {
            return "SPOTIFY" to spUriMatch.group(1)!!
        }

        val spUrlRegex = Pattern.compile("open\\.spotify\\.com/(?:embed/)?playlist/([a-zA-Z0-9]+)")
        val spUrlMatch = spUrlRegex.matcher(input)
        if (spUrlMatch.find()) {
            return "SPOTIFY" to spUrlMatch.group(1)!!
        }

        // YouTube / YouTube Music URL with ?list= or &list=
        val ytListRegex = Pattern.compile("[?&]list=([a-zA-Z0-9_-]+)")
        val ytListMatch = ytListRegex.matcher(input)
        if (ytListMatch.find()) {
            return "YOUTUBE" to ytListMatch.group(1)!!
        }

        // Raw ID fallback based on hint or prefix
        val cleanId = input.substringBefore('?').substringBefore('&').trim()
        if (hint == ExternalPlatform.SPOTIFY && cleanId.matches(Regex("^[a-zA-Z0-9]{16,32}$"))) {
            return "SPOTIFY" to cleanId
        }
        if (hint == ExternalPlatform.YOUTUBE && cleanId.matches(Regex("^[a-zA-Z0-9_-]{10,64}$"))) {
            return "YOUTUBE" to cleanId
        }
        if (cleanId.startsWith("PL") || cleanId.startsWith("OLAK") || cleanId.startsWith("UU") || cleanId.startsWith("RD")) {
            return "YOUTUBE" to cleanId
        }
        if (cleanId.matches(Regex("^[a-zA-Z0-9]{22}$"))) {
            return "SPOTIFY" to cleanId
        }
        return null
    }

    private suspend fun fetchSpotifyPlaylist(playlistId: String): FetchedExternalPlaylist {
        val embedUrl = "https://open.spotify.com/embed/playlist/$playlistId"
        val sourceUrl = "https://open.spotify.com/playlist/$playlistId"
        val html = executeGet(embedUrl)

        val matcher = Pattern.compile(
            "<script id=\"__NEXT_DATA__\" type=\"application/json\">(.*?)</script>",
            Pattern.DOTALL
        ).matcher(html)
        if (!matcher.find()) {
            throw IllegalStateException("Spotify playlist could not be loaded. Make sure the playlist is Public.")
        }

        val root = JSONObject(matcher.group(1)!!)
        val entity = root.optJSONObject("props")
            ?.optJSONObject("pageProps")
            ?.optJSONObject("state")
            ?.optJSONObject("data")
            ?.optJSONObject("entity")
            ?: throw IllegalStateException("Playlist appears private or unavailable on Spotify.")

        val title = entity.optString("name")
            .ifBlank { entity.optString("title") }
            .ifBlank { "Spotify Playlist" }
            .take(80)

        var artworkUrl = entity.optJSONObject("coverArt")
            ?.optJSONArray("sources")
            ?.optJSONObject(0)
            ?.optString("url")
            ?.takeIf { it.startsWith("http") }

        if (artworkUrl == null) {
            val imgs = entity.optJSONObject("visualIdentity")?.optJSONArray("image")
            if (imgs != null && imgs.length() > 0) {
                artworkUrl = imgs.optJSONObject(imgs.length() - 1)
                    ?.optString("url")
                    ?.takeIf { it.startsWith("http") }
            }
        }

        val trackArray = entity.optJSONArray("trackList") ?: JSONArray()
        val tracks = mutableListOf<ImportedTrack>()
        for (i in 0 until minOf(trackArray.length(), 100)) {
            val item = trackArray.optJSONObject(i) ?: continue
            val uri = item.optString("uri")
            val rawId = uri.substringAfterLast(":").ifBlank { "${playlistId}_$i" }
            val safeId = "sp_${sanitizeId(rawId)}".take(96)
            val trackTitle = item.optString("title").trim().ifBlank { "Untitled Track" }.take(160)
            val artist = item.optString("subtitle")
                .replace('\u00A0', ' ')
                .trim()
                .ifBlank { "Spotify Artist" }
                .take(160)
            val durationMs = item.optLong("duration", 180_000L).coerceIn(0L, 36_000_000L)

            tracks.add(
                ImportedTrack(
                    trackId = safeId,
                    sourcePlatform = "SPOTIFY",
                    title = trackTitle,
                    artist = artist,
                    album = title,
                    artworkUrl = artworkUrl?.take(500) ?: "",
                    externalUrl = "https://open.spotify.com/track/$rawId".take(500),
                    previewUrl = null,
                    durationMs = durationMs
                )
            )
        }

        if (tracks.isEmpty()) {
            throw IllegalStateException("No playable tracks found in this Spotify playlist. Ensure it is public.")
        }

        return FetchedExternalPlaylist(
            platform = "SPOTIFY",
            title = title,
            description = "Imported from Spotify • ${tracks.size} tracks",
            sourceUrl = sourceUrl,
            artworkUrl = artworkUrl?.take(500),
            tracks = tracks
        )
    }

    private suspend fun fetchYouTubePlaylist(playlistId: String): FetchedExternalPlaylist {
        val ytmApiResult = runCatching { youTubeApiService.fetchYouTubeMusicPlaylist(playlistId) }
        if (ytmApiResult.isSuccess) {
            return ytmApiResult.getOrThrow()
        }

        val sourceUrl = "https://music.youtube.com/playlist?list=$playlistId"
        val html = executeGet(
            url = sourceUrl,
            extraCookie = "CONSENT=YES+cb.20210328-17-p0.en+FX+667"
        )

        val matcher = Pattern.compile(
            "var ytInitialData = (\\{.*?\\});</script>",
            Pattern.DOTALL
        ).matcher(html)
        if (!matcher.find()) {
            throw IllegalStateException("YouTube Music playlist data unavailable. Make sure the playlist is Public or Unlisted.")
        }

        val root = JSONObject(matcher.group(1)!!)
        val playlistTitle = root.optJSONObject("metadata")
            ?.optJSONObject("playlistMetadataRenderer")
            ?.optString("title")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(80)
            ?: "YouTube Music Playlist"

        val tracks = mutableListOf<ImportedTrack>()
        val seenIds = mutableSetOf<String>()
        collectYouTubeTracks(root, playlistTitle, tracks, seenIds)

        if (tracks.isEmpty()) {
            throw IllegalStateException("No songs found in this YouTube Music playlist. Ensure it is Public or Unlisted.")
        }

        val coverArtwork = tracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl

        return FetchedExternalPlaylist(
            platform = "YOUTUBE",
            title = playlistTitle,
            description = "Imported from YouTube Music • ${tracks.size} tracks",
            sourceUrl = sourceUrl,
            artworkUrl = coverArtwork,
            tracks = tracks
        )
    }

    private fun collectYouTubeTracks(
        node: Any?,
        playlistTitle: String,
        out: MutableList<ImportedTrack>,
        seenIds: MutableSet<String>
    ) {
        if (out.size >= 100 || node == null) return
        when (node) {
            is JSONObject -> {
                val lockup = node.optJSONObject("lockupViewModel")
                if (lockup != null) {
                    parseLockupViewModel(lockup, playlistTitle)?.let { track ->
                        if (seenIds.add(track.trackId)) out.add(track)
                    }
                    return
                }
                val classic = node.optJSONObject("playlistVideoRenderer")
                if (classic != null) {
                    parseClassicVideoRenderer(classic, playlistTitle)?.let { track ->
                        if (seenIds.add(track.trackId)) out.add(track)
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext() && out.size < 100) {
                    val key = keys.next()
                    collectYouTubeTracks(node.opt(key), playlistTitle, out, seenIds)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (out.size >= 100) break
                    collectYouTubeTracks(node.opt(i), playlistTitle, out, seenIds)
                }
            }
        }
    }

    private fun parseLockupViewModel(obj: JSONObject, playlistTitle: String): ImportedTrack? {
        val videoId = obj.optString("contentId").trim()
        if (videoId.isBlank()) return null

        val lockupMeta = obj.optJSONObject("metadata")?.optJSONObject("lockupMetadataViewModel")
        val title = lockupMeta?.optJSONObject("title")?.optString("content")?.trim()
            ?.takeIf { it.isNotEmpty() }?.take(160) ?: return null

        val rows = lockupMeta.optJSONObject("metadata")
            ?.optJSONObject("contentMetadataViewModel")
            ?.optJSONArray("metadataRows")
        val artist = rows?.optJSONObject(0)
            ?.optJSONArray("metadataParts")
            ?.optJSONObject(0)
            ?.optJSONObject("text")
            ?.optString("content")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(160)
            ?: "YouTube Artist"

        val thumbView = obj.optJSONObject("contentImage")?.optJSONObject("thumbnailViewModel")
        val sources = thumbView?.optJSONObject("image")?.optJSONArray("sources")
        val artworkUrl = if (sources != null && sources.length() > 0) {
            sources.optJSONObject(sources.length() - 1)?.optString("url")
        } else null

        var durationMs = 180_000L
        val overlays = thumbView?.optJSONArray("overlays")
        if (overlays != null) {
            for (i in 0 until overlays.length()) {
                val badges = overlays.optJSONObject(i)
                    ?.optJSONObject("thumbnailBottomOverlayViewModel")
                    ?.optJSONArray("badges")
                val badgeText = badges?.optJSONObject(0)
                    ?.optJSONObject("thumbnailBadgeViewModel")
                    ?.optString("text")
                val parsed = parseDurationText(badgeText)
                if (parsed > 0L) {
                    durationMs = parsed
                    break
                }
            }
        }

        val safeArt = (artworkUrl?.takeIf { it.startsWith("http") }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg").take(500)

        return ImportedTrack(
            trackId = "yt_${sanitizeId(videoId)}".take(96),
            sourcePlatform = "YOUTUBE",
            title = title,
            artist = artist,
            album = playlistTitle.take(160),
            artworkUrl = safeArt,
            externalUrl = "https://music.youtube.com/watch?v=$videoId".take(500),
            previewUrl = null,
            durationMs = durationMs
        )
    }

    private fun parseClassicVideoRenderer(obj: JSONObject, playlistTitle: String): ImportedTrack? {
        val videoId = obj.optString("videoId").trim()
        if (videoId.isBlank()) return null

        val title = obj.optJSONObject("title")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(160) ?: return null

        val artist = obj.optJSONObject("shortBylineText")
            ?.optJSONArray("runs")
            ?.optJSONObject(0)
            ?.optString("text")
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(160)
            ?: "YouTube Artist"

        val durationMs = obj.optString("lengthSeconds").toLongOrNull()
            ?.times(1000L)
            ?.coerceIn(0L, 36_000_000L)
            ?: 180_000L

        val thumbs = obj.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        val art = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
        } else null
        val safeArt = (art?.takeIf { it.startsWith("http") }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg").take(500)

        return ImportedTrack(
            trackId = "yt_${sanitizeId(videoId)}".take(96),
            sourcePlatform = "YOUTUBE",
            title = title,
            artist = artist,
            album = playlistTitle.take(160),
            artworkUrl = safeArt,
            externalUrl = "https://music.youtube.com/watch?v=$videoId".take(500),
            previewUrl = null,
            durationMs = durationMs
        )
    }

    private fun parseDurationText(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val parts = raw.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }.coerceIn(0L, 36_000_000L)
    }

    private fun sanitizeId(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "item" }
    }

    private fun executeGet(url: String, extraCookie: String? = null): String {
        val builder = Request.Builder()
            .url(url)
            .header(
                "User-Agent",
                "Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) Chrome/124.0.0.0 Safari/537.36"
            )
            .header("Accept-Language", "en-US,en;q=0.9")
        if (extraCookie != null) {
            builder.header("Cookie", extraCookie)
        }
        client.newCall(builder.build()).execute().use { response ->
            if (!response.isSuccessful) {
                throw IllegalStateException("HTTP ${response.code} fetching playlist")
            }
            return response.body?.string()
                ?: throw IllegalStateException("Empty response from playlist service")
        }
    }
}
