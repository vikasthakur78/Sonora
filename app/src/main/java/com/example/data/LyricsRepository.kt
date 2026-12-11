package com.example.data

import android.content.Context
import android.net.Uri
import android.provider.DocumentsContract
import com.example.model.ImportedTrack
import com.example.model.LyricsProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.HttpUrl.Companion.toHttpUrl
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit
import kotlin.math.abs

data class TimedWord(
    val text: String,
    val startMs: Long,
    val endMs: Long
)

data class SyncedLyricLine(
    val startMs: Long,
    val endMs: Long,
    val text: String,
    val words: List<TimedWord>
)

data class LyricsDocument(
    val trackId: String,
    val sourceName: String,
    val isSynced: Boolean,
    val lines: List<SyncedLyricLine>
)

sealed interface LyricsUiState {
    data object Disabled : LyricsUiState
    data object Loading : LyricsUiState
    data class Loaded(val document: LyricsDocument) : LyricsUiState
    data class Empty(val message: String) : LyricsUiState
}

class LyricsRepository(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3500, TimeUnit.MILLISECONDS)
        .readTimeout(5000, TimeUnit.MILLISECONDS)
        .callTimeout(7000, TimeUnit.MILLISECONDS)
        .build()
) {
    private val cache = ConcurrentHashMap<String, LyricsDocument>()
    private val missCache = ConcurrentHashMap<String, Long>()

    private data class ScoredLyricsCandidate(
        val document: LyricsDocument,
        val priorityScore: Int
    )

    suspend fun loadLyricsForTrack(
        context: Context,
        track: ImportedTrack,
        enabledProviders: Set<String>,
        lyricsFolderUri: String?,
        allowPlainLyricsFallback: Boolean = true
    ): LyricsDocument? = withContext(Dispatchers.IO) {
        val cacheKey = "${track.trackId}|${lyricsFolderUri.orEmpty()}|$allowPlainLyricsFallback|${enabledProviders.sorted().joinToString(",")}"
        cache[cacheKey]?.let { return@withContext it }
        missCache[cacheKey]?.let { expiresAt ->
            if (System.currentTimeMillis() < expiresAt) return@withContext null
            missCache.remove(cacheKey)
        }

        // 1. Check user's local .lrc folder first (e.g. Song.lrc)
        if (!lyricsFolderUri.isNullOrBlank()) {
            val localDoc = findLocalLrcLyrics(context, track, Uri.parse(lyricsFolderUri))
            if (localDoc != null) {
                cache[cacheKey] = localDoc
                return@withContext localDoc
            }
        }

        if (enabledProviders.isEmpty()) {
            return@withContext null
        }

        val variants = extractArtistTitleVariants(track.title, track.artist)
        if (variants.isEmpty()) return@withContext null

        val hasCommunityMirror = listOf(
            LyricsProvider.LYRICSPLUS.id,
            LyricsProvider.BETTERLYRICS.id,
            LyricsProvider.LRC_RED.id,
            LyricsProvider.BINILYRICS.id,
            LyricsProvider.UNISON.id
        ).any { enabledProviders.contains(it) }

        val candidates = coroutineScope {
            val jobs = buildList {
                if (enabledProviders.contains(LyricsProvider.LRCLIB.id)) {
                    add(async {
                        fetchFromLrcLib(track, variants)?.let { doc ->
                            val bonus = if (doc.isSynced) 120 else 30
                            ScoredLyricsCandidate(doc, bonus + if (doc.lines.any { it.words.size > 1 }) 20 else 0)
                        }
                    })
                }
                if (hasCommunityMirror) {
                    add(async {
                        fetchFromLyricsPlusMirrors(track, variants, enabledProviders)?.let { doc ->
                            val wordRichBonus = if (doc.lines.any { it.words.size > 1 }) 35 else 0
                            ScoredLyricsCandidate(doc, (if (doc.isSynced) 130 else 28) + wordRichBonus)
                        }
                    })
                }
                if (enabledProviders.contains(LyricsProvider.NETEASE.id)) {
                    add(async {
                        fetchFromNetEase(track, variants)?.let { doc ->
                            ScoredLyricsCandidate(doc, if (doc.isSynced) 115 else 25)
                        }
                    })
                }
                if (enabledProviders.contains(LyricsProvider.KUGOU.id)) {
                    add(async {
                        fetchFromKuGou(track, variants)?.let { doc ->
                            ScoredLyricsCandidate(doc, if (doc.isSynced) 110 else 20)
                        }
                    })
                }
                if (enabledProviders.contains(LyricsProvider.YOUTUBE_CAPTIONS.id)) {
                    add(async {
                        fetchFromYouTubeCaptions(track)?.let { doc ->
                            ScoredLyricsCandidate(doc, if (doc.isSynced) 95 else 18)
                        }
                    })
                }
                if (allowPlainLyricsFallback && enabledProviders.contains(LyricsProvider.LYRICS_OVH.id)) {
                    add(async {
                        fetchFromLyricsOvh(track, variants)?.let { doc ->
                            ScoredLyricsCandidate(doc, 22)
                        }
                    })
                }
            }
            jobs.awaitAll().filterNotNull()
        }

        val bestSynced = candidates
            .filter { it.document.isSynced && it.document.lines.isNotEmpty() }
            .maxByOrNull { it.priorityScore }
            ?.document

        val chosen = bestSynced ?: if (allowPlainLyricsFallback) {
            candidates
                .filter { it.document.lines.isNotEmpty() }
                .maxByOrNull { it.priorityScore }
                ?.document
        } else {
            null
        }

        if (chosen != null) {
            cache[cacheKey] = chosen
        } else {
            missCache[cacheKey] = System.currentTimeMillis() + MISS_CACHE_TTL_MS
        }
        chosen
    }

    internal fun extractArtistTitleVariants(rawTitle: String, rawArtist: String): List<Pair<String, String>> {
        val out = linkedSetOf<Pair<String, String>>()
        val cleanedArtist = cleanSearchArtist(rawArtist)
        val cleanedTitle = cleanSearchTitle(rawTitle)

        // Check if rawTitle follows "Artist - Track" / "Track - Artist" pattern common on YouTube
        val preNoiseTrimmed = rawTitle
            .replace(BRACKET_NOISE_REGEX, " ")
            .replace(VIDEO_NOISE_REGEX, " ")
            .substringBefore('|')
            .substringBefore("//")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
        val dashSplit = DASH_SPLIT_REGEX.split(preNoiseTrimmed, limit = 2)
        if (dashSplit.size == 2) {
            val left = cleanSearchTitle(dashSplit[0])
            val right = cleanSearchTitle(dashSplit[1])
            if (left.isNotBlank() && right.isNotBlank()) {
                // Standard YouTube upload: "Artist - Song Name"
                out.add(left to right)
                if (cleanedArtist.isNotBlank() && !isGenericChannelName(cleanedArtist)) {
                    out.add(cleanedArtist to right)
                    out.add(cleanedArtist to left)
                }
                out.add(right to left)
            }
        }

        if (cleanedTitle.isNotBlank()) {
            val artistForPair = if (isGenericChannelName(cleanedArtist)) "" else cleanedArtist
            out.add(artistForPair to cleanedTitle)
            if (cleanedArtist.isNotBlank() && artistForPair.isEmpty()) {
                out.add(cleanedArtist to cleanedTitle)
            }
            if (artistForPair.isNotBlank()) {
                out.add("" to cleanedTitle)
            }
        }

        return out.filter { (_, title) -> title.isNotBlank() }.take(4)
    }

    private fun fetchFromLrcLib(
        track: ImportedTrack,
        variants: List<Pair<String, String>>,
        sourceLabel: String = "LRCLIB"
    ): LyricsDocument? {
        for ((artist, title) in variants.take(2)) {
            val directDoc = runCatching {
                val builder = "https://lrclib.net/api/get".toHttpUrl().newBuilder()
                    .addQueryParameter("track_name", title)
                if (artist.isNotBlank()) {
                    builder.addQueryParameter("artist_name", artist)
                }
                if (track.album.isNotBlank() && track.album != "On This Phone" &&
                    !track.album.contains("YouTube", true) && !track.album.contains("Audius", true)
                ) {
                    builder.addQueryParameter("album_name", track.album)
                }
                if (track.durationMs > 1000L) {
                    builder.addQueryParameter("duration", (track.durationMs / 1000L).toString())
                }
                val req = Request.Builder()
                    .url(builder.build())
                    .header("User-Agent", "Sonora/1.0")
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val json = JSONObject(resp.body?.string().orEmpty())
                    parseLrcLibEntry(track, json, sourceLabel)
                }
            }.getOrNull()
            if (directDoc != null && directDoc.isSynced) return directDoc
        }

        var bestPlain: LyricsDocument? = null
        for ((artist, title) in variants.take(3)) {
            val searchQuery = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
            val found = runCatching {
                val searchUrl = "https://lrclib.net/api/search".toHttpUrl().newBuilder()
                    .addQueryParameter("q", searchQuery)
                    .build()
                val req = Request.Builder()
                    .url(searchUrl)
                    .header("User-Agent", "Sonora/1.0")
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val arr = JSONArray(resp.body?.string().orEmpty())
                    var candidatePlain: LyricsDocument? = null
                    var bestSyncedDoc: LyricsDocument? = null
                    var bestSyncedScore = Int.MIN_VALUE

                    for (i in 0 until minOf(arr.length(), 8)) {
                        val item = arr.optJSONObject(i) ?: continue
                        val doc = parseLrcLibEntry(track, item, sourceLabel) ?: continue
                        val itemDurSec = item.optDouble("duration", 0.0)
                        val durScore = if (track.durationMs > 0L && itemDurSec > 1.0) {
                            val diff = abs(itemDurSec - track.durationMs / 1000.0)
                            when {
                                diff <= 4.0 -> 30
                                diff <= 15.0 -> 15
                                diff > 60.0 -> -20
                                else -> 0
                            }
                        } else 0
                        if (doc.isSynced) {
                            if (durScore > bestSyncedScore) {
                                bestSyncedScore = durScore
                                bestSyncedDoc = doc
                            }
                        } else if (candidatePlain == null) {
                            candidatePlain = doc
                        }
                    }
                    bestSyncedDoc ?: candidatePlain
                }
            }.getOrNull()
            if (found != null) {
                if (found.isSynced) return found
                if (bestPlain == null) bestPlain = found
            }
        }
        return bestPlain
    }

    private fun parseLrcLibEntry(
        track: ImportedTrack,
        json: JSONObject,
        sourceLabel: String
    ): LyricsDocument? {
        val synced = json.optString("syncedLyrics").trim()
        if (synced.isNotBlank() && !synced.equals("null", ignoreCase = true)) {
            val parsed = parseLrcText(synced, track.durationMs)
            if (parsed.isNotEmpty()) {
                return LyricsDocument(
                    trackId = track.trackId,
                    sourceName = sourceLabel,
                    isSynced = true,
                    lines = parsed
                )
            }
        }
        val plain = json.optString("plainLyrics").trim()
        if (plain.isNotBlank() && !plain.equals("null", ignoreCase = true)) {
            val parsedPlain = buildPlainLines(plain, track.durationMs)
            if (parsedPlain.isNotEmpty()) {
                return LyricsDocument(
                    trackId = track.trackId,
                    sourceName = sourceLabel,
                    isSynced = false,
                    lines = parsedPlain
                )
            }
        }
        return null
    }

    private fun fetchFromLyricsPlusMirrors(
        track: ImportedTrack,
        variants: List<Pair<String, String>>,
        enabledProviders: Set<String>
    ): LyricsDocument? {
        val primary = variants.firstOrNull() ?: return null
        val (artist, title) = primary
        val mirrorLabel = when {
            enabledProviders.contains(LyricsProvider.LYRICSPLUS.id) -> "LyricsPlus"
            enabledProviders.contains(LyricsProvider.BETTERLYRICS.id) -> "BetterLyrics"
            enabledProviders.contains(LyricsProvider.LRC_RED.id) -> "LRC.RED"
            enabledProviders.contains(LyricsProvider.BINILYRICS.id) -> "BiniLyrics"
            else -> "Unison"
        }

        // 1. Try KPoe / LyricsPlus syllable-timed endpoint
        val kpoeDoc = runCatching {
            val urlBuilder = "https://lyricsplus.prjktla.workers.dev/v2/lyrics/get".toHttpUrl().newBuilder()
                .addQueryParameter("title", title)
                .addQueryParameter("artist", artist.ifBlank { cleanSearchArtist(track.artist) })
            if (track.durationMs > 1000L) {
                urlBuilder.addQueryParameter("duration", (track.durationMs / 1000L).toString())
            }
            val req = Request.Builder()
                .url(urlBuilder.build())
                .header("User-Agent", "Sonora/1.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                parseLyricsPlusJson(track, JSONObject(resp.body?.string().orEmpty()), mirrorLabel)
            }
        }.getOrNull()
        if (kpoeDoc != null) return kpoeDoc

        // 2. Try SimpMusic Lyrics public API search
        val query = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
        return runCatching {
            val simpUrl = "https://api-lyrics.simpmusic.org/v1/search".toHttpUrl().newBuilder()
                .addQueryParameter("q", query)
                .build()
            val req = Request.Builder()
                .url(simpUrl)
                .header("User-Agent", "Sonora/1.0")
                .header("Accept", "application/json")
                .build()
            client.newCall(req).execute().use { resp ->
                if (!resp.isSuccessful) return@use null
                val root = JSONObject(resp.body?.string().orEmpty())
                val arr = root.optJSONArray("data") ?: return@use null
                var plainDoc: LyricsDocument? = null
                for (i in 0 until minOf(arr.length(), 4)) {
                    val item = arr.optJSONObject(i) ?: continue
                    val rich = item.optString("richSyncLyrics").trim()
                    if (rich.isNotBlank() && !rich.equals("null", true)) {
                        val lines = parseLrcText(rich, track.durationMs)
                        if (lines.isNotEmpty()) {
                            return@use LyricsDocument(track.trackId, mirrorLabel, true, lines)
                        }
                    }
                    val synced = item.optString("syncedLyrics").trim()
                    if (synced.isNotBlank() && !synced.equals("null", true)) {
                        val lines = parseLrcText(synced, track.durationMs)
                        if (lines.isNotEmpty()) {
                            return@use LyricsDocument(track.trackId, mirrorLabel, true, lines)
                        }
                    }
                    val plain = item.optString("plainLyrics").trim()
                    if (plainDoc == null && plain.isNotBlank() && !plain.equals("null", true)) {
                        val lines = buildPlainLines(plain, track.durationMs)
                        if (lines.isNotEmpty()) {
                            plainDoc = LyricsDocument(track.trackId, mirrorLabel, false, lines)
                        }
                    }
                }
                plainDoc
            }
        }.getOrNull()
    }

    internal fun parseLyricsPlusJson(
        track: ImportedTrack,
        json: JSONObject,
        sourceLabel: String
    ): LyricsDocument? {
        val lyricsArr = json.optJSONArray("lyrics") ?: return null
        val type = json.optString("type").lowercase()
        val parsedLines = mutableListOf<SyncedLyricLine>()

        for (i in 0 until lyricsArr.length()) {
            val item = lyricsArr.optJSONObject(i) ?: continue
            val text = item.optString("text").trim()
            if (text.isBlank()) continue
            val startMs = item.optLong("time", -1L)
            val durMs = item.optLong("duration", 0L)
            val endMs = if (startMs >= 0L && durMs > 0L) {
                startMs + durMs
            } else if (startMs >= 0L) {
                startMs + 3500L
            } else {
                continue
            }

            val syllabus = item.optJSONArray("syllabus")
            val words = if (syllabus != null && syllabus.length() > 0) {
                buildList {
                    for (j in 0 until syllabus.length()) {
                        val wObj = syllabus.optJSONObject(j) ?: continue
                        val wText = wObj.optString("text").trim()
                        if (wText.isBlank()) continue
                        val wStart = wObj.optLong("time", startMs)
                        val wDur = wObj.optLong("duration", 240L).coerceAtLeast(120L)
                        add(TimedWord(wText, wStart, wStart + wDur))
                    }
                }.ifEmpty { buildWordTimings(text, startMs, endMs) }
            } else {
                buildWordTimings(text, startMs, endMs)
            }

            parsedLines.add(
                SyncedLyricLine(
                    startMs = startMs,
                    endMs = endMs,
                    text = text,
                    words = words
                )
            )
        }
        if (parsedLines.isEmpty()) return null
        val isSynced = type != "none" && parsedLines.any { it.startMs >= 0L }
        return LyricsDocument(
            trackId = track.trackId,
            sourceName = sourceLabel,
            isSynced = isSynced,
            lines = parsedLines
        )
    }

    private fun fetchFromNetEase(
        track: ImportedTrack,
        variants: List<Pair<String, String>>
    ): LyricsDocument? {
        for ((artist, title) in variants.take(2)) {
            val searchQ = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" ")
            val doc = runCatching {
                val searchUrl = "https://music.163.com/api/search/get/web".toHttpUrl().newBuilder()
                    .addQueryParameter("s", searchQ)
                    .addQueryParameter("type", "1")
                    .addQueryParameter("offset", "0")
                    .addQueryParameter("limit", "5")
                    .build()
                val req = Request.Builder()
                    .url(searchUrl)
                    .header("User-Agent", YouTubeAudioExtractor.DESKTOP_CHROME_UA)
                    .header("Referer", "https://music.163.com/")
                    .build()
                val songIds = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use emptyList<Long>()
                    val songs = JSONObject(resp.body?.string().orEmpty())
                        .optJSONObject("result")
                        ?.optJSONArray("songs")
                        ?: return@use emptyList()
                    buildList {
                        for (i in 0 until minOf(songs.length(), 4)) {
                            val id = songs.optJSONObject(i)?.optLong("id", 0L) ?: 0L
                            if (id > 0L) add(id)
                        }
                    }
                }
                for (songId in songIds) {
                    val lrcUrl = "https://music.163.com/api/song/lyric".toHttpUrl().newBuilder()
                        .addQueryParameter("id", songId.toString())
                        .addQueryParameter("lv", "1")
                        .addQueryParameter("tv", "1")
                        .build()
                    val lrcReq = Request.Builder()
                        .url(lrcUrl)
                        .header("User-Agent", YouTubeAudioExtractor.DESKTOP_CHROME_UA)
                        .header("Referer", "https://music.163.com/")
                        .build()
                    val parsed = client.newCall(lrcReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        parseNetEaseLyricJson(track, JSONObject(resp.body?.string().orEmpty()))
                    }
                    if (parsed != null) return@runCatching parsed
                }
                null
            }.getOrNull()
            if (doc != null) return doc
        }
        return null
    }

    internal fun parseNetEaseLyricJson(
        track: ImportedTrack,
        json: JSONObject
    ): LyricsDocument? {
        val rawLrc = json.optJSONObject("lrc")?.optString("lyric").orEmpty().trim()
        if (rawLrc.isBlank()) return null
        val synced = parseLrcText(rawLrc, track.durationMs)
        if (synced.isNotEmpty()) {
            return LyricsDocument(
                trackId = track.trackId,
                sourceName = "NetEase",
                isSynced = true,
                lines = synced
            )
        }
        val plain = buildPlainLines(rawLrc, track.durationMs)
        if (plain.isNotEmpty()) {
            return LyricsDocument(
                trackId = track.trackId,
                sourceName = "NetEase",
                isSynced = false,
                lines = plain
            )
        }
        return null
    }

    private fun fetchFromKuGou(
        track: ImportedTrack,
        variants: List<Pair<String, String>>
    ): LyricsDocument? {
        for ((artist, title) in variants.take(2)) {
            val keyword = listOf(artist, title).filter { it.isNotBlank() }.joinToString(" - ")
            if (keyword.isBlank()) continue

            val doc = runCatching {
                val searchUrl = "https://lyrics.kugou.com/search".toHttpUrl().newBuilder()
                    .addQueryParameter("ver", "1")
                    .addQueryParameter("man", "yes")
                    .addQueryParameter("client", "pc")
                    .addQueryParameter("keyword", keyword)
                    .addQueryParameter("duration", track.durationMs.coerceAtLeast(180_000L).toString())
                    .build()
                val req = Request.Builder()
                    .url(searchUrl)
                    .header("User-Agent", YouTubeAudioExtractor.CHROME_UA)
                    .build()
                val candidates = client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    JSONObject(resp.body?.string().orEmpty()).optJSONArray("candidates")
                } ?: return@runCatching null

                for (i in 0 until minOf(candidates.length(), 3)) {
                    val cand = candidates.optJSONObject(i) ?: continue
                    val id = cand.optString("id")
                    val accessKey = cand.optString("accesskey")
                    if (id.isBlank() || accessKey.isBlank()) continue

                    val dlUrl = "https://lyrics.kugou.com/download".toHttpUrl().newBuilder()
                        .addQueryParameter("ver", "1")
                        .addQueryParameter("client", "pc")
                        .addQueryParameter("id", id)
                        .addQueryParameter("accesskey", accessKey)
                        .addQueryParameter("fmt", "lrc")
                        .addQueryParameter("charset", "utf8")
                        .build()
                    val dlReq = Request.Builder()
                        .url(dlUrl)
                        .header("User-Agent", YouTubeAudioExtractor.CHROME_UA)
                        .build()
                    val parsedDoc = client.newCall(dlReq).execute().use { resp ->
                        if (!resp.isSuccessful) return@use null
                        val contentB64 = JSONObject(resp.body?.string().orEmpty()).optString("content")
                        if (contentB64.isBlank()) return@use null
                        val decoded = String(android.util.Base64.decode(contentB64, android.util.Base64.DEFAULT), Charsets.UTF_8)
                        val parsed = parseLrcText(decoded, track.durationMs)
                        if (parsed.isEmpty()) null else LyricsDocument(
                            trackId = track.trackId,
                            sourceName = "KuGou",
                            isSynced = true,
                            lines = parsed
                        )
                    }
                    if (parsedDoc != null) return@runCatching parsedDoc
                }
                null
            }.getOrNull()
            if (doc != null) return doc
        }
        return null
    }

    private fun fetchFromYouTubeCaptions(track: ImportedTrack): LyricsDocument? {
        val videoId = extractYouTubeVideoId(track) ?: return null
        return runCatching {
            val watchReq = Request.Builder()
                .url("https://music.youtube.com/watch?v=$videoId")
                .header("User-Agent", YouTubeAudioExtractor.DESKTOP_CHROME_UA)
                .header("Accept-Language", "en-US,en;q=0.9")
                .header("Cookie", "CONSENT=YES+cb.20210328-17-p0.en+FX+667")
                .build()
            val html = client.newCall(watchReq).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (html.isBlank() || !html.contains("captionTracks")) return@runCatching null
            val idx = html.indexOf("\"captionTracks\":[")
            if (idx < 0) return@runCatching null
            val arrStart = html.indexOf('[', idx)
            val arrEnd = findMatchingBracketEnd(html, arrStart)
            if (arrStart < 0 || arrEnd <= arrStart) return@runCatching null
            val arr = JSONArray(html.substring(arrStart, arrEnd + 1))
            if (arr.length() == 0) return@runCatching null

            // Prefer manual captions (no kind=asr), preferring English if multiple exist
            var bestUrl: String? = null
            var bestRank = Int.MIN_VALUE
            for (i in 0 until arr.length()) {
                val cap = arr.optJSONObject(i) ?: continue
                val baseUrl = cap.optString("baseUrl").replace("\\u0026", "&").trim()
                if (!baseUrl.startsWith("http")) continue
                val lang = cap.optString("languageCode").lowercase()
                val kind = cap.optString("kind").lowercase()
                var rank = 0
                if (kind != "asr") rank += 20
                if (lang.startsWith("en")) rank += 10
                if (rank > bestRank) {
                    bestRank = rank
                    bestUrl = baseUrl
                }
            }
            val captionUrl = bestUrl ?: return@runCatching null
            val json3Url = if (captionUrl.contains("fmt=")) {
                captionUrl.replace(Regex("fmt=[^&]+"), "fmt=json3")
            } else {
                "$captionUrl&fmt=json3"
            }

            val capReq = Request.Builder()
                .url(json3Url)
                .header("User-Agent", YouTubeAudioExtractor.DESKTOP_CHROME_UA)
                .build()
            val body = client.newCall(capReq).execute().use { resp ->
                if (!resp.isSuccessful) "" else resp.body?.string().orEmpty()
            }
            if (body.isBlank()) return@runCatching null
            val lines = parseYouTubeTimedText(body, track.durationMs)
            if (lines.size < 3) return@runCatching null
            LyricsDocument(
                trackId = track.trackId,
                sourceName = "YouTube Captions",
                isSynced = true,
                lines = lines
            )
        }.getOrNull()
    }

    internal fun parseYouTubeTimedText(rawBody: String, fallbackDurationMs: Long = 180_000L): List<SyncedLyricLine> {
        val trimmed = rawBody.trim()
        if (trimmed.startsWith("{")) {
            val events = runCatching { JSONObject(trimmed).optJSONArray("events") }.getOrNull()
                ?: return emptyList()
            val out = mutableListOf<SyncedLyricLine>()
            for (i in 0 until events.length()) {
                val ev = events.optJSONObject(i) ?: continue
                val startMs = ev.optLong("tStartMs", -1L)
                if (startMs < 0L) continue
                val durMs = ev.optLong("dDurationMs", 3000L).coerceAtLeast(800L)
                val segs = ev.optJSONArray("segs") ?: continue
                val textBuilder = StringBuilder()
                for (s in 0 until segs.length()) {
                    textBuilder.append(segs.optJSONObject(s)?.optString("utf8").orEmpty())
                }
                val clean = textBuilder.toString()
                    .replace('\n', ' ')
                    .replace(MULTI_SPACE_REGEX, " ")
                    .trim()
                if (clean.isBlank() || isNonLyricCaptionNoise(clean)) continue
                val endMs = (startMs + durMs).coerceAtLeast(startMs + 800L)
                out.add(
                    SyncedLyricLine(
                        startMs = startMs,
                        endMs = endMs,
                        text = clean,
                        words = buildWordTimings(clean, startMs, endMs)
                    )
                )
            }
            return out
        }
        return emptyList()
    }

    private fun isNonLyricCaptionNoise(text: String): Boolean {
        val t = text.trim()
        return t == "♪" || t == "♫" || t.equals("[Music]", ignoreCase = true) ||
            t.equals("[Applause]", ignoreCase = true) || t.equals("(Music)", ignoreCase = true)
    }

    private fun fetchFromLyricsOvh(
        track: ImportedTrack,
        variants: List<Pair<String, String>>
    ): LyricsDocument? {
        for ((artist, title) in variants) {
            if (artist.isBlank() || title.isBlank()) continue
            val doc = runCatching {
                val encodedArtist = Uri.encode(artist)
                val encodedTitle = Uri.encode(title)
                val url = "https://api.lyrics.ovh/v1/$encodedArtist/$encodedTitle"
                val req = Request.Builder()
                    .url(url)
                    .header("User-Agent", "Sonora/1.0")
                    .header("Accept", "application/json")
                    .build()
                client.newCall(req).execute().use { resp ->
                    if (!resp.isSuccessful) return@use null
                    val rawLyrics = JSONObject(resp.body?.string().orEmpty())
                        .optString("lyrics")
                        .trim()
                    if (rawLyrics.isBlank() || rawLyrics.equals("null", true)) return@use null
                    // Trim "Paroles de la chanson ... par ..." header returned on some Lyrics.ovh tracks
                    val cleanedBody = rawLyrics
                        .lineSequence()
                        .dropWhile { it.startsWith("Paroles de la chanson", ignoreCase = true) }
                        .joinToString("\n")
                    val lines = buildPlainLines(cleanedBody, track.durationMs)
                    if (lines.isEmpty()) null else LyricsDocument(
                        trackId = track.trackId,
                        sourceName = "Lyrics.ovh",
                        isSynced = false,
                        lines = lines
                    )
                }
            }.getOrNull()
            if (doc != null) return doc
        }
        return null
    }

    private fun extractYouTubeVideoId(track: ImportedTrack): String? {
        if (track.trackId.startsWith("yt_")) {
            val raw = track.trackId.removePrefix("yt_").trim()
            if (raw.matches(YT_ID_REGEX)) return raw
        }
        val ext = track.externalUrl
        if (ext.contains("youtube.com") || ext.contains("youtu.be")) {
            Regex("""(?:v=|youtu\.be/)([a-zA-Z0-9_-]{11})""").find(ext)?.groupValues?.getOrNull(1)?.let {
                return it
            }
        }
        return null
    }

    private fun findMatchingBracketEnd(source: String, startIndex: Int): Int {
        if (startIndex < 0 || startIndex >= source.length || source[startIndex] != '[') return -1
        var depth = 0
        var inString = false
        var escaped = false
        for (i in startIndex until source.length) {
            val ch = source[i]
            if (escaped) {
                escaped = false
                continue
            }
            if (ch == '\\' && inString) {
                escaped = true
                continue
            }
            if (ch == '"') {
                inString = !inString
                continue
            }
            if (!inString) {
                if (ch == '[') depth++
                else if (ch == ']') {
                    depth--
                    if (depth == 0) return i
                }
            }
        }
        return -1
    }

    private fun findLocalLrcLyrics(
        context: Context,
        track: ImportedTrack,
        treeUri: Uri
    ): LyricsDocument? {
        return runCatching {
            val treeId = DocumentsContract.getTreeDocumentId(treeUri)
            val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, treeId)
            val projection = arrayOf(
                DocumentsContract.Document.COLUMN_DOCUMENT_ID,
                DocumentsContract.Document.COLUMN_DISPLAY_NAME,
                DocumentsContract.Document.COLUMN_MIME_TYPE
            )
            val normalizedTarget = normalizeName(cleanSearchTitle(track.title))
            val normalizedFull = normalizeName(track.title)
            var matchedDocId: String? = null

            context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
                val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
                val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
                val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

                while (cursor.moveToNext()) {
                    val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""
                    if (mime == DocumentsContract.Document.MIME_TYPE_DIR) continue
                    val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else continue
                    if (!name.endsWith(".lrc", ignoreCase = true) && !name.endsWith(".txt", ignoreCase = true)) {
                        continue
                    }
                    val stem = normalizeName(name.substringBeforeLast('.'))
                    if (stem == normalizedTarget || stem == normalizedFull ||
                        (normalizedTarget.length >= 4 && stem.contains(normalizedTarget))
                    ) {
                        matchedDocId = cursor.getString(idCol)
                        break
                    }
                }
            }

            val docId = matchedDocId ?: return@runCatching null
            val fileUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
            val text = context.contentResolver.openInputStream(fileUri)?.bufferedReader()?.use { it.readText() }
                ?: return@runCatching null
            val lines = parseLrcText(text, track.durationMs)
            if (lines.isNotEmpty()) {
                return@runCatching LyricsDocument(
                    trackId = track.trackId,
                    sourceName = "Local .lrc File",
                    isSynced = true,
                    lines = lines
                )
            }
            val plain = buildPlainLines(text, track.durationMs)
            if (plain.isEmpty()) return@runCatching null
            LyricsDocument(
                trackId = track.trackId,
                sourceName = "Local Lyrics File",
                isSynced = false,
                lines = plain
            )
        }.getOrNull()
    }

    internal fun parseLrcText(raw: String, fallbackDurationMs: Long = 180_000L): List<SyncedLyricLine> {
        val rawEntries = mutableListOf<Pair<Long, String>>()
        for (line in raw.lineSequence()) {
            val timestamps = LRC_TIME_REGEX.findAll(line).toList()
            if (timestamps.isEmpty()) continue
            val content = line.replace(LRC_TIME_REGEX, "").trim()
            if (content.isBlank()) continue
            for (match in timestamps) {
                val mins = match.groupValues[1].toLongOrNull() ?: 0L
                val secs = match.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = match.groupValues[3]
                val ms = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val timeMs = mins * 60_000L + secs * 1000L + ms
                rawEntries.add(timeMs to content)
            }
        }
        val sorted = rawEntries.sortedBy { it.first }
        if (sorted.isEmpty()) return emptyList()

        return sorted.mapIndexed { idx, (startMs, lineBody) ->
            val endMs = if (idx < sorted.lastIndex) {
                sorted[idx + 1].first.coerceAtLeast(startMs + 800L)
            } else {
                maxOf(fallbackDurationMs, startMs + 4000L)
            }
            val cleanedText = lineBody.replace(ENHANCED_WORD_TIME_REGEX, "").replace(MULTI_SPACE_REGEX, " ").trim()
            val words = buildWordTimings(lineBody, startMs, endMs)
            SyncedLyricLine(
                startMs = startMs,
                endMs = endMs,
                text = cleanedText,
                words = words
            )
        }
    }

    internal fun buildPlainLines(plainText: String, durationMs: Long): List<SyncedLyricLine> {
        val rows = plainText.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.toList()
        if (rows.isEmpty()) return emptyList()
        val total = durationMs.coerceAtLeast(rows.size * 3000L)
        val slice = (total / rows.size).coerceAtLeast(1500L)
        return rows.mapIndexed { idx, row ->
            val start = idx * slice
            val end = start + slice
            SyncedLyricLine(
                startMs = start,
                endMs = end,
                text = row,
                words = buildWordTimings(row, start, end)
            )
        }
    }

    private fun buildWordTimings(lineBody: String, startMs: Long, endMs: Long): List<TimedWord> {
        val enhancedMatches = ENHANCED_WORD_TIME_REGEX.findAll(lineBody).toList()
        if (enhancedMatches.isNotEmpty()) {
            val out = mutableListOf<TimedWord>()
            for (i in enhancedMatches.indices) {
                val m = enhancedMatches[i]
                val mins = m.groupValues[1].toLongOrNull() ?: 0L
                val secs = m.groupValues[2].toLongOrNull() ?: 0L
                val fracRaw = m.groupValues[3]
                val fracMs = when (fracRaw.length) {
                    0 -> 0L
                    1 -> (fracRaw.toLongOrNull() ?: 0L) * 100L
                    2 -> (fracRaw.toLongOrNull() ?: 0L) * 10L
                    else -> fracRaw.take(3).toLongOrNull() ?: 0L
                }
                val wStart = mins * 60_000L + secs * 1000L + fracMs
                val textStart = m.range.last + 1
                val textEnd = if (i < enhancedMatches.lastIndex) enhancedMatches[i + 1].range.first else lineBody.length
                val wordText = lineBody.substring(textStart, textEnd).trim()
                if (wordText.isNotEmpty()) {
                    val wEnd = if (i < enhancedMatches.lastIndex) {
                        val nm = enhancedMatches[i + 1]
                        val nMins = nm.groupValues[1].toLongOrNull() ?: 0L
                        val nSecs = nm.groupValues[2].toLongOrNull() ?: 0L
                        (nMins * 60_000L + nSecs * 1000L).coerceAtLeast(wStart + 180L)
                    } else {
                        endMs.coerceAtLeast(wStart + 250L)
                    }
                    out.add(TimedWord(wordText, wStart, wEnd))
                }
            }
            if (out.isNotEmpty()) return out
        }

        val tokens = lineBody.split(MULTI_SPACE_REGEX).filter { it.isNotBlank() }
        if (tokens.isEmpty()) return emptyList()
        val span = (endMs - startMs).coerceAtLeast(tokens.size * 150L)
        val totalChars = tokens.sumOf { it.length }.coerceAtLeast(1)
        var cursor = startMs
        return tokens.mapIndexed { idx, token ->
            val share = ((span * token.length) / totalChars).coerceAtLeast(120L)
            val wEnd = if (idx == tokens.lastIndex) endMs else (cursor + share).coerceAtMost(endMs)
            val word = TimedWord(text = token, startMs = cursor, endMs = wEnd)
            cursor = wEnd
            word
        }
    }

    private fun isGenericChannelName(artist: String): Boolean {
        val lower = artist.lowercase().trim()
        return lower.isBlank() ||
            lower == "youtube artist" ||
            lower == "audius artist" ||
            lower == "soundcloud artist" ||
            lower.contains("records") ||
            lower.contains("t-series") ||
            lower.contains("sonymusic") ||
            lower.contains("worldwide")
    }

    private fun cleanSearchTitle(title: String): String =
        title.replace(BRACKET_NOISE_REGEX, " ")
            .replace(VIDEO_NOISE_REGEX, " ")
            .substringBefore('|')
            .substringBefore("//")
            .replace(FEAT_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim(' ', '-', '–', '—', '|')

    private fun cleanSearchArtist(artist: String): String =
        artist.replace(ARTIST_NOISE_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()

    private fun normalizeName(input: String): String =
        input.lowercase().replace(Regex("[^a-z0-9]"), "")

    companion object {
        private const val MISS_CACHE_TTL_MS = 120_000L
        private val YT_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
        private val DASH_SPLIT_REGEX = Regex("\\s+[-–—]\\s+")
        private val LRC_TIME_REGEX = Regex("""\[(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?]""")
        private val ENHANCED_WORD_TIME_REGEX = Regex("""<(\d{1,3}):(\d{2})(?:[.:](\d{1,3}))?>""")
        private val BRACKET_NOISE_REGEX = Regex("\\[[^\\]]*]|\\([^)]*\\)")
        private val VIDEO_NOISE_REGEX = Regex(
            "(?i)\\b(official|music|video|audio|song|lyrics?|lyric|hd|4k|uhd|remaster(ed)?|visualizer|live|mv|hq)\\b"
        )
        private val ARTIST_NOISE_REGEX = Regex("(?i)(vevo|-?\\s*topic|official|charts)$")
        private val FEAT_REGEX = Regex("(?i)\\b(ft\\.?|feat\\.?|featuring)\\b.*$")
        private val MULTI_SPACE_REGEX = Regex("\\s+")
    }
}
