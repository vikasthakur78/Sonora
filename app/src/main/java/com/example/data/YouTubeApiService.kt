package com.example.data

import com.example.model.FetchedExternalPlaylist
import com.example.model.ImportedTrack
import com.example.model.YouTubePlaylistPreview
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.security.MessageDigest
import java.util.concurrent.TimeUnit

class YouTubeApiService(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(6, TimeUnit.SECONDS)
        .readTimeout(7, TimeUnit.SECONDS)
        .callTimeout(10, TimeUnit.SECONDS)
        .followRedirects(true)
        .build()
) {
    @Volatile
    private var sessionConfig: YtmSessionConfig? = null

    @Volatile
    var activeAccountSession: YtmAccountSession? = null

    private data class YtmSessionConfig(
        val visitorData: String?,
        val gl: String,
        val hl: String,
        val fetchedAtMs: Long
    )

    suspend fun fetchYouTubeMusicHome(chipParams: String? = null): YtmHomeResponse = withContext(Dispatchers.IO) {
        val cfg = ensureSessionConfig()
        val payload = buildYtmClientPayload(cfg) {
            put("browseId", "FEmusic_home")
            if (!chipParams.isNullOrBlank()) {
                put("params", chipParams)
            }
        }
        val root = postYtmJson("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", payload, cfg)
            ?: return@withContext YtmHomeResponse(selectedChipParams = chipParams, detectedCountryCode = cfg.gl)
        YouTubeBrowseParser.parseHomeResponse(
            root = root,
            selectedChipParams = chipParams,
            detectedCountryCode = cfg.gl
        )
    }

    suspend fun browseExploreSection(
        browseId: String,
        params: String? = null,
        countryCode: String? = null
    ): YtmExplorePage = withContext(Dispatchers.IO) {
        val cfg = ensureSessionConfig()
        val chosenCountry = countryCode?.takeIf { it.isNotBlank() } ?: cfg.gl
        val payload = buildYtmClientPayload(cfg) {
            put("browseId", browseId)
            if (!params.isNullOrBlank()) {
                put("params", params)
            }
            if (browseId == "FEmusic_charts" && !countryCode.isNullOrBlank()) {
                put(
                    "formData",
                    JSONObject().put("selectedValues", JSONArray().put(countryCode))
                )
            }
        }
        val defaultTitle = when (browseId) {
            "FEmusic_charts" -> "Charts"
            "FEmusic_moods_and_genres", "FEmusic_moods_and_genres_category" -> "Moods & Genres"
            "FEmusic_new_releases", "FEmusic_new_releases_albums", "FEmusic_new_releases_videos" -> "New Releases"
            "FEmusic_podcasts", "FEmusic_non_music_audio" -> "Podcasts"
            else -> "Explore"
        }
        val root = postYtmJson("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", payload, cfg)
            ?: return@withContext YtmExplorePage(
                title = defaultTitle,
                browseId = browseId,
                selectedCountryCode = chosenCountry
            )
        YouTubeBrowseParser.parseExplorePage(
            root = root,
            defaultTitle = defaultTitle,
            browseId = browseId,
            selectedCountryCode = chosenCountry
        )
    }

    suspend fun browseDetailPage(browseId: String): YtmDetailPage = withContext(Dispatchers.IO) {
        val cfg = ensureSessionConfig()
        val normalizedBrowseId = if (browseId.startsWith("PL") || browseId.startsWith("RD")) {
            "VL$browseId"
        } else {
            browseId
        }
        val payload = buildYtmClientPayload(cfg) {
            put("browseId", normalizedBrowseId)
        }
        val root = postYtmJson("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", payload, cfg)
            ?: throw IllegalStateException("Could not load details from YouTube Music.")
        val parsed = YouTubeBrowseParser.parseDetailPage(root, normalizedBrowseId)
        if (parsed.tracks.isEmpty() && (normalizedBrowseId.startsWith("VL") || normalizedBrowseId.startsWith("OLAK"))) {
            val playlistTracks = runCatching {
                fetchYouTubeMusicPlaylist(normalizedBrowseId.removePrefix("VL"), maxResults = 200).tracks
            }.getOrDefault(emptyList())
            if (playlistTracks.isNotEmpty()) {
                return@withContext parsed.copy(
                    tracks = playlistTracks,
                    artworkUrl = parsed.artworkUrl.ifBlank {
                        playlistTracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl.orEmpty()
                    }
                )
            }
        }
        parsed
    }

    suspend fun fetchAccountMenu(
        sessionOverride: YtmAccountSession? = activeAccountSession
    ): Pair<YtmAccountProfile?, List<YtmAccountProfile>> = withContext(Dispatchers.IO) {
        val session = sessionOverride ?: return@withContext null to emptyList()
        if (!session.isSignedIn) return@withContext null to emptyList()
        val cfg = ensureSessionConfig()
        val payload = buildYtmClientPayload(cfg) {
            put("deviceTheme", "DEVICE_THEME_SELECTED")
            put("userInterfaceTheme", "USER_INTERFACE_THEME_DARK")
        }
        val root = postYtmJson(
            url = "https://music.youtube.com/youtubei/v1/account/account_menu?prettyPrint=false",
            payload = payload,
            cfg = cfg,
            sessionOverride = session
        ) ?: return@withContext null to emptyList()
        YouTubeBrowseParser.parseAccountMenu(
            root = root,
            currentPageId = session.pageId,
            currentAuthUser = session.authUser
        )
    }

    suspend fun fetchUserLibraryPlaylists(
        sessionOverride: YtmAccountSession? = activeAccountSession,
        maxResults: Int = 200
    ): List<YouTubePlaylistPreview> = withContext(Dispatchers.IO) {
        val session = sessionOverride ?: return@withContext emptyList()
        if (!session.isSignedIn) return@withContext emptyList()
        val cfg = ensureSessionConfig()
        val out = mutableListOf<YouTubePlaylistPreview>()
        val seenIds = mutableSetOf<String>()
        val seenTokens = mutableSetOf<String>()

        val payload = buildYtmClientPayload(cfg) {
            put("browseId", "FEmusic_liked_playlists")
        }
        var currentRoot = postYtmJson(
            url = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false",
            payload = payload,
            cfg = cfg,
            sessionOverride = session
        ) ?: return@withContext emptyList()

        var page = 0
        while (out.size < maxResults && page < 20) {
            page++
            val parsed = YouTubeBrowseParser.parseLibraryPlaylists(currentRoot, maxResults = maxResults - out.size)
            for (preview in parsed) {
                if (seenIds.add(preview.playlistId)) {
                    out.add(preview)
                }
            }
            if (out.size >= maxResults) break
            val nextToken = YouTubeBrowseParser.extractNextContinuationToken(currentRoot)
                ?.takeIf { seenTokens.add(it) }
                ?: break
            val contPayload = buildYtmClientPayload(cfg) {
                put("continuation", nextToken)
            }
            currentRoot = postYtmJson(
                url = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false",
                payload = contPayload,
                cfg = cfg,
                sessionOverride = session
            ) ?: break
        }
        out
    }

    suspend fun fetchUserLikedSongs(
        sessionOverride: YtmAccountSession? = activeAccountSession,
        maxResults: Int = 2500
    ): List<ImportedTrack> = withContext(Dispatchers.IO) {
        val session = sessionOverride ?: return@withContext emptyList()
        if (!session.isSignedIn) return@withContext emptyList()
        val cfg = ensureSessionConfig()
        val out = mutableListOf<ImportedTrack>()
        val seenIds = mutableSetOf<String>()
        val seenTokens = mutableSetOf<String>()

        val payload = buildYtmClientPayload(cfg) {
            put("browseId", "VLLM")
        }
        var currentRoot = postYtmJson(
            url = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false",
            payload = payload,
            cfg = cfg,
            sessionOverride = session
        ) ?: return@withContext emptyList()

        var page = 0
        while (out.size < maxResults && page < 40) {
            page++
            val parsed = YouTubeBrowseParser.parseLikedSongs(currentRoot, maxResults = maxResults - out.size)
            for (track in parsed) {
                if (seenIds.add(track.trackId)) {
                    out.add(track)
                }
            }
            if (out.size >= maxResults) break
            val nextToken = YouTubeBrowseParser.extractNextContinuationToken(currentRoot)
                ?.takeIf { seenTokens.add(it) }
                ?: break
            val contPayload = buildYtmClientPayload(cfg) {
                put("continuation", nextToken)
            }
            currentRoot = postYtmJson(
                url = "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false",
                payload = contPayload,
                cfg = cfg,
                sessionOverride = session
            ) ?: break
        }
        out
    }

    suspend fun fetchUpNextRadio(
        videoId: String,
        maxResults: Int = 50
    ): List<ImportedTrack> = withContext(Dispatchers.IO) {
        val cleanId = videoId.trim()
        if (!cleanId.matches(VIDEO_ID_REGEX)) return@withContext emptyList()
        val cfg = ensureSessionConfig()
        val payload = buildYtmClientPayload(cfg) {
            put("videoId", cleanId)
            put("playlistId", "RDAMVM$cleanId")
            put("params", "wAEB")
            put("isAudioOnly", true)
        }
        val root = postYtmJson("https://music.youtube.com/youtubei/v1/next?prettyPrint=false", payload, cfg)
            ?: return@withContext emptyList()
        YouTubeBrowseParser.parseUpNextRadio(root, maxResults = maxResults)
    }

    suspend fun fetchSearchSuggestions(
        query: String
    ): YouTubeBrowseParser.SearchSuggestionsResult = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.length < 2) return@withContext YouTubeBrowseParser.SearchSuggestionsResult()
        val cfg = ensureSessionConfig()
        val payload = buildYtmClientPayload(cfg) {
            put("input", clean)
        }
        val root = postYtmJson(
            "https://music.youtube.com/youtubei/v1/music/get_search_suggestions?prettyPrint=false",
            payload,
            cfg
        ) ?: return@withContext YouTubeBrowseParser.SearchSuggestionsResult()
        YouTubeBrowseParser.parseSearchSuggestions(root)
    }

    suspend fun searchYouTubeMusicAlbums(
        query: String,
        maxResults: Int = 10
    ): List<YtmBrowseCard> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val payload = buildYtmClientPayload {
            put("query", clean)
            put("params", YTM_ALBUMS_FILTER_PARAMS)
        }
        val root = postYtmJson("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", payload)
            ?: return@withContext emptyList()
        YouTubeBrowseParser.parseBrowseCards(root, YtmCardKind.ALBUM, maxResults)
    }

    suspend fun searchYouTubeMusicArtists(
        query: String,
        maxResults: Int = 10
    ): List<YtmBrowseCard> = withContext(Dispatchers.IO) {
        val clean = query.trim()
        if (clean.isEmpty()) return@withContext emptyList()
        val payload = buildYtmClientPayload {
            put("query", clean)
            put("params", YTM_ARTISTS_FILTER_PARAMS)
        }
        val root = postYtmJson("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", payload)
            ?: return@withContext emptyList()
        YouTubeBrowseParser.parseBrowseCards(root, YtmCardKind.ARTIST, maxResults)
    }

    suspend fun fetchYouTubeMusicDiscover(
        genre: String,
        maxResults: Int = 24
    ): List<ImportedTrack> = withContext(Dispatchers.IO) {
        val normalized = genre.trim().lowercase()
        if (normalized == "podcasts" || normalized == "podcast") {
            val podcastBrowseTracks = runCatching {
                browseExploreSection("FEmusic_podcasts").shelves.flatMap { it.tracks }
            }.getOrDefault(emptyList())
            if (podcastBrowseTracks.isNotEmpty()) {
                return@withContext podcastBrowseTracks.distinctBy { it.trackId }.take(maxResults)
            }
            return@withContext searchYouTubeMusicCatalog(
                query = "popular podcast episodes audio",
                filterParams = YTM_VIDEOS_FILTER_PARAMS,
                maxResults = maxResults,
                applyStraightFilter = false
            )
        }
        val songQuery = when (normalized) {
            "trending" -> "top global songs official audio hits"
            "lo-fi" -> "lofi chill beats songs"
            "feel good" -> "feel good upbeat hit songs"
            "workout" -> "workout high energy gym music hits"
            "energize" -> "energetic upbeat pop dance songs"
            "relax" -> "relax chill calm acoustic songs"
            "romance" -> "romantic love songs hits"
            "party" -> "party dance club hits songs"
            "commute" -> "driving commute road trip hit songs"
            "focus" -> "focus instrumental chill study music"
            "sleep" -> "calm sleep ambient piano songs"
            "sad" -> "emotional acoustic ballad songs"
            else -> "$genre hit songs"
        }
        searchYouTubeMusicSongs(songQuery, maxResults = maxResults)
    }

    /**
     * Queries YouTube Music's official Songs search filter (`music.youtube.com/youtubei/v1/search`)
     * so returned items are studio/album tracks rather than reaction clips, tutorials, or covers.
     */
    suspend fun searchYouTubeMusicSongs(
        query: String,
        maxResults: Int = 20
    ): List<ImportedTrack> = withContext(Dispatchers.IO) {
        searchYouTubeMusicCatalog(
            query = query,
            filterParams = YTM_SONGS_FILTER_PARAMS,
            maxResults = maxResults,
            applyStraightFilter = true
        )
    }

    /**
     * Queries YouTube Music's Videos search filter (`music.youtube.com/youtubei/v1/search`)
     * for official music videos and live/visual tracks.
     */
    suspend fun searchYouTubeMusicVideos(
        query: String,
        maxResults: Int = 15
    ): List<ImportedTrack> = withContext(Dispatchers.IO) {
        searchYouTubeMusicCatalog(
            query = query,
            filterParams = YTM_VIDEOS_FILTER_PARAMS,
            maxResults = maxResults,
            applyStraightFilter = false
        )
    }

    private fun searchYouTubeMusicCatalog(
        query: String,
        filterParams: String,
        maxResults: Int,
        applyStraightFilter: Boolean
    ): List<ImportedTrack> {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return emptyList()

        val payload = buildYtmClientPayload {
            put("query", cleanQuery)
            put("params", filterParams)
        }
        val root = postYtmJson("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", payload)
            ?: return emptyList()

        return parseYouTubeMusicSongsResponse(
            root = root,
            maxResults = maxResults,
            userQuery = cleanQuery,
            applyStraightFilter = applyStraightFilter
        )
    }

    suspend fun searchYouTubeMusicPlaylists(
        query: String,
        maxResults: Int = 8
    ): List<YouTubePlaylistPreview> = withContext(Dispatchers.IO) {
        val cleanQuery = query.trim()
        if (cleanQuery.isEmpty()) return@withContext emptyList()

        val payload = buildYtmClientPayload {
            put("query", cleanQuery)
            put("params", YTM_PLAYLISTS_FILTER_PARAMS)
        }
        val root = postYtmJson("https://music.youtube.com/youtubei/v1/search?prettyPrint=false", payload)
            ?: return@withContext emptyList()

        parseYouTubeMusicPlaylistsResponse(root, maxResults = maxResults)
    }

    suspend fun fetchYouTubeMusicPlaylist(
        playlistId: String,
        maxResults: Int = 500
    ): FetchedExternalPlaylist = withContext(Dispatchers.IO) {
        val cleanId = playlistId.trim()
        if (cleanId.isBlank()) {
            throw IllegalArgumentException("Playlist ID is empty.")
        }
        val browseId = if (
            cleanId.startsWith("VL") ||
            cleanId.startsWith("MPRE") ||
            cleanId.startsWith("OLAK")
        ) {
            cleanId
        } else {
            "VL$cleanId"
        }

        val cfg = ensureSessionConfig()
        val payload = buildYtmClientPayload(cfg) {
            put("browseId", browseId)
        }
        val root = postYtmJson("https://music.youtube.com/youtubei/v1/browse?prettyPrint=false", payload, cfg)
            ?: throw IllegalStateException("Could not reach YouTube Music playlist.")

        val firstPage = parseYouTubeMusicPlaylistBrowseResponse(
            playlistId = cleanId.removePrefix("VL"),
            root = root,
            maxResults = maxResults
        )
        val collected = firstPage.tracks.toMutableList()
        val seenIds = collected.map { it.trackId }.toMutableSet()
        val seenTokens = mutableSetOf<String>()

        var currentRoot = root
        var page = 1
        while (collected.size < maxResults && page < 25) {
            val nextToken = YouTubeBrowseParser.extractNextContinuationToken(currentRoot)
                ?.takeIf { seenTokens.add(it) }
                ?: break
            val contPayload = buildYtmClientPayload(cfg) {
                put("continuation", nextToken)
            }
            val contRoot = postYtmJson(
                "https://music.youtube.com/youtubei/v1/browse?prettyPrint=false",
                contPayload,
                cfg
            ) ?: break
            page++
            val more = parseYouTubeMusicSongsResponse(
                root = contRoot,
                maxResults = maxResults - collected.size,
                userQuery = "",
                applyStraightFilter = false
            ).map { track ->
                if (track.album == "YouTube Music") track.copy(album = firstPage.title) else track
            }
            for (track in more) {
                if (seenIds.add(track.trackId)) {
                    collected.add(track)
                }
            }
            currentRoot = contRoot
        }

        firstPage.copy(
            description = "YouTube Music • ${collected.size} tracks",
            tracks = collected
        )
    }

    internal fun parseYouTubeMusicPlaylistBrowseResponse(
        playlistId: String,
        root: JSONObject,
        maxResults: Int = 500
    ): FetchedExternalPlaylist {
        val headerObj = root.optJSONObject("header")?.optJSONObject("musicDetailHeaderRenderer")
            ?: root.optJSONObject("header")?.optJSONObject("musicResponsiveHeaderRenderer")
            ?: findObjectByKey(root, "musicResponsiveHeaderRenderer")
            ?: findObjectByKey(root, "musicDetailHeaderRenderer")

        val playlistTitle = headerObj?.optJSONObject("title")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(80)
            ?: "YouTube Music Playlist"

        val tracks = parseYouTubeMusicSongsResponse(
            root = root,
            maxResults = maxResults.coerceIn(1, 5000),
            userQuery = "",
            applyStraightFilter = false
        ).map { track ->
            if (track.album == "YouTube Music") track.copy(album = playlistTitle) else track
        }

        if (tracks.isEmpty()) {
            throw IllegalStateException("No playable tracks found in this YouTube Music playlist.")
        }

        val headerThumbs = headerObj?.optJSONObject("thumbnail")
            ?.optJSONObject("croppedSquareThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
            ?: headerObj?.optJSONObject("thumbnail")
                ?.optJSONObject("musicThumbnailRenderer")
                ?.optJSONObject("thumbnail")
                ?.optJSONArray("thumbnails")
        val headerArt = if (headerThumbs != null && headerThumbs.length() > 0) {
            headerThumbs.optJSONObject(headerThumbs.length() - 1)?.optString("url")
                ?.takeIf { it.startsWith("http") }
        } else {
            null
        }
        val artworkUrl = headerArt ?: tracks.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl

        return FetchedExternalPlaylist(
            platform = "YOUTUBE",
            title = playlistTitle,
            description = "YouTube Music • ${tracks.size} tracks",
            sourceUrl = "https://music.youtube.com/playlist?list=$playlistId",
            artworkUrl = artworkUrl?.take(500),
            tracks = tracks
        )
    }

    internal fun parseYouTubeMusicSongsResponse(
        root: JSONObject,
        maxResults: Int = 20,
        userQuery: String = "",
        applyStraightFilter: Boolean = true
    ): List<ImportedTrack> {
        val out = mutableListOf<ImportedTrack>()
        val seenIds = mutableSetOf<String>()
        collectYtmSongs(root, maxResults.coerceIn(1, 5000), userQuery, applyStraightFilter, out, seenIds)
        return out
    }

    private fun collectYtmSongs(
        node: Any?,
        limit: Int,
        userQuery: String,
        applyStraightFilter: Boolean,
        out: MutableList<ImportedTrack>,
        seenIds: MutableSet<String>
    ) {
        if (out.size >= limit || node == null) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { renderer ->
                    parseYtmSongRenderer(renderer, userQuery, applyStraightFilter)?.let { track ->
                        if (seenIds.add(track.trackId)) out.add(track)
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext() && out.size < limit) {
                    collectYtmSongs(node.opt(keys.next()), limit, userQuery, applyStraightFilter, out, seenIds)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (out.size >= limit) break
                    collectYtmSongs(node.opt(i), limit, userQuery, applyStraightFilter, out, seenIds)
                }
            }
        }
    }

    private fun parseYtmSongRenderer(
        obj: JSONObject,
        userQuery: String,
        applyStraightFilter: Boolean = true
    ): ImportedTrack? {
        val videoId = obj.optJSONObject("playlistItemData")?.optString("videoId")?.trim()
            ?.takeIf { it.matches(VIDEO_ID_REGEX) }
            ?: obj.optJSONObject("overlay")
                ?.optJSONObject("musicItemThumbnailOverlayRenderer")
                ?.optJSONObject("content")
                ?.optJSONObject("musicPlayButtonRenderer")
                ?.optJSONObject("playNavigationEndpoint")
                ?.optJSONObject("watchEndpoint")
                ?.optString("videoId")
                ?.trim()
                ?.takeIf { it.matches(VIDEO_ID_REGEX) }
            ?: return null

        val flexCols = obj.optJSONArray("flexColumns") ?: return null
        val title = flexCols.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(160)
            ?: return null

        val subtitleRuns = flexCols.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.optJSONArray("runs")

        var artist = "YouTube Music Artist"
        var album = "YouTube Music"
        var durationMs = 180_000L

        if (subtitleRuns != null) {
            val parts = mutableListOf<String>()
            for (i in 0 until subtitleRuns.length()) {
                val txt = subtitleRuns.optJSONObject(i)?.optString("text")?.trim().orEmpty()
                if (txt.isBlank() || txt == "•" || txt == "·" || txt == "," || txt == "&") continue
                val colonDur = parseColonDurationMs(txt)
                if (colonDur > 0L) {
                    durationMs = colonDur
                } else if (!txt.equals("Song", true) && !txt.equals("Video", true) && !txt.endsWith("plays", true) && !txt.endsWith("views", true)) {
                    parts.add(unescapeHtml(txt))
                }
            }
            if (parts.isNotEmpty()) {
                artist = parts[0].replace(CHANNEL_TOPIC_REGEX, "").trim().ifBlank { "YouTube Music Artist" }.take(160)
            }
            if (parts.size >= 2) {
                album = parts.last().take(160)
            }
        }

        val fixedCols = obj.optJSONArray("fixedColumns")
        if (fixedCols != null && fixedCols.length() > 0) {
            val fixedDurTxt = fixedCols.optJSONObject(0)
                ?.optJSONObject("musicResponsiveListItemFixedColumnRenderer")
                ?.optJSONObject("text")
                ?.let(::extractRunsOrSimpleText)
            val fixedDur = parseColonDurationMs(fixedDurTxt)
            if (fixedDur > 0L) {
                durationMs = fixedDur
            }
        }

        val thumbs = obj.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val art = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
        } else null
        val safeArt = (art?.takeIf { it.startsWith("http") }
            ?: "https://i.ytimg.com/vi/$videoId/hqdefault.jpg").take(500)

        val candidate = ImportedTrack(
            trackId = "yt_${sanitizeId(videoId)}".take(96),
            sourcePlatform = "YOUTUBE",
            title = title,
            artist = artist,
            album = album,
            artworkUrl = safeArt,
            externalUrl = "https://music.youtube.com/watch?v=$videoId".take(500),
            previewUrl = null,
            durationMs = durationMs
        )
        return if (!applyStraightFilter || isStraightSongTrack(candidate, userQuery)) candidate else null
    }

    internal fun parseYouTubeMusicPlaylistsResponse(
        root: JSONObject,
        maxResults: Int = 8
    ): List<YouTubePlaylistPreview> {
        val out = mutableListOf<YouTubePlaylistPreview>()
        val seenIds = mutableSetOf<String>()
        collectYtmPlaylists(root, maxResults.coerceIn(1, 20), out, seenIds)
        return out
    }

    private fun collectYtmPlaylists(
        node: Any?,
        limit: Int,
        out: MutableList<YouTubePlaylistPreview>,
        seenIds: MutableSet<String>
    ) {
        if (out.size >= limit || node == null) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { renderer ->
                    parseYtmPlaylistRenderer(renderer)?.let { preview ->
                        if (seenIds.add(preview.playlistId)) out.add(preview)
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext() && out.size < limit) {
                    collectYtmPlaylists(node.opt(keys.next()), limit, out, seenIds)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (out.size >= limit) break
                    collectYtmPlaylists(node.opt(i), limit, out, seenIds)
                }
            }
        }
    }

    private fun parseYtmPlaylistRenderer(obj: JSONObject): YouTubePlaylistPreview? {
        val browseEndpoint = obj.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint")
        val browseId = browseEndpoint?.optString("browseId")?.trim().orEmpty()
        val playlistId = browseId.removePrefix("VL").takeIf { it.isNotBlank() } ?: return null
        if (playlistId.matches(VIDEO_ID_REGEX)) return null

        val flexCols = obj.optJSONArray("flexColumns") ?: return null
        val title = flexCols.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(80)
            ?: return null

        val channel = flexCols.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?.take(80)
            ?: "YouTube Music"

        val thumbs = obj.optJSONObject("thumbnail")
            ?.optJSONObject("musicThumbnailRenderer")
            ?.optJSONObject("thumbnail")
            ?.optJSONArray("thumbnails")
        val art = if (thumbs != null && thumbs.length() > 0) {
            thumbs.optJSONObject(thumbs.length() - 1)?.optString("url")
        } else null

        return YouTubePlaylistPreview(
            playlistId = playlistId,
            title = title,
            channelTitle = channel,
            description = "YouTube Music Playlist",
            artworkUrl = art?.takeIf { it.startsWith("http") }?.take(500) ?: ""
        )
    }

    internal fun isStraightSongTrack(track: ImportedTrack, userQuery: String = ""): Boolean {
        if (track.durationMs in 1L..35_000L || track.durationMs > 900_000L) return false
        val lowerTitle = track.title.lowercase()
        val lowerQuery = userQuery.lowercase()
        for (noise in NON_SONG_TITLE_NOISE) {
            if (noise.containsMatchIn(lowerTitle) && !noise.containsMatchIn(lowerQuery)) {
                return false
            }
        }
        return true
    }

    private fun ensureSessionConfig(): YtmSessionConfig {
        val now = System.currentTimeMillis()
        val cached = sessionConfig
        if (cached != null && now - cached.fetchedAtMs < 600_000L) {
            return cached
        }
        val defaultGl = RefusedLocaleGuard.sanitizeCountry(java.util.Locale.getDefault().country)
        val defaultHl = RefusedLocaleGuard.sanitizeLanguage(java.util.Locale.getDefault().language)
        var detectedGl = defaultGl
        var visitorData: String? = null

        runCatching {
            val pageReq = Request.Builder()
                .url("https://music.youtube.com/")
                .header("User-Agent", DESKTOP_UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .build()
            client.newCall(pageReq).execute().use { resp ->
                if (resp.isSuccessful) {
                    val html = resp.body?.string().orEmpty()
                    INNERTUBE_GL_REGEX.find(html)?.groupValues?.getOrNull(1)?.let { glRaw ->
                        detectedGl = RefusedLocaleGuard.sanitizeCountry(glRaw)
                    }
                    VISITOR_DATA_HTML_REGEX.find(html)?.groupValues?.getOrNull(1)
                        ?.takeIf { it.isNotBlank() && it.length <= MAX_VISITOR_DATA_LEN }
                        ?.let { visitorData = it }
                }
            }
        }
        if (visitorData == null) {
            runCatching {
                val vdPayload = JSONObject().put(
                    "context",
                    JSONObject().put(
                        "client",
                        JSONObject().apply {
                            put("clientName", "WEB_REMIX")
                            put("clientVersion", YTM_CLIENT_VERSION)
                            put("hl", defaultHl)
                            put("gl", detectedGl)
                        }
                    )
                ).toString()
                val req = Request.Builder()
                    .url("https://music.youtube.com/youtubei/v1/visitor_id?prettyPrint=false")
                    .header("User-Agent", DESKTOP_UA)
                    .header("Content-Type", "application/json")
                    .header("Origin", "https://music.youtube.com")
                    .post(vdPayload.toRequestBody("application/json".toMediaType()))
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (resp.isSuccessful) {
                        val json = JSONObject(resp.body?.string().orEmpty())
                        json.optJSONObject("responseContext")?.optString("visitorData")
                            ?.takeIf { it.isNotBlank() && it.length <= MAX_VISITOR_DATA_LEN }
                            ?.let { visitorData = it }
                    }
                }
            }
        }
        val fresh = YtmSessionConfig(
            visitorData = visitorData,
            gl = detectedGl,
            hl = defaultHl,
            fetchedAtMs = now
        )
        sessionConfig = fresh
        return fresh
    }

    private inline fun buildYtmClientPayload(
        cfg: YtmSessionConfig? = sessionConfig,
        extra: JSONObject.() -> Unit
    ): String {
        val hl = cfg?.hl ?: RefusedLocaleGuard.sanitizeLanguage(java.util.Locale.getDefault().language)
        val gl = cfg?.gl ?: RefusedLocaleGuard.sanitizeCountry(java.util.Locale.getDefault().country)
        return JSONObject().apply {
            put(
                "context",
                JSONObject().put(
                    "client",
                    JSONObject().apply {
                        put("clientName", "WEB_REMIX")
                        put("clientVersion", YTM_CLIENT_VERSION)
                        put("hl", hl)
                        put("gl", gl)
                        cfg?.visitorData?.let { put("visitorData", it) }
                    }
                )
            )
            extra()
        }.toString()
    }

    private fun postYtmJson(
        url: String,
        payload: String,
        cfg: YtmSessionConfig? = sessionConfig,
        sessionOverride: YtmAccountSession? = activeAccountSession
    ): JSONObject? {
        val builder = Request.Builder()
            .url(url)
            .header("User-Agent", DESKTOP_UA)
            .header("Accept", "application/json")
            .header("Accept-Language", "en-US,en;q=0.9")
            .header("Content-Type", "application/json")
            .header("Origin", "https://music.youtube.com")
            .header("Referer", "https://music.youtube.com/")
            .header("X-YouTube-Client-Name", "67")
            .header("X-YouTube-Client-Version", YTM_CLIENT_VERSION)
        val session = sessionOverride?.takeIf { it.isSignedIn }
        if (session != null) {
            builder.header("Cookie", session.cookieHeader)
            builder.header("Authorization", "SAPISIDHASH ${computeSapisidHash(session.sapisid)}")
            builder.header("X-Origin", "https://music.youtube.com")
            builder.header("X-Goog-AuthUser", session.authUser.ifBlank { "0" })
            session.pageId?.takeIf { it.isNotBlank() }?.let { pid ->
                builder.header("X-Goog-PageId", pid)
            }
        } else {
            cfg?.visitorData?.let { builder.header("X-Goog-Visitor-Id", it) }
        }
        val request = builder
            .post(payload.toRequestBody("application/json".toMediaType()))
            .build()

        return runCatching {
            client.newCall(request).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val body = resp.body?.string() ?: return@use null
                JSONObject(body)
            }
        }.getOrNull()
    }

    private fun findObjectByKey(node: Any?, keyName: String): JSONObject? {
        when (node) {
            is JSONObject -> {
                node.optJSONObject(keyName)?.let { return it }
                val keys = node.keys()
                while (keys.hasNext()) {
                    findObjectByKey(node.opt(keys.next()), keyName)?.let { return it }
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    findObjectByKey(node.opt(i), keyName)?.let { return it }
                }
            }
        }
        return null
    }

    private fun extractRunsOrSimpleText(obj: JSONObject?): String? {
        if (obj == null) return null
        val simple = obj.optString("simpleText").trim()
        if (simple.isNotEmpty()) return simple
        val runs = obj.optJSONArray("runs") ?: return null
        val sb = StringBuilder()
        for (i in 0 until runs.length()) {
            sb.append(runs.optJSONObject(i)?.optString("text").orEmpty())
        }
        return sb.toString().trim().takeIf { it.isNotEmpty() }
    }

    private fun parseColonDurationMs(raw: String?): Long {
        if (raw.isNullOrBlank()) return 0L
        val parts = raw.trim().split(":").mapNotNull { it.toLongOrNull() }
        return when (parts.size) {
            2 -> (parts[0] * 60L + parts[1]) * 1000L
            3 -> (parts[0] * 3600L + parts[1] * 60L + parts[2]) * 1000L
            else -> 0L
        }.coerceIn(0L, 36_000_000L)
    }

    internal fun unescapeHtml(raw: String): String {
        if (!raw.contains('&')) return raw
        var out = raw
            .replace("&amp;", "&")
            .replace("&quot;", "\"")
            .replace("&#39;", "'")
            .replace("&apos;", "'")
            .replace("&lt;", "<")
            .replace("&gt;", ">")
        out = NUMERIC_ENTITY_REGEX.replace(out) { m ->
            val code = m.groupValues[1].toIntOrNull()
            if (code != null && code in 32..65535) code.toChar().toString() else m.value
        }
        return out
    }

    private fun sanitizeId(raw: String): String =
        raw.replace(Regex("[^a-zA-Z0-9_-]"), "_").ifBlank { "item" }

    companion object {
        private const val DESKTOP_UA = YouTubeAudioExtractor.DESKTOP_CHROME_UA
        private const val YTM_CLIENT_VERSION = "1.20261031.09.00"
        private const val MAX_VISITOR_DATA_LEN = 2_000
        private const val YTM_SONGS_FILTER_PARAMS = "EgWKAQIIAWoKEAMQBBAJEAoQBQ%3D%3D"
        private const val YTM_VIDEOS_FILTER_PARAMS = "EgWKAQIQAWoKEAMQBBAJEAoQBQ%3D%3D"
        private const val YTM_ALBUMS_FILTER_PARAMS = "EgWKAQIYAWoKEAMQBBAJEAoQBQ%3D%3D"
        private const val YTM_ARTISTS_FILTER_PARAMS = "EgWKAQIgAWoKEAMQBBAJEAoQBQ%3D%3D"
        private const val YTM_PLAYLISTS_FILTER_PARAMS = "Eg-KAQwIABAAGAAgACgBMABqChAEEAMQCRAFEAo%3D"
        private val INNERTUBE_GL_REGEX = Regex(""""INNERTUBE_CONTEXT_GL"\s*:\s*"([A-Z]{2})"""")
        private val VISITOR_DATA_HTML_REGEX = Regex(""""VISITOR_DATA"\s*:\s*"([^"]+)"""")
        private val NUMERIC_ENTITY_REGEX = Regex("&#(\\d+);")
        private val CHANNEL_TOPIC_REGEX = Regex("(?i)\\s*-\\s*Topic$")
        private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
        private val NON_SONG_TITLE_NOISE = listOf(
            Regex("\\bshorts\\b|#shorts"),
            Regex("\\breaction\\b"),
            Regex("\\btutorial\\b"),
            Regex("\\bkaraoke\\b"),
            Regex("\\b8d audio\\b|\\b8d\\b"),
            Regex("\\bslowed\\b|\\breverb\\b|\\bsped up\\b|\\bnightcore\\b"),
            Regex("\\b(1|2|3|5|8|10|12)\\s*hours?\\b"),
            Regex("\\bfull album\\b|\\bmegamix\\b"),
            Regex("\\bparody\\b|\\bmashup\\b|\\bteaser\\b|\\bsnippet\\b"),
            Regex("\\bcover by\\b|\\b\\(\\s*cover\\s*\\)|\\[\\s*cover\\s*]"),
            Regex("\\b\\(\\s*live\\b|\\[\\s*live\\b|\\blive\\s+(at|from|concert|performance|session)\\b")
        )

        fun extractSapisidFromCookie(cookieHeader: String): String? {
            if (cookieHeader.isBlank()) return null
            val cookies = cookieHeader.split(";")
                .map { it.trim() }
                .filter { it.contains("=") }
                .associate {
                    val eq = it.indexOf('=')
                    it.substring(0, eq).trim() to it.substring(eq + 1).trim()
                }
            return cookies["__Secure-3PAPISID"]?.takeIf { it.isNotBlank() }
                ?: cookies["SAPISID"]?.takeIf { it.isNotBlank() }
                ?: cookies["__Secure-1PAPISID"]?.takeIf { it.isNotBlank() }
        }

        fun computeSapisidHash(
            sapisid: String,
            timestampSec: Long = System.currentTimeMillis() / 1000L,
            origin: String = "https://music.youtube.com"
        ): String {
            val raw = "$timestampSec $sapisid $origin"
            val digest = MessageDigest.getInstance("SHA-1").digest(raw.toByteArray(Charsets.UTF_8))
            val hex = digest.joinToString("") { "%02x".format(it) }
            return "${timestampSec}_$hex"
        }
    }
}
