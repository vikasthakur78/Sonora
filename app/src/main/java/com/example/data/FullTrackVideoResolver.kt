package com.example.data

import com.example.model.ImportedTrack
import okhttp3.OkHttpClient
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.TimeUnit

class FullTrackVideoResolver(
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(3500, TimeUnit.MILLISECONDS)
        .readTimeout(4500, TimeUnit.MILLISECONDS)
        .callTimeout(5000, TimeUnit.MILLISECONDS)
        .followRedirects(true)
        .build(),
    private val queryHelper: AudioStreamResolver = AudioStreamResolver(client),
    private val youTubeApiService: YouTubeApiService = YouTubeApiService(client = client)
) {
    private val candidateCache = ConcurrentHashMap<String, List<String>>()
    private val videoCandidateCache = ConcurrentHashMap<String, List<String>>()

    fun extractDirectIdSync(track: ImportedTrack): String? {
        if (track.sourcePlatform != "YOUTUBE") return null
        return extractYouTubeId(track.externalUrl, track.trackId)
    }

    suspend fun resolveCandidates(
        track: ImportedTrack,
        allowAlternateSongs: Boolean = true
    ): List<String> = kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
        val cacheKey = "${track.trackId}|$allowAlternateSongs"
        candidateCache[cacheKey]?.let { return@withContext it }

        val candidates = linkedSetOf<String>()
        if (track.sourcePlatform == "YOUTUBE") {
            val directId = extractYouTubeId(track.externalUrl, track.trackId)
            if (directId != null) {
                candidates.add(directId)
            }
        }

        if (allowAlternateSongs) {
            val queries = queryHelper.buildSearchQueries(track.title, track.artist)
            val baseQuery = queries.firstOrNull() ?: "${track.artist} ${track.title}".trim()
            val ytmSongs = runCatching {
                youTubeApiService.searchYouTubeMusicSongs(baseQuery, maxResults = 6)
            }.getOrDefault(emptyList())
            filterAndRankExactMatches(ytmSongs, track)
                .mapNotNull { extractYouTubeId(it.externalUrl, it.trackId) }
                .forEach { candidates.add(it) }
        }

        val result = candidates.toList()
        if (result.isNotEmpty()) {
            candidateCache[cacheKey] = result
        }
        result
    }

    suspend fun resolveMusicVideoCandidates(track: ImportedTrack): List<String> =
        kotlinx.coroutines.withContext(kotlinx.coroutines.Dispatchers.IO) {
            videoCandidateCache[track.trackId]?.let { return@withContext it }
            val queries = queryHelper.buildSearchQueries(track.title, track.artist)
            val baseQuery = queries.firstOrNull() ?: "${track.artist} ${track.title}".trim()
            val videoResults = runCatching {
                youTubeApiService.searchYouTubeMusicVideos(baseQuery, maxResults = 6)
            }.getOrDefault(emptyList())

            val matched = filterAndRankExactMatches(videoResults, track)
                .mapNotNull { extractYouTubeId(it.externalUrl, it.trackId) }
                .distinct()
            if (matched.isNotEmpty()) {
                videoCandidateCache[track.trackId] = matched
            }
            matched
        }

    internal fun filterAndRankExactMatches(
        candidates: List<ImportedTrack>,
        target: ImportedTrack
    ): List<ImportedTrack> {
        val targetTitleTokens = tokenize(target.title.replace(BRACKET_NOISE_REGEX, " "))
        val targetArtistTokens = tokenize(target.artist.replace(ARTIST_NOISE_REGEX, ""))
            .filterNot { it in GENERIC_ARTIST_TOKENS }
            .toSet()
        val targetLower = target.title.lowercase()

        return candidates.mapNotNull { cand ->
            val candLower = cand.title.lowercase()
            if (VARIANT_NOISE_WORDS.any { w -> candLower.contains(w) && !targetLower.contains(w) }) {
                return@mapNotNull null
            }
            val candTitleTokens = tokenize(cand.title.replace(BRACKET_NOISE_REGEX, " "))
            val candAllTokens = tokenize("${cand.title} ${cand.artist}")
            if (targetTitleTokens.isEmpty() || candTitleTokens.isEmpty()) return@mapNotNull null

            val titleHits = targetTitleTokens.count { it in candAllTokens }
            val titleCoverage = (titleHits * 100) / targetTitleTokens.size
            if (titleCoverage < 75) return@mapNotNull null

            val artistMatch = targetArtistTokens.isEmpty() ||
                targetArtistTokens.any { it in candAllTokens }
            if (!artistMatch && titleCoverage < 100) return@mapNotNull null

            var score = titleCoverage + if (artistMatch) 35 else 0
            if (target.durationMs > 0L && cand.durationMs > 0L) {
                val diffSec = kotlin.math.abs(target.durationMs - cand.durationMs) / 1000L
                score += when {
                    diffSec <= 8L -> 30
                    diffSec <= 25L -> 15
                    diffSec > 120L -> -40
                    else -> 0
                }
            }
            if (score >= 85) cand to score else null
        }
            .sortedByDescending { it.second }
            .map { it.first }
    }

    private fun tokenize(text: String): Set<String> = text.lowercase()
        .replace(Regex("[^a-z0-9\\s]"), " ")
        .split(MULTI_SPACE_REGEX)
        .filter { it.length >= 2 && it !in STOP_WORDS }
        .toSet()

    internal fun extractYouTubeId(externalUrl: String, trackId: String): String? {
        val fromUrl = externalUrl.substringAfter("v=", "").substringBefore("&")
        val raw = fromUrl.ifBlank { trackId.removePrefix("yt_") }
        return raw.takeIf { it.matches(YOUTUBE_ID_REGEX) }
    }

    private companion object {
        val YOUTUBE_ID_REGEX = Regex("^[a-zA-Z0-9_-]{11}$")
        val BRACKET_NOISE_REGEX = Regex("\\[[^\\]]*]|\\([^)]*\\)")
        val ARTIST_NOISE_REGEX = Regex("(?i)(vevo|-?\\s*topic|official)$")
        val MULTI_SPACE_REGEX = Regex("\\s+")
        val STOP_WORDS = setOf("the", "and", "ft", "feat", "with", "for", "official", "song", "audio", "video", "music")
        val GENERIC_ARTIST_TOKENS = setOf("youtube", "spotify", "artist", "unknown")
        val VARIANT_NOISE_WORDS = listOf(
            "remix", "slowed", "reverb", "nightcore", "8d", "cover",
            "karaoke", "instrumental", "sped up", "mashup", "parody", "snippet", "teaser"
        )
    }
}
