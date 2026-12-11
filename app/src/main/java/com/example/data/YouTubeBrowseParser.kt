package com.example.data

import com.example.model.ImportedTrack
import com.example.model.YouTubePlaylistPreview
import org.json.JSONArray
import org.json.JSONObject

object YouTubeBrowseParser {
    private val VIDEO_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
    private val NUMERIC_ENTITY_REGEX = Regex("&#(\\d+);")
    private val CHANNEL_TOPIC_REGEX = Regex("(?i)\\s*-\\s*Topic$")

    data class SearchSuggestionsResult(
        val queries: List<String> = emptyList(),
        val tracks: List<ImportedTrack> = emptyList()
    )

    fun parseHomeResponse(
        root: JSONObject,
        selectedChipParams: String?,
        detectedCountryCode: String
    ): YtmHomeResponse {
        val chips = mutableListOf<YtmHomeChip>()
        collectChips(root, chips)
        val shelves = mutableListOf<YtmShelf>()
        collectShelves(root, shelves)

        val allTracks = (shelves.flatMap { it.tracks } +
            shelves.flatMap { shelf -> shelf.cards.mapNotNull { it.toImportedTrackOrNull() } })
            .distinctBy { it.trackId }

        return YtmHomeResponse(
            chips = chips.distinctBy { "${it.title}_${it.params}" },
            shelves = shelves,
            tracks = allTracks,
            selectedChipParams = selectedChipParams,
            detectedCountryCode = detectedCountryCode
        )
    }

    fun parseExplorePage(
        root: JSONObject,
        defaultTitle: String,
        browseId: String,
        selectedCountryCode: String
    ): YtmExplorePage {
        val shelves = mutableListOf<YtmShelf>()
        collectShelves(root, shelves)

        // Check mood/genre grid renderers as shelves if present
        val gridShelves = mutableListOf<YtmShelf>()
        collectGridRenderers(root, gridShelves)
        val mergedShelves = (shelves + gridShelves)
            .filter { it.tracks.isNotEmpty() || it.cards.isNotEmpty() }
            .distinctBy { "${it.title}_${it.cards.size}_${it.tracks.size}" }

        val parsedCountries = mutableListOf<YtmCountryOption>()
        collectChartCountries(root, parsedCountries)
        val countries = if (browseId == "FEmusic_charts") {
            (parsedCountries + DEFAULT_CHART_COUNTRIES)
                .distinctBy { it.code }
                .sortedWith(compareBy<YtmCountryOption> { it.code != "ZZ" }.thenBy { it.name })
        } else {
            emptyList()
        }

        val pageTitle = extractHeaderTitle(root) ?: defaultTitle
        return YtmExplorePage(
            title = pageTitle,
            browseId = browseId,
            shelves = mergedShelves,
            countries = countries,
            selectedCountryCode = selectedCountryCode
        )
    }

    fun parseDetailPage(
        root: JSONObject,
        browseId: String
    ): YtmDetailPage {
        val kind = when {
            browseId.startsWith("UC") -> YtmCardKind.ARTIST
            browseId.startsWith("MPRE") || browseId.startsWith("OLAK") -> YtmCardKind.ALBUM
            browseId.startsWith("MPSP") -> YtmCardKind.PODCAST
            else -> YtmCardKind.PLAYLIST
        }

        val header = root.optJSONObject("header")?.let { h ->
            h.optJSONObject("musicImmersiveHeaderRenderer")
                ?: h.optJSONObject("musicVisualHeaderRenderer")
                ?: h.optJSONObject("musicDetailHeaderRenderer")
                ?: h.optJSONObject("musicResponsiveHeaderRenderer")
        } ?: findObjectByKey(root, "musicResponsiveHeaderRenderer")
            ?: findObjectByKey(root, "musicImmersiveHeaderRenderer")
            ?: findObjectByKey(root, "musicDetailHeaderRenderer")
            ?: findObjectByKey(root, "musicVisualHeaderRenderer")

        val title = header?.optJSONObject("title")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: if (kind == YtmCardKind.ARTIST) "Artist" else if (kind == YtmCardKind.ALBUM) "Album" else "Playlist"

        val subtitle = header?.optJSONObject("subtitle")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            .orEmpty()

        val secondSubtitle = header?.optJSONObject("secondSubtitle")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()

        val monthlyAudience = header?.optJSONObject("monthlyListenerCount")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            ?: header?.optJSONObject("subscriptionButton")
                ?.optJSONObject("subscribeButtonRenderer")
                ?.optJSONObject("longSubscriberCountText")
                ?.let(::extractRunsOrSimpleText)
                ?.let(::unescapeHtml)
                ?.trim()

        val description = header?.optJSONObject("description")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            ?: header?.optJSONObject("description")
                ?.optJSONObject("musicDescriptionShelfRenderer")
                ?.optJSONObject("description")
                ?.let(::extractRunsOrSimpleText)
                ?.let(::unescapeHtml)
                ?.trim()

        val artworkUrl = extractThumbnailUrl(header?.optJSONObject("thumbnail"))
            .ifBlank { extractThumbnailUrl(root) }

        val radioPlaylistId = header?.optJSONObject("startRadioButton")
            ?.optJSONObject("buttonRenderer")
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("watchPlaylistEndpoint")
            ?.optString("playlistId")
            ?.takeIf { it.isNotBlank() }

        val shelves = mutableListOf<YtmShelf>()
        collectShelves(root, shelves)

        val parsedTracks = mutableListOf<ImportedTrack>()
        val seenIds = mutableSetOf<String>()
        collectSongsFromNode(root, limit = 100, out = parsedTracks, seenIds = seenIds, fallbackAlbum = title)
        val combinedTracks = (parsedTracks + shelves.flatMap { it.tracks }).distinctBy { it.trackId }

        return YtmDetailPage(
            browseId = browseId,
            kind = kind,
            title = title,
            subtitle = subtitle.ifBlank { secondSubtitle.orEmpty() },
            description = description,
            artworkUrl = artworkUrl.ifBlank { combinedTracks.firstOrNull()?.artworkUrl.orEmpty() },
            audienceOrStats = monthlyAudience ?: secondSubtitle,
            radioPlaylistId = radioPlaylistId,
            tracks = combinedTracks,
            shelves = shelves.filter { it.cards.isNotEmpty() || it.tracks.isNotEmpty() }
        )
    }

    fun parseUpNextRadio(root: JSONObject, maxResults: Int = 50): List<ImportedTrack> {
        val out = mutableListOf<ImportedTrack>()
        val seen = mutableSetOf<String>()
        collectPanelVideos(root, maxResults.coerceIn(1, 60), out, seen)
        return out
    }

    fun parseSearchSuggestions(root: JSONObject): SearchSuggestionsResult {
        val queries = mutableListOf<String>()
        val tracks = mutableListOf<ImportedTrack>()
        val seenQueries = mutableSetOf<String>()
        val seenTrackIds = mutableSetOf<String>()

        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    node.optJSONObject("searchSuggestionRenderer")?.let { sr ->
                        val q = sr.optJSONObject("suggestion")?.let(::extractRunsOrSimpleText)
                            ?.let(::unescapeHtml)
                            ?.trim()
                            ?: sr.optJSONObject("navigationEndpoint")
                                ?.optJSONObject("searchEndpoint")
                                ?.optString("query")
                                ?.trim()
                        if (!q.isNullOrBlank() && seenQueries.add(q.lowercase())) {
                            queries.add(q)
                        }
                        return
                    }
                    node.optJSONObject("musicResponsiveListItemRenderer")?.let { lr ->
                        parseResponsiveSong(lr)?.let { track ->
                            if (seenTrackIds.add(track.trackId)) tracks.add(track)
                        }
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        walk(node.opt(keys.next()))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) walk(node.opt(i))
                }
            }
        }
        walk(root)
        return SearchSuggestionsResult(
            queries = queries.take(8),
            tracks = tracks.take(6)
        )
    }

    fun parseBrowseCards(root: JSONObject, fallbackKind: YtmCardKind, maxResults: Int = 12): List<YtmBrowseCard> {
        val out = mutableListOf<YtmBrowseCard>()
        val seen = mutableSetOf<String>()
        fun walk(node: Any?) {
            if (out.size >= maxResults || node == null) return
            when (node) {
                is JSONObject -> {
                    node.optJSONObject("musicResponsiveListItemRenderer")?.let { lr ->
                        parseResponsiveBrowseCard(lr, fallbackKind)?.let { c ->
                            if (seen.add(c.id)) out.add(c)
                        }
                        return
                    }
                    node.optJSONObject("musicTwoRowItemRenderer")?.let { tr ->
                        parseTwoRowCard(tr)?.let { c ->
                            if (seen.add(c.id)) out.add(c)
                        }
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext() && out.size < maxResults) {
                        walk(node.opt(keys.next()))
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        if (out.size >= maxResults) break
                        walk(node.opt(i))
                    }
                }
            }
        }
        walk(root)
        return out
    }

    fun parseAccountMenu(
        root: JSONObject,
        currentPageId: String? = null,
        currentAuthUser: String = "0"
    ): Pair<YtmAccountProfile?, List<YtmAccountProfile>> {
        var headerProfile: YtmAccountProfile? = null
        val profiles = mutableListOf<YtmAccountProfile>()

        fun extractPageId(node: JSONObject): String? {
            val tokens = node.optJSONObject("serviceEndpoint")
                ?.optJSONObject("selectActiveIdentityEndpoint")
                ?.optJSONArray("supportedTokens")
                ?: node.optJSONObject("navigationEndpoint")
                    ?.optJSONObject("selectActiveIdentityEndpoint")
                    ?.optJSONArray("supportedTokens")
                ?: return null
            var pageId: String? = null
            for (i in 0 until tokens.length()) {
                val tok = tokens.optJSONObject(i) ?: continue
                tok.optJSONObject("pageIdToken")?.optString("pageId")
                    ?.takeIf { it.isNotBlank() }?.let { pageId = it }
                if (pageId == null) {
                    tok.optJSONObject("offlineCacheKeyToken")?.optString("clientCacheKey")
                        ?.takeIf { it.isNotBlank() }?.let { pageId = it }
                }
            }
            return pageId
        }

        fun extractAuthUser(node: JSONObject): String {
            val tokens = node.optJSONObject("serviceEndpoint")
                ?.optJSONObject("selectActiveIdentityEndpoint")
                ?.optJSONArray("supportedTokens")
                ?: return currentAuthUser
            for (i in 0 until tokens.length()) {
                val tok = tokens.optJSONObject(i) ?: continue
                tok.optJSONObject("authUserToken")?.optString("authUser")
                    ?.takeIf { it.isNotBlank() }?.let { return it }
            }
            return currentAuthUser
        }

        fun walk(node: Any?) {
            when (node) {
                is JSONObject -> {
                    node.optJSONObject("activeAccountHeaderRenderer")?.let { hdr ->
                        val name = hdr.optJSONObject("accountName")?.let(::extractRunsOrSimpleText)
                            ?.let(::unescapeHtml)?.trim().orEmpty()
                        val email = hdr.optJSONObject("email")?.let(::extractRunsOrSimpleText)
                            ?.let(::unescapeHtml)?.trim().orEmpty()
                        val handle = hdr.optJSONObject("channelHandle")?.let(::extractRunsOrSimpleText)
                            ?.let(::unescapeHtml)?.trim().orEmpty()
                        val avatar = extractThumbnailUrl(hdr.optJSONObject("accountPhoto"))
                        if (name.isNotBlank() || email.isNotBlank() || handle.isNotBlank()) {
                            headerProfile = YtmAccountProfile(
                                name = name.ifBlank { handle.ifBlank { email } },
                                handle = handle,
                                email = email,
                                avatarUrl = avatar,
                                pageId = currentPageId,
                                authUser = currentAuthUser,
                                isSelected = true
                            )
                        }
                    }
                    node.optJSONObject("accountItemRenderer")?.let { item ->
                        val name = item.optJSONObject("accountName")?.let(::extractRunsOrSimpleText)
                            ?.let(::unescapeHtml)?.trim().orEmpty()
                        val byline = item.optJSONObject("accountByline")?.let(::extractRunsOrSimpleText)
                            ?.let(::unescapeHtml)?.trim().orEmpty()
                        val handle = item.optJSONObject("channelHandle")?.let(::extractRunsOrSimpleText)
                            ?.let(::unescapeHtml)?.trim().orEmpty()
                        val email = if (byline.contains("@") && !byline.startsWith("@")) byline else ""
                        val handleResolved = handle.ifBlank { if (byline.startsWith("@")) byline else "" }
                        val avatar = extractThumbnailUrl(item.optJSONObject("accountPhoto"))
                        val pageId = extractPageId(item)
                        val authUser = extractAuthUser(item)
                        val isSelected = item.optBoolean("isSelected", false) ||
                            (!currentPageId.isNullOrBlank() && currentPageId == pageId)
                        if (name.isNotBlank()) {
                            profiles.add(
                                YtmAccountProfile(
                                    name = name,
                                    handle = handleResolved,
                                    email = email.ifBlank { headerProfile?.email.orEmpty() },
                                    avatarUrl = avatar,
                                    pageId = pageId,
                                    authUser = authUser,
                                    isSelected = isSelected
                                )
                            )
                        }
                        return
                    }
                    val keys = node.keys()
                    while (keys.hasNext()) walk(node.opt(keys.next()))
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) walk(node.opt(i))
                }
            }
        }
        walk(root)

        val uniqueProfiles = profiles.distinctBy { "${it.pageId.orEmpty()}_${it.name}_${it.handle}" }
        val active = uniqueProfiles.firstOrNull { !currentPageId.isNullOrBlank() && it.pageId == currentPageId }
            ?: uniqueProfiles.firstOrNull { it.isSelected }
            ?: headerProfile
            ?: uniqueProfiles.firstOrNull()
        val resolvedActive = active?.let { a ->
            if (headerProfile != null && a.email.isBlank() && headerProfile!!.email.isNotBlank()) {
                a.copy(email = headerProfile!!.email)
            } else {
                a
            }
        }
        return resolvedActive to uniqueProfiles
    }

    fun parseLibraryPlaylists(root: JSONObject, maxResults: Int = 200): List<YouTubePlaylistPreview> {
        val out = mutableListOf<YouTubePlaylistPreview>()
        val seen = mutableSetOf<String>()
        val cards = parseBrowseCards(root, YtmCardKind.PLAYLIST, maxResults = maxResults.coerceIn(1, 500))
        for (card in cards) {
            val rawBrowse = card.browseId ?: continue
            if (!rawBrowse.startsWith("VL") && !rawBrowse.startsWith("PL") && !rawBrowse.startsWith("RD")) {
                continue
            }
            val playlistId = rawBrowse.removePrefix("VL")
            if (playlistId == "LM" || playlistId == "SE" || playlistId == "SS") continue
            if (seen.add(playlistId)) {
                out.add(
                    YouTubePlaylistPreview(
                        playlistId = playlistId,
                        title = card.title,
                        channelTitle = card.subtitle.ifBlank { "YouTube Music" },
                        description = "Synced from YouTube Music Library",
                        artworkUrl = card.artworkUrl
                    )
                )
            }
        }
        return out
    }

    fun parseLikedSongs(root: JSONObject, maxResults: Int = 2500): List<ImportedTrack> {
        val out = mutableListOf<ImportedTrack>()
        val seen = mutableSetOf<String>()
        collectSongsFromNode(root, maxResults.coerceIn(1, 5000), out, seen, fallbackAlbum = "Liked Music")
        return out
    }

    fun extractNextContinuationToken(root: JSONObject): String? {
        fun walk(node: Any?): String? {
            when (node) {
                is JSONObject -> {
                    node.optJSONObject("nextContinuationData")
                        ?.optString("continuation")
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { return it }
                    node.optJSONObject("continuationItemRenderer")
                        ?.optJSONObject("continuationEndpoint")
                        ?.optJSONObject("continuationCommand")
                        ?.optString("token")
                        ?.trim()
                        ?.takeIf { it.isNotEmpty() }
                        ?.let { return it }
                    val keys = node.keys()
                    while (keys.hasNext()) {
                        val key = keys.next()
                        if (key == "reloadContinuationData") continue
                        walk(node.opt(key))?.let { return it }
                    }
                }
                is JSONArray -> {
                    for (i in 0 until node.length()) {
                        walk(node.opt(i))?.let { return it }
                    }
                }
            }
            return null
        }
        return walk(root)
    }

    private fun collectChips(node: Any?, out: MutableList<YtmHomeChip>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("chipCloudChipRenderer")?.let { chip ->
                    val title = chip.optJSONObject("text")?.let(::extractRunsOrSimpleText)
                        ?.let(::unescapeHtml)?.trim().orEmpty()
                    val params = chip.optJSONObject("navigationEndpoint")
                        ?.optJSONObject("browseEndpoint")
                        ?.optString("params")
                        ?.trim().orEmpty()
                    val selected = chip.optBoolean("isSelected", false)
                    if (title.isNotEmpty() && params.isNotEmpty()) {
                        out.add(YtmHomeChip(title = title, params = params, isSelected = selected))
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) collectChips(node.opt(keys.next()), out)
            }
            is JSONArray -> {
                for (i in 0 until node.length()) collectChips(node.opt(i), out)
            }
        }
    }

    private fun collectShelves(node: Any?, out: MutableList<YtmShelf>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicCarouselShelfRenderer")?.let { shelf ->
                    parseCarouselShelf(shelf)?.let { out.add(it) }
                    return
                }
                node.optJSONObject("musicShelfRenderer")?.let { shelf ->
                    parseListShelf(shelf)?.let { out.add(it) }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) collectShelves(node.opt(keys.next()), out)
            }
            is JSONArray -> {
                for (i in 0 until node.length()) collectShelves(node.opt(i), out)
            }
        }
    }

    private fun collectGridRenderers(node: Any?, out: MutableList<YtmShelf>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("gridRenderer")?.let { grid ->
                    val headerTitle = grid.optJSONObject("header")
                        ?.optJSONObject("gridHeaderRenderer")
                        ?.optJSONObject("title")
                        ?.let(::extractRunsOrSimpleText)
                        ?.let(::unescapeHtml)
                        ?.trim()
                        ?: "Browse"
                    val items = grid.optJSONArray("items") ?: return
                    val cards = mutableListOf<YtmBrowseCard>()
                    for (i in 0 until items.length()) {
                        val item = items.optJSONObject(i) ?: continue
                        item.optJSONObject("musicNavigationButtonRenderer")?.let { navBtn ->
                            parseMoodButton(navBtn)?.let { cards.add(it) }
                        }
                        item.optJSONObject("musicTwoRowItemRenderer")?.let { tr ->
                            parseTwoRowCard(tr)?.let { cards.add(it) }
                        }
                    }
                    if (cards.isNotEmpty()) {
                        out.add(YtmShelf(title = headerTitle, cards = cards))
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) collectGridRenderers(node.opt(keys.next()), out)
            }
            is JSONArray -> {
                for (i in 0 until node.length()) collectGridRenderers(node.opt(i), out)
            }
        }
    }

    private fun parseMoodButton(btn: JSONObject): YtmBrowseCard? {
        val title = btn.optJSONObject("buttonText")?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val browse = btn.optJSONObject("clickCommand")?.optJSONObject("browseEndpoint") ?: return null
        val browseId = browse.optString("browseId").trim().takeIf { it.isNotEmpty() } ?: return null
        val params = browse.optString("params").trim().takeIf { it.isNotEmpty() }
        val color = btn.optJSONObject("solid")?.optLong("leftStripeColor")?.takeIf { it != 0L }
        return YtmBrowseCard(
            id = "mood_${browseId}_${params ?: title}",
            title = title,
            subtitle = "Moods & Genres",
            artworkUrl = "",
            browseId = browseId,
            browseParams = params,
            kind = YtmCardKind.MOOD_CATEGORY,
            accentColorHex = color
        )
    }

    private fun parseCarouselShelf(shelf: JSONObject): YtmShelf? {
        val header = shelf.optJSONObject("header")?.optJSONObject("musicCarouselShelfBasicHeaderRenderer")
        val title = header?.optJSONObject("title")?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)?.trim().orEmpty().ifBlank { "Featured" }
        val strapline = header?.optJSONObject("strapline")?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)?.trim()?.takeIf { it.isNotEmpty() }
        val moreEndpoint = header?.optJSONObject("moreContentButton")
            ?.optJSONObject("buttonRenderer")
            ?.optJSONObject("navigationEndpoint")
            ?.optJSONObject("browseEndpoint")
        val browseId = moreEndpoint?.optString("browseId")?.trim()?.takeIf { it.isNotEmpty() }
        val browseParams = moreEndpoint?.optString("params")?.trim()?.takeIf { it.isNotEmpty() }

        val contents = shelf.optJSONArray("contents") ?: return null
        val tracks = mutableListOf<ImportedTrack>()
        val cards = mutableListOf<YtmBrowseCard>()

        for (i in 0 until contents.length()) {
            val item = contents.optJSONObject(i) ?: continue
            item.optJSONObject("musicResponsiveListItemRenderer")?.let { lr ->
                parseResponsiveSong(lr)?.let { tracks.add(it) }
                    ?: parseResponsiveBrowseCard(lr, YtmCardKind.ALBUM)?.let { cards.add(it) }
            }
            item.optJSONObject("musicTwoRowItemRenderer")?.let { tr ->
                parseTwoRowCard(tr)?.let { card ->
                    cards.add(card)
                    if (card.browseId.isNullOrBlank()) {
                        card.toImportedTrackOrNull()?.let { tracks.add(it) }
                    }
                }
            }
            item.optJSONObject("musicNavigationButtonRenderer")?.let { navBtn ->
                parseMoodButton(navBtn)?.let { cards.add(it) }
            }
        }
        if (tracks.isEmpty() && cards.isEmpty()) return null
        return YtmShelf(
            title = title,
            strapline = strapline,
            tracks = tracks.distinctBy { it.trackId },
            cards = cards.distinctBy { it.id },
            browseId = browseId,
            browseParams = browseParams
        )
    }

    private fun parseListShelf(shelf: JSONObject): YtmShelf? {
        val title = shelf.optJSONObject("title")?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)?.trim().orEmpty().ifBlank { "Selection" }
        val bottomEndpoint = shelf.optJSONObject("bottomEndpoint")?.optJSONObject("browseEndpoint")
        val contents = shelf.optJSONArray("contents") ?: return null
        val tracks = mutableListOf<ImportedTrack>()
        val cards = mutableListOf<YtmBrowseCard>()
        for (i in 0 until contents.length()) {
            val item = contents.optJSONObject(i) ?: continue
            item.optJSONObject("musicResponsiveListItemRenderer")?.let { lr ->
                parseResponsiveSong(lr)?.let { tracks.add(it) }
                    ?: parseResponsiveBrowseCard(lr, YtmCardKind.ALBUM)?.let { cards.add(it) }
            }
        }
        if (tracks.isEmpty() && cards.isEmpty()) return null
        return YtmShelf(
            title = title,
            tracks = tracks.distinctBy { it.trackId },
            cards = cards.distinctBy { it.id },
            browseId = bottomEndpoint?.optString("browseId")?.takeIf { it.isNotBlank() },
            browseParams = bottomEndpoint?.optString("params")?.takeIf { it.isNotBlank() }
        )
    }

    private fun parseTwoRowCard(tr: JSONObject): YtmBrowseCard? {
        val title = tr.optJSONObject("title")?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val subtitle = tr.optJSONObject("subtitle")?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)?.trim().orEmpty()
        val nav = tr.optJSONObject("navigationEndpoint")
        val watchObj = nav?.optJSONObject("watchEndpoint")
        val watchVideoId = watchObj?.optString("videoId")?.trim()
            ?.takeIf { it.matches(VIDEO_ID_REGEX) }
        val watchEndpointPlaylistId = watchObj?.optString("playlistId")?.trim()
            ?.takeIf { it.isNotEmpty() }
        val browse = nav?.optJSONObject("browseEndpoint")
        val browseId = browse?.optString("browseId")?.trim()?.takeIf { it.isNotEmpty() }
        val browseParams = browse?.optString("params")?.trim()?.takeIf { it.isNotEmpty() }
        val watchPlaylistId = nav?.optJSONObject("watchPlaylistEndpoint")?.optString("playlistId")
            ?.trim()?.takeIf { it.isNotEmpty() }
            ?: watchEndpointPlaylistId
        val effectiveBrowseId = browseId ?: watchPlaylistId?.let {
            if (it.startsWith("VL") || it.startsWith("MPRE") || it.startsWith("OLAK")) it else "VL$it"
        }

        val kind = when {
            effectiveBrowseId?.startsWith("UC") == true -> YtmCardKind.ARTIST
            effectiveBrowseId?.startsWith("MPRE") == true || effectiveBrowseId?.startsWith("OLAK") == true -> YtmCardKind.ALBUM
            effectiveBrowseId?.startsWith("MPSP") == true -> YtmCardKind.PODCAST
            effectiveBrowseId != null -> YtmCardKind.PLAYLIST
            watchVideoId != null -> YtmCardKind.VIDEO
            else -> YtmCardKind.PLAYLIST
        }

        val art = extractThumbnailUrl(tr.optJSONObject("thumbnailRenderer"))
            .ifBlank { watchVideoId?.let { "https://i.ytimg.com/vi/$it/hqdefault.jpg" }.orEmpty() }

        val key = effectiveBrowseId ?: watchVideoId ?: title
        return YtmBrowseCard(
            id = "card_${key.hashCode()}_$key",
            title = title,
            subtitle = subtitle.ifBlank { "YouTube Music" },
            artworkUrl = art,
            browseId = effectiveBrowseId,
            browseParams = browseParams,
            videoId = watchVideoId,
            kind = kind
        )
    }

    private fun parseResponsiveBrowseCard(
        lr: JSONObject,
        fallbackKind: YtmCardKind
    ): YtmBrowseCard? {
        val browse = lr.optJSONObject("navigationEndpoint")?.optJSONObject("browseEndpoint") ?: return null
        val browseId = browse.optString("browseId").trim().takeIf { it.isNotEmpty() } ?: return null
        val browseParams = browse.optString("params").trim().takeIf { it.isNotEmpty() }
        val flexCols = lr.optJSONArray("flexColumns") ?: return null
        val title = flexCols.optJSONObject(0)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
            ?: return null
        val subtitle = flexCols.optJSONObject(1)
            ?.optJSONObject("musicResponsiveListItemFlexColumnRenderer")
            ?.optJSONObject("text")
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            .orEmpty()
        val art = extractThumbnailUrl(lr.optJSONObject("thumbnail"))
        val kind = when {
            browseId.startsWith("UC") -> YtmCardKind.ARTIST
            browseId.startsWith("MPRE") || browseId.startsWith("OLAK") -> YtmCardKind.ALBUM
            browseId.startsWith("MPSP") -> YtmCardKind.PODCAST
            browseId.startsWith("VL") || browseId.startsWith("PL") -> YtmCardKind.PLAYLIST
            else -> fallbackKind
        }
        return YtmBrowseCard(
            id = "card_$browseId",
            title = title,
            subtitle = subtitle.ifBlank { "YouTube Music" },
            artworkUrl = art,
            browseId = browseId,
            browseParams = browseParams,
            kind = kind
        )
    }

    private fun parseResponsiveSong(
        obj: JSONObject,
        fallbackAlbum: String = "YouTube Music"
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
        var album = fallbackAlbum
        var durationMs = 180_000L

        if (subtitleRuns != null) {
            val parts = mutableListOf<String>()
            for (i in 0 until subtitleRuns.length()) {
                val txt = subtitleRuns.optJSONObject(i)?.optString("text")?.trim().orEmpty()
                if (txt.isBlank() || txt == "•" || txt == "·" || txt == "," || txt == "&") continue
                val colonDur = parseColonDurationMs(txt)
                if (colonDur > 0L) {
                    durationMs = colonDur
                } else if (!txt.equals("Song", true) && !txt.equals("Video", true) &&
                    !txt.endsWith("plays", true) && !txt.endsWith("views", true)
                ) {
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
            if (fixedDur > 0L) durationMs = fixedDur
        }

        val art = extractThumbnailUrl(obj.optJSONObject("thumbnail"))
            .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
            .take(500)

        return ImportedTrack(
            trackId = "yt_$videoId",
            sourcePlatform = "YOUTUBE",
            title = title,
            artist = artist,
            album = album,
            artworkUrl = art,
            externalUrl = "https://music.youtube.com/watch?v=$videoId",
            previewUrl = null,
            durationMs = durationMs
        )
    }

    private fun collectSongsFromNode(
        node: Any?,
        limit: Int,
        out: MutableList<ImportedTrack>,
        seenIds: MutableSet<String>,
        fallbackAlbum: String
    ) {
        if (out.size >= limit || node == null) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicResponsiveListItemRenderer")?.let { lr ->
                    parseResponsiveSong(lr, fallbackAlbum)?.let { track ->
                        if (seenIds.add(track.trackId)) out.add(track)
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext() && out.size < limit) {
                    collectSongsFromNode(node.opt(keys.next()), limit, out, seenIds, fallbackAlbum)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (out.size >= limit) break
                    collectSongsFromNode(node.opt(i), limit, out, seenIds, fallbackAlbum)
                }
            }
        }
    }

    private fun collectPanelVideos(
        node: Any?,
        limit: Int,
        out: MutableList<ImportedTrack>,
        seenIds: MutableSet<String>
    ) {
        if (out.size >= limit || node == null) return
        when (node) {
            is JSONObject -> {
                node.optJSONObject("playlistPanelVideoRenderer")?.let { vr ->
                    val videoId = vr.optString("videoId").trim()
                    if (videoId.matches(VIDEO_ID_REGEX)) {
                        val title = vr.optJSONObject("title")?.let(::extractRunsOrSimpleText)
                            ?.let(::unescapeHtml)?.trim().orEmpty()
                        val artist = vr.optJSONObject("longBylineText")?.let(::extractRunsOrSimpleText)
                            ?.substringBefore("•")?.let(::unescapeHtml)?.trim()
                            ?: vr.optJSONObject("shortBylineText")?.let(::extractRunsOrSimpleText)
                                ?.let(::unescapeHtml)?.trim()
                            ?: "YouTube Music Artist"
                        val durationMs = parseColonDurationMs(
                            vr.optJSONObject("lengthText")?.let(::extractRunsOrSimpleText)
                        ).takeIf { it > 0L } ?: 180_000L
                        val art = extractThumbnailUrl(vr.optJSONObject("thumbnail"))
                            .ifBlank { "https://i.ytimg.com/vi/$videoId/hqdefault.jpg" }
                        if (title.isNotBlank() && seenIds.add("yt_$videoId")) {
                            out.add(
                                ImportedTrack(
                                    trackId = "yt_$videoId",
                                    sourcePlatform = "YOUTUBE",
                                    title = title.take(160),
                                    artist = artist.replace(CHANNEL_TOPIC_REGEX, "").trim().ifBlank { "YouTube Music" }.take(160),
                                    album = "Up Next Radio",
                                    artworkUrl = art.take(500),
                                    externalUrl = "https://music.youtube.com/watch?v=$videoId",
                                    durationMs = durationMs
                                )
                            )
                        }
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext() && out.size < limit) {
                    collectPanelVideos(node.opt(keys.next()), limit, out, seenIds)
                }
            }
            is JSONArray -> {
                for (i in 0 until node.length()) {
                    if (out.size >= limit) break
                    collectPanelVideos(node.opt(i), limit, out, seenIds)
                }
            }
        }
    }

    private fun collectChartCountries(node: Any?, out: MutableList<YtmCountryOption>) {
        when (node) {
            is JSONObject -> {
                node.optJSONObject("musicMultiSelectMenuItemRenderer")?.let { item ->
                    val name = item.optJSONObject("title")?.let(::extractRunsOrSimpleText)
                        ?.let(::unescapeHtml)?.trim().orEmpty()
                    val code = item.optJSONObject("formItemModifyCommand")
                        ?.optString("formDataItemId")
                        ?.takeIf { it.length == 2 }
                        ?: item.optJSONObject("selectedCommand")
                            ?.optJSONObject("browseEndpoint")
                            ?.optString("formData")
                            ?.let { Regex("""[A-Z]{2}""").find(it)?.value }
                    if (name.isNotBlank() && !code.isNullOrBlank()) {
                        out.add(YtmCountryOption(code = code, name = name))
                    }
                    return
                }
                val keys = node.keys()
                while (keys.hasNext()) collectChartCountries(node.opt(keys.next()), out)
            }
            is JSONArray -> {
                for (i in 0 until node.length()) collectChartCountries(node.opt(i), out)
            }
        }
    }

    private fun extractHeaderTitle(root: JSONObject): String? {
        val header = root.optJSONObject("header") ?: return null
        return (header.optJSONObject("musicHeaderRenderer")?.optJSONObject("title")
            ?: header.optJSONObject("musicDetailHeaderRenderer")?.optJSONObject("title")
            ?: header.optJSONObject("musicResponsiveHeaderRenderer")?.optJSONObject("title"))
            ?.let(::extractRunsOrSimpleText)
            ?.let(::unescapeHtml)
            ?.trim()
            ?.takeIf { it.isNotEmpty() }
    }

    private fun extractThumbnailUrl(obj: JSONObject?): String {
        if (obj == null) return ""
        val arr = obj.optJSONArray("thumbnails")
            ?: obj.optJSONObject("musicThumbnailRenderer")?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: obj.optJSONObject("croppedSquareThumbnailRenderer")?.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
            ?: obj.optJSONObject("thumbnail")?.optJSONArray("thumbnails")
        if (arr != null && arr.length() > 0) {
            val u = arr.optJSONObject(arr.length() - 1)?.optString("url").orEmpty()
            if (u.startsWith("http")) return u
        }
        val nested = findObjectByKey(obj, "thumbnail")
        val nestedArr = nested?.optJSONArray("thumbnails")
        if (nestedArr != null && nestedArr.length() > 0) {
            val u = nestedArr.optJSONObject(nestedArr.length() - 1)?.optString("url").orEmpty()
            if (u.startsWith("http")) return u
        }
        return ""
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

    private fun unescapeHtml(raw: String): String {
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

    val DEFAULT_CHART_COUNTRIES: List<YtmCountryOption> = listOf(
        YtmCountryOption("ZZ", "Global"),
        YtmCountryOption("AR", "Argentina"),
        YtmCountryOption("AU", "Australia"),
        YtmCountryOption("AT", "Austria"),
        YtmCountryOption("BE", "Belgium"),
        YtmCountryOption("BO", "Bolivia"),
        YtmCountryOption("BR", "Brazil"),
        YtmCountryOption("CA", "Canada"),
        YtmCountryOption("CL", "Chile"),
        YtmCountryOption("CO", "Colombia"),
        YtmCountryOption("CR", "Costa Rica"),
        YtmCountryOption("CZ", "Czechia"),
        YtmCountryOption("DK", "Denmark"),
        YtmCountryOption("DO", "Dominican Republic"),
        YtmCountryOption("EC", "Ecuador"),
        YtmCountryOption("EG", "Egypt"),
        YtmCountryOption("SV", "El Salvador"),
        YtmCountryOption("EE", "Estonia"),
        YtmCountryOption("FI", "Finland"),
        YtmCountryOption("FR", "France"),
        YtmCountryOption("DE", "Germany"),
        YtmCountryOption("GH", "Ghana"),
        YtmCountryOption("GR", "Greece"),
        YtmCountryOption("GT", "Guatemala"),
        YtmCountryOption("HN", "Honduras"),
        YtmCountryOption("HK", "Hong Kong"),
        YtmCountryOption("HU", "Hungary"),
        YtmCountryOption("IS", "Iceland"),
        YtmCountryOption("IN", "India"),
        YtmCountryOption("ID", "Indonesia"),
        YtmCountryOption("IE", "Ireland"),
        YtmCountryOption("IL", "Israel"),
        YtmCountryOption("IT", "Italy"),
        YtmCountryOption("JP", "Japan"),
        YtmCountryOption("KE", "Kenya"),
        YtmCountryOption("LV", "Latvia"),
        YtmCountryOption("LT", "Lithuania"),
        YtmCountryOption("LU", "Luxembourg"),
        YtmCountryOption("MY", "Malaysia"),
        YtmCountryOption("MX", "Mexico"),
        YtmCountryOption("MA", "Morocco"),
        YtmCountryOption("NL", "Netherlands"),
        YtmCountryOption("NZ", "New Zealand"),
        YtmCountryOption("NI", "Nicaragua"),
        YtmCountryOption("NG", "Nigeria"),
        YtmCountryOption("NO", "Norway"),
        YtmCountryOption("PA", "Panama"),
        YtmCountryOption("PY", "Paraguay"),
        YtmCountryOption("PE", "Peru"),
        YtmCountryOption("PH", "Philippines"),
        YtmCountryOption("PL", "Poland"),
        YtmCountryOption("PT", "Portugal"),
        YtmCountryOption("PR", "Puerto Rico"),
        YtmCountryOption("RO", "Romania"),
        YtmCountryOption("RU", "Russia"),
        YtmCountryOption("SA", "Saudi Arabia"),
        YtmCountryOption("RS", "Serbia"),
        YtmCountryOption("SG", "Singapore"),
        YtmCountryOption("SK", "Slovakia"),
        YtmCountryOption("ZA", "South Africa"),
        YtmCountryOption("KR", "South Korea"),
        YtmCountryOption("ES", "Spain"),
        YtmCountryOption("SE", "Sweden"),
        YtmCountryOption("CH", "Switzerland"),
        YtmCountryOption("TW", "Taiwan"),
        YtmCountryOption("TZ", "Tanzania"),
        YtmCountryOption("TH", "Thailand"),
        YtmCountryOption("TR", "Turkey"),
        YtmCountryOption("UG", "Uganda"),
        YtmCountryOption("UA", "Ukraine"),
        YtmCountryOption("AE", "United Arab Emirates"),
        YtmCountryOption("GB", "United Kingdom"),
        YtmCountryOption("US", "United States"),
        YtmCountryOption("UY", "Uruguay"),
        YtmCountryOption("VN", "Vietnam"),
        YtmCountryOption("ZW", "Zimbabwe")
    )
}
