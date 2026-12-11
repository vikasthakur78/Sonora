package com.example.data

import android.content.Context
import com.example.model.FetchedExternalPlaylist
import com.example.model.ImportedTrack
import com.example.model.LikedTrack
import com.example.model.SyncedPlaylist
import java.io.File
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject

data class ListeningEvent(
    val trackId: String,
    val title: String,
    val artist: String,
    val album: String = "",
    val artworkUrl: String = "",
    val externalUrl: String = "",
    val durationMs: Long = 180_000L,
    val playedAtMs: Long = System.currentTimeMillis(),
    val genre: String = "",
    val sourcePlatform: String = "YOUTUBE"
) {
    fun toImportedTrack(): ImportedTrack = ImportedTrack(
        trackId = trackId,
        title = title,
        artist = artist,
        album = album,
        artworkUrl = artworkUrl,
        externalUrl = externalUrl,
        durationMs = durationMs,
        sourcePlatform = sourcePlatform
    )
}

data class TopArtistStat(
    val artist: String,
    val artworkUrl: String,
    val playCount: Int,
    val totalDurationMs: Long,
    val favoriteTrackTitle: String
)

data class TopSongStat(
    val trackId: String,
    val title: String,
    val artist: String,
    val artworkUrl: String,
    val playCount: Int,
    val sampleTrack: ImportedTrack
)

data class MixSlice(
    val label: String,
    val count: Int,
    val fraction: Float
)

data class ProfileAnalyticsSnapshot(
    val totalPlays: Int = 0,
    val totalDurationMs: Long = 0L,
    val uniqueArtistsCount: Int = 0,
    val dayStreak: Int = 0,
    val onRepeatPercent: Int = 0,
    val loyaltyPercent: Int = 0,
    val afterDarkPercent: Int = 0,
    val discoveryPercent: Int = 0,
    val last30DaysBars: List<Float> = List(30) { 0f },
    val cumulativeGrowthCurve: List<Float> = List(12) { 0f },
    val hourlyDistribution: List<Int> = List(24) { 0 },
    val weekdayDistribution: List<Int> = List(7) { 0 }, // 0=Mon .. 6=Sun
    val peakHour: Int = 20,
    val peakHourLabel: String = "8 PM",
    val listenerPersonaTag: String = "NIGHT OWL",
    val listeningSinceLabel: String = "Today",
    val topArtist: TopArtistStat? = null,
    val topSongs: List<TopSongStat> = emptyList(),
    val genreMix: List<MixSlice> = emptyList(),
    val songTypeMix: List<MixSlice> = emptyList(),
    val averageDurationMs: Long = 0L,
    val collaborationPercent: Int = 0,
    val explicitPercent: Int = 0
) {
    val totalHoursFormatted: String
        get() {
            val hours = totalDurationMs / 3_600_000.0
            return if (hours >= 10.0) String.format(Locale.US, "%.0fh", hours)
            else if (hours >= 1.0) String.format(Locale.US, "%.1fh", hours)
            else "${(totalDurationMs / 60_000L).coerceAtLeast(0L)}m"
        }
}

class ListeningHistoryRepository(context: Context) {
    private val historyFile = File(context.applicationContext.filesDir, HISTORY_FILENAME)
    private val _events = MutableStateFlow(readHistoryFromDisk())
    val events: StateFlow<List<ListeningEvent>> = _events.asStateFlow()

    suspend fun recordPlay(
        track: ImportedTrack,
        genreHint: String = "",
        playedAtMs: Long = System.currentTimeMillis()
    ) = withContext(Dispatchers.IO) {
        val current = _events.value
        val latest = current.firstOrNull()
        if (latest != null && latest.trackId == track.trackId &&
            (playedAtMs - latest.playedAtMs) in 0L..20_000L
        ) {
            return@withContext
        }
        val cleanGenre = genreHint.trim().takeIf { it.isNotBlank() && !it.equals("Trending", ignoreCase = true) }
            ?: inferGenre(track)
        val event = ListeningEvent(
            trackId = track.trackId,
            title = track.title.ifBlank { "Untitled Track" },
            artist = track.artist.ifBlank { "Unknown Artist" },
            album = track.album,
            artworkUrl = track.artworkUrl,
            externalUrl = track.externalUrl,
            durationMs = track.durationMs.takeIf { it > 0L } ?: 180_000L,
            playedAtMs = playedAtMs,
            genre = cleanGenre,
            sourcePlatform = track.sourcePlatform
        )
        val updated = (listOf(event) + current).take(MAX_EVENTS)
        writeHistoryToDisk(updated)
        _events.value = updated
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        if (historyFile.exists()) {
            historyFile.delete()
        }
        _events.value = emptyList()
    }

    private fun readHistoryFromDisk(): List<ListeningEvent> {
        if (!historyFile.exists()) return emptyList()
        return runCatching {
            val raw = historyFile.readText()
            if (raw.isBlank()) return emptyList()
            val arr = JSONArray(raw)
            buildList(arr.length()) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    val trackId = obj.optString("trackId")
                    val title = obj.optString("title")
                    if (trackId.isBlank() || title.isBlank()) continue
                    add(
                        ListeningEvent(
                            trackId = trackId,
                            title = title,
                            artist = obj.optString("artist", "Unknown Artist"),
                            album = obj.optString("album", ""),
                            artworkUrl = obj.optString("artworkUrl", ""),
                            externalUrl = obj.optString("externalUrl", ""),
                            durationMs = obj.optLong("durationMs", 180_000L),
                            playedAtMs = obj.optLong("playedAtMs", System.currentTimeMillis()),
                            genre = obj.optString("genre", "Indie"),
                            sourcePlatform = obj.optString("sourcePlatform", "YOUTUBE")
                        )
                    )
                }
            }
        }.getOrDefault(emptyList())
    }

    private fun writeHistoryToDisk(events: List<ListeningEvent>) {
        runCatching {
            val arr = JSONArray()
            events.forEach { e ->
                arr.put(
                    JSONObject().apply {
                        put("trackId", e.trackId)
                        put("title", e.title)
                        put("artist", e.artist)
                        put("album", e.album)
                        put("artworkUrl", e.artworkUrl)
                        put("externalUrl", e.externalUrl)
                        put("durationMs", e.durationMs)
                        put("playedAtMs", e.playedAtMs)
                        put("genre", e.genre)
                        put("sourcePlatform", e.sourcePlatform)
                    }
                )
            }
            historyFile.writeText(arr.toString())
        }
    }

    companion object {
        private const val HISTORY_FILENAME = "sonora_listening_history.json"
        private const val MAX_EVENTS = 1200

        fun inferGenre(track: ImportedTrack): String {
            val haystack = "${track.title} ${track.album} ${track.artist}".lowercase(Locale.US)
            return when {
                haystack.contains("lofi") || haystack.contains("lo-fi") || haystack.contains("chill") -> "Lo-Fi"
                haystack.contains("remix") || haystack.contains("club") || haystack.contains("edm") || haystack.contains("synth") -> "Electronic"
                haystack.contains("acoustic") || haystack.contains("unplugged") -> "Acoustic"
                haystack.contains("hip") || haystack.contains("rap") -> "Hip-Hop"
                haystack.contains("rock") -> "Rock"
                haystack.contains("ambient") -> "Ambient"
                else -> "Pop & Indie"
            }
        }

        fun computeAnalytics(
            history: List<ListeningEvent>,
            nowMs: Long = System.currentTimeMillis()
        ): ProfileAnalyticsSnapshot {
            if (history.isEmpty()) {
                return ProfileAnalyticsSnapshot()
            }

            val totalPlays = history.size
            val totalDurationMs = history.sumOf { it.durationMs.coerceAtLeast(30_000L) }
            val avgDurationMs = totalDurationMs / totalPlays

            val artistGroups = history.groupBy { it.artist.trim().ifBlank { "Unknown Artist" } }
            val uniqueArtists = artistGroups.size
            val topArtistEntry = artistGroups.maxByOrNull { it.value.size }
            val topArtist = topArtistEntry?.let { (artist, list) ->
                val favSong = list.groupBy { it.title }.maxByOrNull { it.value.size }?.key ?: list.first().title
                TopArtistStat(
                    artist = artist,
                    artworkUrl = list.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl ?: "",
                    playCount = list.size,
                    totalDurationMs = list.sumOf { it.durationMs },
                    favoriteTrackTitle = favSong
                )
            }

            val trackGroups = history.groupBy { it.trackId }
            val topSongs = trackGroups.entries
                .sortedByDescending { it.value.size }
                .take(8)
                .map { (trackId, list) ->
                    val first = list.first()
                    TopSongStat(
                        trackId = trackId,
                        title = first.title,
                        artist = first.artist,
                        artworkUrl = list.firstOrNull { it.artworkUrl.isNotBlank() }?.artworkUrl ?: "",
                        playCount = list.size,
                        sampleTrack = first.toImportedTrack()
                    )
                }

            val maxTrackPlays = trackGroups.values.maxOfOrNull { it.size } ?: 0
            val repeatedTracksCount = trackGroups.values.count { it.size >= 2 }
            val onRepeatPct = if (trackGroups.isNotEmpty()) {
                ((repeatedTracksCount.toFloat() / trackGroups.size.toFloat()) * 100f)
                    .roundToInt()
                    .coerceIn(if (maxTrackPlays > 1) 18 else 0, 100)
            } else 0
            val loyaltyPct = topArtist?.let {
                ((it.playCount.toFloat() / totalPlays.toFloat()) * 100f).roundToInt().coerceIn(0, 100)
            } ?: 0
            val discoveryPct = ((trackGroups.size.toFloat() / totalPlays.toFloat()) * 100f)
                .roundToInt()
                .coerceIn(0, 100)

            val hourly = IntArray(24)
            val weekdays = IntArray(7)
            var afterDarkPlays = 0
            val activeDayKeys = hashSetOf<Int>()

            val cal = Calendar.getInstance()
            history.forEach { event ->
                cal.timeInMillis = event.playedAtMs
                val hour = cal.get(Calendar.HOUR_OF_DAY).coerceIn(0, 23)
                hourly[hour]++
                if (hour >= 19 || hour < 5) {
                    afterDarkPlays++
                }
                val dow = when (cal.get(Calendar.DAY_OF_WEEK)) {
                    Calendar.MONDAY -> 0
                    Calendar.TUESDAY -> 1
                    Calendar.WEDNESDAY -> 2
                    Calendar.THURSDAY -> 3
                    Calendar.FRIDAY -> 4
                    Calendar.SATURDAY -> 5
                    else -> 6
                }
                weekdays[dow]++
                val dayKey = cal.get(Calendar.YEAR) * 400 + cal.get(Calendar.DAY_OF_YEAR)
                activeDayKeys.add(dayKey)
            }

            val afterDarkPct = ((afterDarkPlays.toFloat() / totalPlays.toFloat()) * 100f)
                .roundToInt()
                .coerceIn(0, 100)
            val peakHour = hourly.indices.maxByOrNull { hourly[it] } ?: 20
            val peakHourLabel = formatHourLabel(peakHour)

            val personaTag = when {
                afterDarkPct >= 55 -> "NIGHT OWL"
                peakHour in 5..11 -> "EARLY RISER"
                loyaltyPct >= 45 -> "DEVOTED FAN"
                discoveryPct >= 75 -> "EXPLORER"
                else -> "DAYTIME LISTENER"
            }

            // Compute consecutive day streak ending today or yesterday
            cal.timeInMillis = nowMs
            var dayStreak = 0
            for (offset in 0..365) {
                cal.timeInMillis = nowMs - offset * 86_400_000L
                val key = cal.get(Calendar.YEAR) * 400 + cal.get(Calendar.DAY_OF_YEAR)
                if (activeDayKeys.contains(key)) {
                    dayStreak++
                } else if (offset > 0) {
                    break
                }
            }
            if (dayStreak == 0 && activeDayKeys.isNotEmpty()) dayStreak = 1

            // 30-day activity bars
            val dayCounts = IntArray(30)
            history.forEach { event ->
                val daysAgo = ((nowMs - event.playedAtMs) / 86_400_000L).toInt()
                if (daysAgo in 0..29) {
                    dayCounts[29 - daysAgo]++
                }
            }
            val maxDayCount = dayCounts.maxOrNull()?.coerceAtLeast(1) ?: 1
            val last30Bars = dayCounts.map { it.toFloat() / maxDayCount.toFloat() }

            // Smooth cumulative duration curve (12 chronological buckets)
            val ordered = history.sortedBy { it.playedAtMs }
            val growthCurve = List(12) { idx ->
                val sliceEnd = (((idx + 1) / 12f) * ordered.size).roundToInt().coerceIn(1, ordered.size)
                val sum = ordered.take(sliceEnd).sumOf { it.durationMs }
                (sum.toFloat() / totalDurationMs.coerceAtLeast(1L).toFloat()).coerceIn(0f, 1f)
            }

            // Genre breakdown
            val genreCounts = history
                .groupBy { it.genre.ifBlank { "Pop & Indie" } }
                .entries
                .sortedByDescending { it.value.size }
                .take(4)
            val genreMix = genreCounts.map { (genre, list) ->
                MixSlice(
                    label = genre.uppercase(Locale.US),
                    count = list.size,
                    fraction = (list.size.toFloat() / totalPlays.toFloat()).coerceIn(0f, 1f)
                )
            }

            // Song type mix
            var studioCount = 0
            var remixCount = 0
            var liveCount = 0
            var lofiCount = 0
            var collabCount = 0
            var explicitCount = 0

            history.forEach { event ->
                val lowerTitle = event.title.lowercase(Locale.US)
                val lowerArtist = event.artist.lowercase(Locale.US)
                when {
                    lowerTitle.contains("remix") || lowerTitle.contains("mix") -> remixCount++
                    lowerTitle.contains("live") || lowerTitle.contains("session") -> liveCount++
                    lowerTitle.contains("slowed") || lowerTitle.contains("reverb") || lowerTitle.contains("lofi") -> lofiCount++
                    else -> studioCount++
                }
                if (lowerTitle.contains("feat") || lowerTitle.contains("ft.") || lowerArtist.contains(",") || lowerArtist.contains("&")) {
                    collabCount++
                }
                if (lowerTitle.contains("explicit")) {
                    explicitCount++
                }
            }

            val songTypes = listOf(
                MixSlice("STUDIO ORIGINALS", studioCount, studioCount.toFloat() / totalPlays),
                MixSlice("REMIXES", remixCount, remixCount.toFloat() / totalPlays),
                MixSlice("LIVE", liveCount, liveCount.toFloat() / totalPlays),
                MixSlice("SLOWED & LO-FI", lofiCount, lofiCount.toFloat() / totalPlays)
            )

            val oldestMs = ordered.first().playedAtMs
            val sinceFormat = SimpleDateFormat("MMM yyyy", Locale.US)

            return ProfileAnalyticsSnapshot(
                totalPlays = totalPlays,
                totalDurationMs = totalDurationMs,
                uniqueArtistsCount = uniqueArtists,
                dayStreak = dayStreak,
                onRepeatPercent = onRepeatPct,
                loyaltyPercent = loyaltyPct,
                afterDarkPercent = afterDarkPct,
                discoveryPercent = discoveryPct,
                last30DaysBars = last30Bars,
                cumulativeGrowthCurve = growthCurve,
                hourlyDistribution = hourly.toList(),
                weekdayDistribution = weekdays.toList(),
                peakHour = peakHour,
                peakHourLabel = peakHourLabel,
                listenerPersonaTag = personaTag,
                listeningSinceLabel = sinceFormat.format(Date(oldestMs)),
                topArtist = topArtist,
                topSongs = topSongs,
                genreMix = genreMix,
                songTypeMix = songTypes,
                averageDurationMs = avgDurationMs,
                collaborationPercent = ((collabCount.toFloat() / totalPlays) * 100f).roundToInt(),
                explicitPercent = ((explicitCount.toFloat() / totalPlays) * 100f).roundToInt()
            )
        }

        fun formatHourLabel(hour24: Int): String = when (hour24 % 24) {
            0 -> "MIDNIGHT"
            12 -> "NOON"
            in 1..11 -> "$hour24 AM"
            else -> "${hour24 - 12} PM"
        }

        fun buildPlaylistExportJson(
            playlists: List<SyncedPlaylist>,
            likedTracks: List<LikedTrack>,
            importedTracksMap: Map<String, ImportedTrack>
        ): String {
            val root = JSONObject()
            root.put("app", "Sonora")
            root.put("version", 1)
            root.put("exportedAtMs", System.currentTimeMillis())

            val playlistsArr = JSONArray()
            playlists.forEach { playlist ->
                val tracksArr = JSONArray()
                playlist.trackIds.forEach { id ->
                    val t = importedTracksMap[id] ?: return@forEach
                    tracksArr.put(trackToJson(t))
                }
                playlistsArr.put(
                    JSONObject().apply {
                        put("title", playlist.title)
                        put("description", playlist.description)
                        put("sourcePlatform", playlist.sourcePlatform)
                        put("sourceUrl", playlist.sourceUrl)
                        put("artworkUrl", playlist.artworkUrl ?: "")
                        put("tracks", tracksArr)
                    }
                )
            }
            root.put("playlists", playlistsArr)

            val likedArr = JSONArray()
            likedTracks.forEach { liked ->
                val resolved = importedTracksMap[liked.trackId] ?: liked.toImportedTrack()
                likedArr.put(trackToJson(resolved))
            }
            root.put("likedTracks", likedArr)
            return root.toString(2)
        }

        fun parseImportedPlaylistJson(rawJson: String): List<FetchedExternalPlaylist> {
            val root = JSONObject(rawJson)
            val playlistsArr = root.optJSONArray("playlists") ?: return emptyList()
            val results = mutableListOf<FetchedExternalPlaylist>()
            for (i in 0 until playlistsArr.length()) {
                val pObj = playlistsArr.optJSONObject(i) ?: continue
                val title = pObj.optString("title").ifBlank { "Imported Playlist" }
                val tracksArr = pObj.optJSONArray("tracks") ?: JSONArray()
                val tracks = buildList(tracksArr.length()) {
                    for (j in 0 until tracksArr.length()) {
                        val tObj = tracksArr.optJSONObject(j) ?: continue
                        val id = tObj.optString("trackId")
                        val tTitle = tObj.optString("title")
                        if (id.isBlank() || tTitle.isBlank()) continue
                        add(
                            ImportedTrack(
                                trackId = id,
                                title = tTitle,
                                artist = tObj.optString("artist", "Unknown Artist"),
                                album = tObj.optString("album", ""),
                                artworkUrl = tObj.optString("artworkUrl", ""),
                                externalUrl = tObj.optString("externalUrl", ""),
                                durationMs = tObj.optLong("durationMs", 180_000L),
                                sourcePlatform = tObj.optString("sourcePlatform", "SONORA")
                            )
                        )
                    }
                }
                results.add(
                    FetchedExternalPlaylist(
                        title = title,
                        description = pObj.optString("description", ""),
                        platform = pObj.optString("sourcePlatform", "SONORA"),
                        sourceUrl = pObj.optString("sourceUrl", ""),
                        artworkUrl = pObj.optString("artworkUrl", "").takeIf { it.isNotBlank() },
                        tracks = tracks
                    )
                )
            }
            return results
        }

        private fun trackToJson(track: ImportedTrack): JSONObject = JSONObject().apply {
            put("trackId", track.trackId)
            put("title", track.title)
            put("artist", track.artist)
            put("album", track.album)
            put("artworkUrl", track.artworkUrl)
            put("externalUrl", track.externalUrl)
            put("durationMs", track.durationMs)
            put("sourcePlatform", track.sourcePlatform)
        }
    }
}
