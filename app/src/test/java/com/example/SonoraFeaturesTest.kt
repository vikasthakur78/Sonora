package com.example

import android.content.Context
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.audio.AudioProcessor.AudioFormat
import androidx.media3.common.util.UnstableApi
import androidx.test.core.app.ApplicationProvider
import com.example.data.AppPreferencesRepository
import com.example.data.ExtractedAudioStream
import com.example.data.LatinTransliterator
import com.example.data.ListeningEvent
import com.example.data.ListeningHistoryRepository
import com.example.data.LyricsRepository
import com.example.model.CoverEffectMode
import com.example.model.GlassStyle
import com.example.model.ImportedTrack
import com.example.model.LikedTrack
import com.example.model.LyricsProvider
import com.example.model.LyricsRenderMode
import com.example.model.SonoraSettings
import com.example.model.SyncedPlaylist
import com.example.player.EqualizerUiState
import com.example.player.SonoraEqAudioProcessor
import com.example.player.SonoraEqualizerEngine
import com.example.player.SonoraPlayerManager
import com.example.ui.components.activeLineIndex
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.sqrt
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.json.JSONArray
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class SonoraFeaturesTest {

    @Test
    fun `lyrics parser extracts synced lines and enhanced word timings`() {
        val repo = LyricsRepository()
        val lrc = """
            [ar:Rosie Darling]
            [00:12.50]<00:12.50>Holding <00:13.10>on <00:13.60>tonight
            [00:16.00]Everything fades to light
        """.trimIndent()

        val lines = repo.parseLrcText(lrc, fallbackDurationMs = 190_000L)
        assertEquals(2, lines.size)

        val first = lines[0]
        assertEquals(12_500L, first.startMs)
        assertEquals(16_000L, first.endMs)
        assertEquals("Holding on tonight", first.text)
        assertEquals(3, first.words.size)
        assertEquals("Holding", first.words[0].text)
        assertEquals(12_500L, first.words[0].startMs)
        assertEquals("tonight", first.words[2].text)
        assertEquals(13_600L, first.words[2].startMs)

        val second = lines[1]
        assertEquals("Everything fades to light", second.text)
        assertEquals(4, second.words.size)
        assertTrue(second.words.first().startMs >= 16_000L)
    }

    @Test
    fun `extracted stream reports hasVideo only for non-ATV streams with video media`() {
        val audioOnlyAtv = ExtractedAudioStream(
            videoId = "fHI8X4OXluQ",
            url = "https://rr1.googlevideo.com/audio.m4a",
            mimeType = "audio/mp4",
            durationMs = 200_000L,
            isM4a = true,
            adaptiveVideoUrl = "https://rr1.googlevideo.com/video.mp4",
            musicVideoType = "MUSIC_VIDEO_TYPE_ATV"
        )
        assertFalse(audioOnlyAtv.hasVideo)

        val officialMusicVideo = audioOnlyAtv.copy(musicVideoType = "MUSIC_VIDEO_TYPE_OMV")
        assertTrue(officialMusicVideo.hasVideo)

        val noVideoUrl = officialMusicVideo.copy(
            videoUrl = null,
            adaptiveVideoUrl = null,
            hlsVideoUrl = null
        )
        assertFalse(noVideoUrl.hasVideo)
    }

    @Test
    fun `player fade calculation prioritizes explicit crossfade then automix`() {
        assertEquals(0, SonoraPlayerManager.effectiveFadeSeconds(SonoraSettings(crossfadeSeconds = 0, automixEnabled = false)))
        assertEquals(6, SonoraPlayerManager.effectiveFadeSeconds(SonoraSettings(crossfadeSeconds = 0, automixEnabled = true)))
        assertEquals(8, SonoraPlayerManager.effectiveFadeSeconds(SonoraSettings(crossfadeSeconds = 8, automixEnabled = true)))
        assertEquals(4, SonoraPlayerManager.effectiveFadeSeconds(SonoraSettings(crossfadeSeconds = 4, automixEnabled = false)))
    }

    @Test
    fun `preferences repository persists liquid glass ui and studio settings`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppPreferencesRepository(context)

        repo.setGlassStyle(GlassStyle.SIMPLE)
        repo.setDataSaver(true)
        repo.setCrossfadeSeconds(8)
        repo.setAutomix(true)
        repo.setHaptics(false)
        repo.setReduceMotion(true)
        repo.setFullScreenMode(true)
        repo.setTimedLyricsEnabled(false)
        repo.setLyricsRenderMode(LyricsRenderMode.VERSE)
        repo.setLyricsProviders(setOf(LyricsProvider.LRCLIB.id, LyricsProvider.LRC_RED.id))
        repo.setMusicFolderUris(listOf("content://com.android.externalstorage.documents/tree/primary%3AMusic"))
        repo.setLyricsFolderUri("content://com.android.externalstorage.documents/tree/primary%3ALyrics")
        repo.setWordsInLatinLetters(false)
        repo.setSongVideoEnabled(false)
        repo.setCoverEffectMode(CoverEffectMode.HALFTONE)
        repo.setArtistAndAlbumArtEnabled(false)

        val loaded = repo.settings.first()
        assertEquals(GlassStyle.SIMPLE, loaded.glassStyle)
        assertTrue(loaded.dataSaverEnabled)
        assertEquals(8, loaded.crossfadeSeconds)
        assertTrue(loaded.automixEnabled)
        assertFalse(loaded.hapticsEnabled)
        assertTrue(loaded.reduceMotion)
        assertTrue(loaded.fullScreenMode)
        assertFalse(loaded.timedLyricsEnabled)
        assertEquals(LyricsRenderMode.VERSE, loaded.lyricsRenderMode)
        assertEquals(setOf(LyricsProvider.LRCLIB.id, LyricsProvider.LRC_RED.id), loaded.enabledLyricsProviderIds)
        assertEquals(1, loaded.musicFolderUris.size)
        assertNotNull(loaded.lyricsFolderUri)
        assertFalse(loaded.wordsInLatinLetters)
        assertFalse(loaded.songVideoEnabled)
        assertEquals(CoverEffectMode.HALFTONE, loaded.coverEffectMode)
        assertFalse(loaded.artistAndAlbumArtEnabled)

        repo.setGlassStyle(GlassStyle.LIQUID)
        assertEquals(GlassStyle.LIQUID, repo.settings.first().glassStyle)
    }

    @Test
    fun `all calibrated studio equaliser tunings select cleanly and interpolate frequencies`() {
        assertEquals(6, EqualizerUiState.STUDIO_TUNINGS.size)
        EqualizerUiState.STUDIO_TUNINGS.forEach { preset ->
            val saved = SonoraEqualizerEngine.selectPreset(preset)
            assertTrue(saved.enabled)
            assertEquals(preset.name, saved.presetName)
            assertEquals(5, saved.bandLevelsDb.size)
            saved.bandLevelsDb.forEach { db ->
                assertTrue(db.isFinite() && db in -12f..12f)
            }
            val ui = SonoraEqualizerEngine.state.value
            assertEquals(preset.description, ui.selectedDescription)
            val interp1k = SonoraEqualizerEngine.interpolateGainDbForFreqHz(1000f, ui.bands)
            assertTrue(interp1k.isFinite() && interp1k in -12f..12f)
        }
        SonoraEqualizerEngine.setEnabled(false)
        assertFalse(SonoraEqualizerEngine.state.value.enabled)
    }

    @Test
    fun `latin transliterator romanizes hangul and kana on device and skips ascii`() {
        assertNull(LatinTransliterator.toLatinIfNeeded("Holding on tonight"))
        assertEquals("saranghae", LatinTransliterator.toLatinIfNeeded("사랑해"))
        assertEquals("sakura", LatinTransliterator.toLatinIfNeeded("さくら"))
        assertEquals("toukyou", LatinTransliterator.toLatinIfNeeded("トウキョウ"))
    }

    @Test
    fun `listening history computes analytics and persists with deduplication`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = ListeningHistoryRepository(context)
        repo.clearHistory()

        val trackA = ImportedTrack(
            trackId = "t_a",
            title = "Midnight Remix",
            artist = "Rosie Darling",
            durationMs = 240_000L
        )
        val trackB = ImportedTrack(
            trackId = "t_b",
            title = "Lost Control",
            artist = "Alan Walker, Sorana",
            durationMs = 180_000L
        )

        val now = 1_760_000_000_000L
        // Rapid duplicate inside 20s window should be ignored
        repo.recordPlay(trackA, genreHint = "Electronic", playedAtMs = now - 86_400_000L)
        repo.recordPlay(trackA, genreHint = "Electronic", playedAtMs = now - 86_395_000L)
        repo.recordPlay(trackA, genreHint = "Electronic", playedAtMs = now - 60_000L)
        repo.recordPlay(trackB, genreHint = "Electronic", playedAtMs = now)

        val events = repo.events.value
        assertEquals(3, events.size)

        val analytics = ListeningHistoryRepository.computeAnalytics(events, nowMs = now)
        assertEquals(3, analytics.totalPlays)
        assertEquals(2, analytics.uniqueArtistsCount)
        assertEquals("Rosie Darling", analytics.topArtist?.artist)
        assertEquals(2, analytics.topArtist?.playCount)
        assertTrue(analytics.dayStreak >= 2)
        assertEquals(2, analytics.topSongs.size)
        assertEquals("t_a", analytics.topSongs.first().trackId)
        assertTrue(analytics.collaborationPercent > 0)

        repo.clearHistory()
        assertEquals(0, repo.events.value.size)
    }

    @Test
    fun `playlist export and import json round trips playlists and tracks cleanly`() {
        val track = ImportedTrack(
            trackId = "track_101",
            title = "Faded",
            artist = "Alan Walker",
            album = "Different World",
            durationMs = 212_000L,
            sourcePlatform = "YOUTUBE"
        )
        val playlist = SyncedPlaylist(
            id = "pl_1",
            title = "Late Night Drive",
            description = "Atmospheric favorites",
            trackIds = listOf(track.trackId),
            sourcePlatform = "SONORA"
        )
        val liked = LikedTrack(
            id = track.trackId,
            trackId = track.trackId,
            title = track.title,
            artist = track.artist,
            album = track.album,
            durationMs = track.durationMs
        )

        val json = ListeningHistoryRepository.buildPlaylistExportJson(
            playlists = listOf(playlist),
            likedTracks = listOf(liked),
            importedTracksMap = mapOf(track.trackId to track)
        )
        val restored = ListeningHistoryRepository.parseImportedPlaylistJson(json)
        assertEquals(1, restored.size)
        assertEquals("Late Night Drive", restored.first().title)
        assertEquals(1, restored.first().tracks.size)
        assertEquals("track_101", restored.first().tracks.first().trackId)
        assertEquals("Faded", restored.first().tracks.first().title)
    }

    @Test
    fun `preferences repository manages recent searches in order with removal and clear`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppPreferencesRepository(context)
        repo.clearRecentSearches()

        repo.addRecentSearch("Alan Walker")
        repo.addRecentSearch("Rosie Darling")
        repo.addRecentSearch("alan walker")

        val afterAdd = repo.recentSearches.first()
        assertEquals(2, afterAdd.size)
        assertEquals("alan walker", afterAdd.first())

        repo.removeRecentSearch("Rosie Darling")
        assertEquals(listOf("alan walker"), repo.recentSearches.first())

        repo.clearRecentSearches()
        assertTrue(repo.recentSearches.first().isEmpty())
    }

    @OptIn(UnstableApi::class)
    @Test
    fun `equalizer audio processor preserves audible non-zero pcm audio across all presets`() {
        val processor = SonoraEqAudioProcessor()
        val format = AudioFormat(44_100, 2, C.ENCODING_PCM_16BIT)
        val outFormat = processor.configure(format)
        assertEquals(format, outFormat)
        processor.flush()

        val frameCount = 1024
        val sampleCount = frameCount * 2
        val byteCount = sampleCount * 2
        val input = ByteBuffer.allocateDirect(byteCount).order(ByteOrder.nativeOrder())
        for (i in 0 until frameCount) {
            val s = (sin(2.0 * PI * 440.0 * i / 44_100.0) * 12000.0).toInt().toShort()
            input.putShort(s)
            input.putShort(s)
        }
        input.flip()

        fun runCurveAndMeasureRms(enabled: Boolean, bandsDb: List<Float>): Double {
            processor.updateConfig(enabled = enabled, bandLevelsDb = bandsDb)
            processor.flush()
            val buf = input.duplicate().order(ByteOrder.nativeOrder())
            processor.queueInput(buf)
            processor.queueEndOfStream()
            val out = processor.output.order(ByteOrder.nativeOrder())
            assertEquals("Output byte length must match input for $bandsDb", byteCount, out.remaining())
            var sumSq = 0.0
            var count = 0
            while (out.remaining() >= 2) {
                val v = out.getShort().toDouble() / 32768.0
                assertTrue("Sample must be finite", v.isFinite())
                sumSq += v * v
                count++
            }
            return sqrt(sumSq / count.coerceAtLeast(1))
        }

        // OFF bypasses cleanly with exact audible level
        val bypassRms = runCurveAndMeasureRms(false, listOf(5.5f, 2.5f, 0f, 0f, 0f))
        assertTrue("Bypass RMS must be strongly audible, was $bypassRms", bypassRms > 0.15)

        // Every preset in EqualizerUiState.PRESETS must output clear non-muted audio
        EqualizerUiState.PRESETS.forEach { preset ->
            val rms = runCurveAndMeasureRms(true, preset.bandLevelsDb)
            assertTrue("Preset ${preset.name} must never mute audio (rms=$rms)", rms > 0.08)
        }

        // Extreme +12dB and -12dB custom curves remain non-muted and safe
        val maxBoostRms = runCurveAndMeasureRms(true, listOf(12f, 12f, 12f, 12f, 12f))
        assertTrue("Max boost curve must not mute (rms=$maxBoostRms)", maxBoostRms > 0.08)
        val maxCutRms = runCurveAndMeasureRms(true, listOf(-12f, -12f, -12f, -12f, -12f))
        assertTrue("Max cut curve must still output signal (rms=$maxCutRms)", maxCutRms > 0.01)
    }

    @Test
    fun `verse timed lyrics tracks active line index accurately across timestamps`() {
        val repo = LyricsRepository()
        val lines = repo.parseLrcText(
            """
            [00:10.00]<00:10.00>Verse <00:10.50>line <00:11.00>one
            [00:14.00]Verse line two
            """.trimIndent(),
            fallbackDurationMs = 20_000L
        )
        assertEquals(2, lines.size)
        assertEquals(0, activeLineIndex(lines, 10_200L))
        assertEquals(1, activeLineIndex(lines, 14_500L))
    }

    @Test
    fun `lyrics repository extracts artist title variants and parses NetEase and YouTube captions`() {
        val repo = LyricsRepository()
        val variants = repo.extractArtistTitleVariants(
            rawTitle = "The Weeknd - Blinding Lights (Official Music Video)",
            rawArtist = "TheWeekndVEVO"
        )
        assertTrue(variants.any { (artist, title) ->
            artist.equals("The Weeknd", ignoreCase = true) && title.equals("Blinding Lights", ignoreCase = true)
        })

        val track = ImportedTrack(trackId = "yt_abc123def45", title = "Blinding Lights", artist = "The Weeknd")
        val neteaseJson = JSONObject().put(
            "lrc",
            JSONObject().put("lyric", "[00:05.00]Yeah\n[00:10.50]I been tryna call")
        )
        val neteaseDoc = repo.parseNetEaseLyricJson(track, neteaseJson)
        assertNotNull(neteaseDoc)
        assertEquals("NetEase", neteaseDoc?.sourceName)
        assertTrue(neteaseDoc?.isSynced == true)
        assertEquals(2, neteaseDoc?.lines?.size)

        val ytJson3 = """
            {
              "events": [
                { "tStartMs": 1200, "dDurationMs": 2400, "segs": [ { "utf8": "♪" } ] },
                { "tStartMs": 4000, "dDurationMs": 3000, "segs": [ { "utf8": "I said " }, { "utf8": "ooh I'm blinded" } ] }
              ]
            }
        """.trimIndent()
        val ytLines = repo.parseYouTubeTimedText(ytJson3)
        assertEquals(1, ytLines.size)
        assertEquals("I said ooh I'm blinded", ytLines.first().text)
        assertEquals(4000L, ytLines.first().startMs)
    }

    @Test
    fun `preferences repository persists plain lyrics fallback and enables all libraries`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppPreferencesRepository(context)

        repo.setAllowPlainLyricsFallback(false)
        assertFalse(repo.settings.first().allowPlainLyricsFallback)

        repo.setAllowPlainLyricsFallback(true)
        assertTrue(repo.settings.first().allowPlainLyricsFallback)

        repo.setLyricsProviders(setOf(LyricsProvider.LRCLIB.id))
        assertEquals(1, repo.settings.first().enabledLyricsProviderIds.size)

        repo.enableAllLyricsProviders()
        val allEnabled = repo.settings.first().enabledLyricsProviderIds
        assertTrue(allEnabled.contains(LyricsProvider.NETEASE.id))
        assertTrue(allEnabled.contains(LyricsProvider.YOUTUBE_CAPTIONS.id))
        assertTrue(allEnabled.contains(LyricsProvider.LYRICS_OVH.id))
        assertEquals(LyricsProvider.defaultEnabledIds, allEnabled)
    }

    @Test
    fun `preferences repository persists song video toggle cleanly`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppPreferencesRepository(context)

        repo.setSongVideoEnabled(false)
        assertFalse(repo.settings.first().songVideoEnabled)

        repo.setSongVideoEnabled(true)
        assertTrue(repo.settings.first().songVideoEnabled)
    }

    @Test
    fun `preferences repository persists obsidian cover typography and ambient light toggles`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val repo = AppPreferencesRepository(context)

        repo.setWordsOnCoverEnabled(false)
        repo.setAmbientLightEnabled(false)
        val disabled = repo.settings.first()
        assertFalse(disabled.wordsOnCoverEnabled)
        assertFalse(disabled.ambientLightEnabled)

        repo.setWordsOnCoverEnabled(true)
        repo.setAmbientLightEnabled(true)
        val enabled = repo.settings.first()
        assertTrue(enabled.wordsOnCoverEnabled)
        assertTrue(enabled.ambientLightEnabled)
    }
}
