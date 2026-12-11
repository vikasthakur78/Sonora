package com.example

import android.content.Context
import android.net.Uri
import androidx.media3.common.Player
import androidx.test.core.app.ApplicationProvider
import com.example.data.AudioStreamResolver
import com.example.data.ExtractedAudioStream
import com.example.data.FullTrackVideoResolver
import com.example.data.RefusedLocaleGuard
import com.example.data.YouTubeApiService
import com.example.data.YouTubeAudioExtractor
import com.example.data.YouTubeBrowseParser
import com.example.data.YouTubeMusicServerAvailability
import com.example.data.YtmCardKind
import com.example.model.ImportedTrack
import com.example.model.SonoraSettings
import com.example.player.ChunkedRangeDataSource
import com.example.player.SleepTimerMode
import com.example.player.SonoraPlayerManager
import androidx.media3.common.C
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSpec
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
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
class YouTubeApiServiceTest {

    private fun mockClient(handler: (url: String) -> Pair<Int, String>): OkHttpClient {
        val interceptor = Interceptor { chain ->
            val request = chain.request()
            val (code, body) = handler(request.url.toString())
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(if (code in 200..299) "OK" else "Error")
                .body(body.toResponseBody("application/json".toMediaType()))
                .build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build()
    }

    @Test
    fun `FullTrackVideoResolver resolves songs exclusively via YouTube Music search endpoint`() = runTest {
        val ytmSearchJson = """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicShelfRenderer": {
                                  "contents": [
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "fHI8X4OXluQ" },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights" }] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "The Weeknd" }, { "text": " • " }, { "text": "3:20" }] } } }
                                        ]
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val client = mockClient { url ->
            assertTrue(url.startsWith("https://music.youtube.com/youtubei/v1/search"))
            200 to ytmSearchJson
        }
        val ytService = YouTubeApiService(client = client)
        val resolver = FullTrackVideoResolver(client = client, youTubeApiService = ytService)

        val candidates = resolver.resolveCandidates(
            ImportedTrack(
                trackId = "sp_123",
                title = "Blinding Lights",
                artist = "The Weeknd",
                album = "After Hours",
                durationMs = 200_000L,
                artworkUrl = "",
                previewUrl = null,
                externalUrl = "https://open.spotify.com/track/123",
                sourcePlatform = "SPOTIFY"
            )
        )

        assertEquals(listOf("fHI8X4OXluQ"), candidates)
    }

    @Test
    fun `YouTubeApiService searches YouTube Music music videos with video filter`() = runTest {
        var capturedBody = ""
        val ytmVideosJson = """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicShelfRenderer": {
                                  "contents": [
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "4NRXx6U8ABQ" },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights (Official Video)" }] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "The Weeknd" }, { "text": " • " }, { "text": "4:22" }] } } }
                                        ]
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            capturedBody = req.body?.let { body ->
                okio.Buffer().apply { body.writeTo(this) }.readUtf8()
            }.orEmpty()
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(ytmVideosJson.toResponseBody("application/json".toMediaType())).build()
        }.build()

        val service = YouTubeApiService(client = client)
        val videos = service.searchYouTubeMusicVideos("Blinding Lights", maxResults = 10)
        assertTrue(capturedBody.contains("EgWKAQIQAWoKEAMQBBAJEAoQBQ%3D%3D"))
        assertEquals(1, videos.size)
        assertEquals("yt_4NRXx6U8ABQ", videos.first().trackId)
        assertEquals("https://music.youtube.com/watch?v=4NRXx6U8ABQ", videos.first().externalUrl)
    }

    @Test
    fun `YouTubeApiService fetchYouTubeMusicPlaylist parses browse playlist response`() = runTest {
        var requestedBrowseId = ""
        val browseJson = """
            {
              "header": {
                "musicDetailHeaderRenderer": {
                  "title": { "runs": [{ "text": "Night Drive Hits" }] },
                  "thumbnail": {
                    "croppedSquareThumbnailRenderer": {
                      "thumbnail": { "thumbnails": [{ "url": "https://i.ytimg.com/vi/fHI8X4OXluQ/hqdefault.jpg" }] }
                    }
                  }
                }
              },
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "secondaryContents": {
                    "sectionListRenderer": {
                      "contents": [
                        {
                          "musicPlaylistShelfRenderer": {
                            "contents": [
                              {
                                "musicResponsiveListItemRenderer": {
                                  "playlistItemData": { "videoId": "fHI8X4OXluQ" },
                                  "flexColumns": [
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights" }] } } },
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "The Weeknd" }, { "text": " • " }, { "text": "After Hours" }, { "text": " • " }, { "text": "3:20" }] } } }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      ]
                    }
                  }
                }
              }
            }
        """.trimIndent()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            assertTrue(req.url.toString().startsWith("https://music.youtube.com/youtubei/v1/browse"))
            requestedBrowseId = req.body?.let { body ->
                okio.Buffer().apply { body.writeTo(this) }.readUtf8()
            }.orEmpty()
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(browseJson.toResponseBody("application/json".toMediaType())).build()
        }.build()

        val service = YouTubeApiService(client = client)
        val fetched = service.fetchYouTubeMusicPlaylist("PLnightDrive123")
        assertTrue(requestedBrowseId.contains("VLPLnightDrive123"))
        assertEquals("Night Drive Hits", fetched.title)
        assertEquals("https://music.youtube.com/playlist?list=PLnightDrive123", fetched.sourceUrl)
        assertEquals(1, fetched.tracks.size)
        assertEquals("yt_fHI8X4OXluQ", fetched.tracks.first().trackId)
    }

    @Test
    fun `YouTubeAudioExtractor prefers highest bitrate non-DRC opus over lower bitrate aac`() {
        val json = """
            {
              "playabilityStatus": { "status": "OK" },
              "videoDetails": { "lengthSeconds": "214" },
              "streamingData": {
                "adaptiveFormats": [
                  {
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "bitrate": 256000,
                    "isDrc": true,
                    "approxDurationMs": "214500",
                    "url": "https://rr1.googlevideo.com/videoplayback?mime=audio/webm&xtags=drc"
                  },
                  {
                    "mimeType": "audio/webm; codecs=\"opus\"",
                    "bitrate": 160000,
                    "approxDurationMs": "214500",
                    "url": "https://rr1.googlevideo.com/videoplayback?mime=audio/webm"
                  },
                  {
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 128000,
                    "approxDurationMs": "214500",
                    "url": "https://rr1.googlevideo.com/videoplayback?mime=audio/mp4"
                  }
                ]
              }
            }
        """.trimIndent()

        val extractor = YouTubeAudioExtractor()
        val parsed = extractor.parseInnertubePlayerResponse("fHI8X4OXluQ", JSONObject(json))
        assertEquals("https://rr1.googlevideo.com/videoplayback?mime=audio/webm", parsed?.url)
        assertEquals(214_500L, parsed?.durationMs)
        assertEquals(false, parsed?.isM4a)
        assertEquals(160, parsed?.bitrateKbps)
        assertEquals("OPUS", parsed?.codecLabel)
    }

    @Test
    fun `YouTubeAudioExtractor extracts adaptive H264 video, muxed video, and ATV video suppression`() {
        val omvJson = """
            {
              "playabilityStatus": { "status": "OK" },
              "videoDetails": { "lengthSeconds": "200", "musicVideoType": "MUSIC_VIDEO_TYPE_OMV" },
              "streamingData": {
                "formats": [
                  {
                    "mimeType": "video/mp4; codecs=\"avc1.42001E, mp4a.40.2\"",
                    "height": 360,
                    "bitrate": 520000,
                    "url": "https://rr1.googlevideo.com/videoplayback?itag=18"
                  }
                ],
                "adaptiveFormats": [
                  {
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 128000,
                    "approxDurationMs": "200000",
                    "url": "https://rr1.googlevideo.com/videoplayback?itag=140"
                  },
                  {
                    "mimeType": "video/mp4; codecs=\"avc1.64001F\"",
                    "height": 720,
                    "bitrate": 1400000,
                    "url": "https://rr1.googlevideo.com/videoplayback?itag=136"
                  },
                  {
                    "mimeType": "video/webm; codecs=\"vp9\"",
                    "height": 1080,
                    "bitrate": 2200000,
                    "url": "https://rr1.googlevideo.com/videoplayback?itag=248"
                  }
                ]
              }
            }
        """.trimIndent()

        val extractor = YouTubeAudioExtractor()
        val parsedOmv = extractor.parseInnertubePlayerResponse("4NRXx6U8ABQ", JSONObject(omvJson))
        assertNotNull(parsedOmv)
        assertTrue(parsedOmv?.hasVideo == true)
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=140", parsedOmv?.url)
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=18", parsedOmv?.videoUrl)
        assertEquals("https://rr1.googlevideo.com/videoplayback?itag=136", parsedOmv?.adaptiveVideoUrl)
        assertEquals("MUSIC_VIDEO_TYPE_OMV", parsedOmv?.musicVideoType)

        // Same payload marked MUSIC_VIDEO_TYPE_ATV (static album art track) reports hasVideo = false
        val atvJson = omvJson.replace("MUSIC_VIDEO_TYPE_OMV", "MUSIC_VIDEO_TYPE_ATV")
        val parsedAtv = extractor.parseInnertubePlayerResponse("fHI8X4OXluQ", JSONObject(atvJson))
        assertNotNull(parsedAtv)
        assertFalse(parsedAtv?.hasVideo == true)
    }

    @Test
    fun `YouTubeAudioExtractor resolveRequestHeaders matches InnerTube client User-Agent`() {
        val vrHeaders = YouTubeAudioExtractor.resolveRequestHeaders(
            Uri.parse("https://rr2---sn-4g5e6nsz.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140")
        )
        assertTrue(vrHeaders["User-Agent"]?.contains("youtube.vr.oculus") == true)

        val iosHeaders = YouTubeAudioExtractor.resolveRequestHeaders(
            Uri.parse("https://rr2---sn-4g5e6nsz.googlevideo.com/videoplayback?c=IOS&itag=140")
        )
        assertTrue(iosHeaders["User-Agent"]?.contains("com.google.ios.youtube") == true)

        val nonGoogleVideo = YouTubeAudioExtractor.resolveRequestHeaders(
            Uri.parse("https://cdn.example.com/audio.m4a?c=ANDROID_VR")
        )
        assertTrue(nonGoogleVideo.isEmpty())

        val musicHeaders = YouTubeAudioExtractor.resolveRequestHeaders(
            Uri.parse("https://rr4---sn-4g5e6nsz.googlevideo.com/videoplayback?c=ANDROID_MUSIC&itag=140")
        )
        assertTrue(musicHeaders["User-Agent"]?.contains("youtube.music") == true)
    }

    @Test
    fun `YouTubeAudioExtractor supports iOS hlsManifestUrl when allowHls is true`() {
        val json = """
            {
              "playabilityStatus": { "status": "OK" },
              "videoDetails": { "lengthSeconds": "198" },
              "streamingData": {
                "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/playlist.m3u8"
              }
            }
        """.trimIndent()

        val extractor = YouTubeAudioExtractor()
        val parsed = extractor.parseInnertubePlayerResponse("fHI8X4OXluQ", JSONObject(json), allowHls = true)
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/playlist.m3u8", parsed?.url)
        assertEquals("application/x-mpegURL", parsed?.mimeType)
        assertEquals("https://manifest.googlevideo.com/api/manifest/hls_variant/playlist.m3u8", parsed?.hlsVideoUrl)
        assertEquals(198_000L, parsed?.durationMs)

        val disallowed = extractor.parseInnertubePlayerResponse("fHI8X4OXluQ", JSONObject(json), allowHls = false)
        assertEquals(null, disallowed)
    }

    @Test
    fun `YouTubeAudioExtractor resolveRequestHeaders matches HLS path segment client tag`() {
        val hlsPathHeaders = YouTubeAudioExtractor.resolveRequestHeaders(
            Uri.parse("https://manifest.googlevideo.com/api/manifest/hls_variant/c/IOS/playlist/index.m3u8")
        )
        assertTrue(hlsPathHeaders["User-Agent"]?.contains("com.google.ios.youtube") == true)
    }

    @Test
    fun `YouTubeAudioExtractor extractHlsChildUri extracts audio rendition and segment URLs`() {
        val extractor = YouTubeAudioExtractor()
        val masterM3u8 = """
            #EXTM3U
            #EXT-X-MEDIA:TYPE=AUDIO,GROUP-ID="audio",NAME="en",URI="https://manifest.googlevideo.com/api/manifest/hls_playlist/audio.m3u8"
            #EXT-X-STREAM-INF:BANDWIDTH=500000,AUDIO="audio"
            https://manifest.googlevideo.com/api/manifest/hls_playlist/video.m3u8
        """.trimIndent()
        assertEquals(
            "https://manifest.googlevideo.com/api/manifest/hls_playlist/audio.m3u8",
            extractor.extractHlsChildUri(masterM3u8)
        )

        val mediaM3u8 = """
            #EXTM3U
            #EXTINF:5.0,
            https://rr1.googlevideo.com/videoplayback?itag=140&sq=0
        """.trimIndent()
        assertEquals(
            "https://rr1.googlevideo.com/videoplayback?itag=140&sq=0",
            extractor.extractHlsChildUri(mediaM3u8)
        )
    }

    @Test
    fun `YouTubeAudioExtractor skips 403 HLS segments and resolves working stream`() = runTest {
        val iosPlayerJson = """
            {
              "playabilityStatus": { "status": "OK" },
              "videoDetails": { "lengthSeconds": "200" },
              "streamingData": {
                "hlsManifestUrl": "https://manifest.googlevideo.com/api/manifest/hls_variant/c/IOS/playlist.m3u8"
              }
            }
        """.trimIndent()
        val vrPlayerJson = """
            {
              "playabilityStatus": { "status": "OK" },
              "videoDetails": { "lengthSeconds": "200" },
              "streamingData": {
                "adaptiveFormats": [
                  {
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 128000,
                    "url": "https://rr2.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140"
                  }
                ]
              }
            }
        """.trimIndent()

        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/youtubei/v1/player") -> {
                    val ua = req.header("User-Agent").orEmpty()
                    val body = if (ua.contains("youtube.vr.oculus")) vrPlayerJson else iosPlayerJson
                    Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body(body.toResponseBody("application/json".toMediaType())).build()
                }
                url.contains("hls_variant") -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body("#EXTM3U\n#EXTINF:5.0,\nhttps://rr1.googlevideo.com/blocked_seg".toResponseBody("application/x-mpegURL".toMediaType()))
                    .build()
                url.contains("blocked_seg") -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(403).message("Forbidden")
                    .body("".toResponseBody("text/plain".toMediaType())).build()
                url.contains("c=ANDROID_VR") -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ByteArray(32) { 1 }.toResponseBody("audio/mp4".toMediaType())).build()
                else -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                    .body("".toResponseBody("text/plain".toMediaType())).build()
            }
        }.build()

        val extractor = YouTubeAudioExtractor(client)
        val extracted = extractor.extractAudioStream(listOf("fHI8X4OXluQ"))
        assertEquals("https://rr2.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140", extracted?.url)
    }

    @Test
    fun `YouTubeAudioExtractor falls back to plain GET when Range probe returns 416`() = runTest {
        val vrPlayerJson = """
            {
              "playabilityStatus": { "status": "OK" },
              "videoDetails": { "lengthSeconds": "210" },
              "streamingData": {
                "adaptiveFormats": [
                  {
                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                    "bitrate": 128000,
                    "url": "https://rr3.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140"
                  }
                ]
              }
            }
        """.trimIndent()

        var plainGetTried = false
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/youtubei/v1/player") -> {
                    val ua = req.header("User-Agent").orEmpty()
                    val code = if (ua.contains("youtube.vr.oculus")) 200 else 404
                    val body = if (code == 200) vrPlayerJson else ""
                    Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(code).message("OK")
                        .body(body.toResponseBody("application/json".toMediaType())).build()
                }
                url.contains("rr3.googlevideo.com") -> {
                    if (req.header("Range") != null) {
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(416).message("Range Not Satisfiable")
                            .body("".toResponseBody("text/plain".toMediaType())).build()
                    } else {
                        plainGetTried = true
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                            .body(ByteArray(32) { 7 }.toResponseBody("audio/mp4".toMediaType())).build()
                    }
                }
                else -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                    .body("".toResponseBody("text/plain".toMediaType())).build()
            }
        }.build()

        val extractor = YouTubeAudioExtractor(client)
        val extracted = extractor.extractAudioStream(listOf("fHI8X4OXluQ"))
        assertTrue(plainGetTried)
        assertEquals("https://rr3.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140", extracted?.url)
    }

    @Test
    fun `YouTubeAudioExtractor marks bot-block cooldown on LOGIN_REQUIRED and resets cleanly`() = runTest {
        val botBlockedJson = """
            {
              "playabilityStatus": {
                "status": "LOGIN_REQUIRED",
                "reason": "Sign in to confirm you're not a bot"
              }
            }
        """.trimIndent()

        var playerCalls = 0
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/youtubei/v1/player") -> {
                    playerCalls++
                    Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body(botBlockedJson.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                url.contains("/youtubei/v1/visitor_id") -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body("""{"responseContext":{"visitorData":"test_vd"}}""".toResponseBody("application/json".toMediaType()))
                    .build()
                else -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(403).message("Forbidden")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()
            }
        }.build()

        val extractor = YouTubeAudioExtractor(client)
        assertFalse(extractor.wasBotBlockedRecently())

        val first = extractor.extractAudioStream(listOf("dQw4w9WgXcQ"))
        assertNull(first)
        assertTrue(extractor.wasBotBlockedRecently())
        assertTrue(playerCalls > 0)

        extractor.resetBotBlockState()
        assertFalse(extractor.wasBotBlockedRecently())
    }

    @Test
    fun `YouTubeAudioExtractor invalidateStreamUrl evicts broken cached stream and selects next working url`() = runTest {
        val brokenUrl = "https://rr1.googlevideo.com/videoplayback?c=ANDROID_VR&id=broken"
        val healthyUrl = "https://rr2.googlevideo.com/videoplayback?c=VISIONOS&id=healthy"

        var useHealthy = false
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/youtubei/v1/player") -> {
                    val ua = req.header("User-Agent").orEmpty()
                    val streamUrl = when {
                        !useHealthy && ua.contains("youtube.vr.oculus") -> brokenUrl
                        useHealthy && ua.contains("RealityDevice14,1") -> healthyUrl
                        else -> ""
                    }
                    if (streamUrl.isEmpty()) {
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                            .body("".toResponseBody("text/plain".toMediaType())).build()
                    } else {
                        val json = """
                            {
                              "playabilityStatus": { "status": "OK" },
                              "videoDetails": { "lengthSeconds": "240" },
                              "streamingData": {
                                "adaptiveFormats": [
                                  {
                                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                                    "bitrate": 128000,
                                    "url": "$streamUrl"
                                  }
                                ]
                              }
                            }
                        """.trimIndent()
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                            .body(json.toResponseBody("application/json".toMediaType())).build()
                    }
                }
                url == brokenUrl || url == healthyUrl -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ByteArray(32) { 3 }.toResponseBody("audio/mp4".toMediaType())).build()
                else -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                    .body("".toResponseBody("text/plain".toMediaType())).build()
            }
        }.build()

        val extractor = YouTubeAudioExtractor(client)
        val first = extractor.extractAudioStream(listOf("dQw4w9WgXcQ"))
        assertEquals(brokenUrl, first?.url)

        useHealthy = true
        extractor.invalidateStreamUrl(brokenUrl)
        val second = extractor.extractAudioStream(listOf("dQw4w9WgXcQ"))
        assertEquals(healthyUrl, second?.url)
    }

    @Test
    fun `YouTubeAudioExtractor prefers progressive M4A over IOS HLS even when both succeed`() = runTest {
        val hlsUrl = "https://manifest.googlevideo.com/api/manifest/hls_variant/c/IOS/playlist.m3u8"
        val vrUrl = "https://rr2.googlevideo.com/videoplayback?c=ANDROID_VR&itag=140"

        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/youtubei/v1/player") -> {
                    val ua = req.header("User-Agent").orEmpty()
                    val body = if (ua.contains("com.google.ios.youtube")) {
                        """{"playabilityStatus":{"status":"OK"},"videoDetails":{"lengthSeconds":"210"},"streamingData":{"hlsManifestUrl":"$hlsUrl"}}"""
                    } else if (ua.contains("youtube.vr.oculus")) {
                        Thread.sleep(60)
                        """{"playabilityStatus":{"status":"OK"},"videoDetails":{"lengthSeconds":"210"},"streamingData":{"adaptiveFormats":[{"mimeType":"audio/mp4; codecs=\"mp4a.40.2\"","bitrate":128000,"url":"$vrUrl"}]}}"""
                    } else {
                        ""
                    }
                    val code = if (body.isEmpty()) 404 else 200
                    Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(code).message("OK")
                        .body(body.toResponseBody("application/json".toMediaType())).build()
                }
                url == hlsUrl -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body("#EXTM3U\n#EXTINF:5.0,\nhttps://rr1.googlevideo.com/ok_seg".toResponseBody("application/x-mpegURL".toMediaType()))
                    .build()
                url == "https://rr1.googlevideo.com/ok_seg" || url == vrUrl -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ByteArray(32) { 5 }.toResponseBody("audio/mp4".toMediaType())).build()
                else -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                    .body("".toResponseBody("text/plain".toMediaType())).build()
            }
        }.build()

        val extractor = YouTubeAudioExtractor(client)
        val extracted = extractor.extractAudioStream(listOf("dQw4w9WgXcQ"))
        assertEquals(vrUrl, extracted?.url)
        assertEquals(true, extracted?.isM4a)
    }

    @Test
    fun `SonoraPlayerManager computeUpNextTracks returns remaining queue and wraps on repeat all`() {
        val t1 = ImportedTrack(trackId = "1", title = "One", artist = "A")
        val t2 = ImportedTrack(trackId = "2", title = "Two", artist = "B")
        val t3 = ImportedTrack(trackId = "3", title = "Three", artist = "C")
        val queue = listOf(t1, t2, t3)

        assertEquals(
            listOf(t2, t3),
            SonoraPlayerManager.computeUpNextTracks(queue, currentIndex = 0, repeatMode = Player.REPEAT_MODE_OFF)
        )
        assertEquals(
            emptyList<ImportedTrack>(),
            SonoraPlayerManager.computeUpNextTracks(queue, currentIndex = 2, repeatMode = Player.REPEAT_MODE_OFF)
        )
        assertEquals(
            listOf(t3, t1),
            SonoraPlayerManager.computeUpNextTracks(queue, currentIndex = 1, repeatMode = Player.REPEAT_MODE_ALL)
        )
        assertEquals(
            emptyList<ImportedTrack>(),
            SonoraPlayerManager.computeUpNextTracks(emptyList(), currentIndex = 0, repeatMode = Player.REPEAT_MODE_ALL)
        )
    }

    @Test
    fun `YouTubeApiService parses YouTube Music songs and filters non-straight noise`() {
        val ytmRoot = JSONObject(
            """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicShelfRenderer": {
                                  "contents": [
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "fHI8X4OXluQ" },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights" }] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "The Weeknd" }, { "text": " • " }, { "text": "After Hours" }, { "text": " • " }, { "text": "3:20" }] } } }
                                        ]
                                      }
                                    },
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "abc12345678" },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights (Slowed & Reverb)" }] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "RandomLoFi" }, { "text": " • " }, { "text": "4:02" }] } } }
                                        ]
                                      }
                                    },
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "xyz98765432" },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights 1 Hour Loop #shorts" }] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Loops" }, { "text": " • " }, { "text": "60:00" }] } } }
                                        ]
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )

        val service = YouTubeApiService()
        val songs = service.parseYouTubeMusicSongsResponse(ytmRoot, maxResults = 10, userQuery = "blinding lights")
        assertEquals(1, songs.size)
        val song = songs.first()
        assertEquals("yt_fHI8X4OXluQ", song.trackId)
        assertEquals("Blinding Lights", song.title)
        assertEquals("The Weeknd", song.artist)
        assertEquals("After Hours", song.album)
        assertEquals(200_000L, song.durationMs)
    }

    @Test
    fun `FullTrackVideoResolver enforces strict straight-song matching`() {
        val target = ImportedTrack(
            trackId = "sp_1",
            sourcePlatform = "SPOTIFY",
            title = "Midnight City",
            artist = "M83",
            durationMs = 243_000L
        )
        val candidates = listOf(
            ImportedTrack(trackId = "yt_wrong111111", sourcePlatform = "YOUTUBE", title = "Midnight City (Slowed + Reverb)", artist = "M83", durationMs = 285_000L),
            ImportedTrack(trackId = "yt_wrong222222", sourcePlatform = "YOUTUBE", title = "Midnight Runner", artist = "Other Artist", durationMs = 240_000L),
            ImportedTrack(trackId = "yt_exact111111", sourcePlatform = "YOUTUBE", title = "Midnight City", artist = "M83", durationMs = 244_000L)
        )
        val videoResolver = FullTrackVideoResolver()
        val exact = videoResolver.filterAndRankExactMatches(candidates, target)
        assertEquals(1, exact.size)
        assertEquals("yt_exact111111", exact.first().trackId)
    }

    @Test
    fun `YouTubeAudioExtractor checkServerAvailability reports AVAILABLE on healthy player and LIMITED when bot blocked`() = runTest {
        var simulateBotBlock = false
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            when {
                url.contains("/youtubei/v1/visitor_id") -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body("""{"responseContext":{"visitorData":"vd_probe_1"}}""".toResponseBody("application/json".toMediaType()))
                    .build()
                url.contains("/youtubei/v1/player") -> {
                    val body = if (simulateBotBlock) {
                        """{"playabilityStatus":{"status":"LOGIN_REQUIRED","reason":"Sign in to confirm you're not a bot"}}"""
                    } else {
                        """
                        {
                          "playabilityStatus": { "status": "OK" },
                          "videoDetails": { "lengthSeconds": "213" },
                          "streamingData": {
                            "adaptiveFormats": [
                              {
                                "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                                "bitrate": 128000,
                                "url": "https://rr1.googlevideo.com/videoplayback?ei=probe1&itag=140"
                              }
                            ]
                          }
                        }
                        """.trimIndent()
                    }
                    Response.Builder()
                        .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                        .body(body.toResponseBody("application/json".toMediaType()))
                        .build()
                }
                url.startsWith("https://rr1.googlevideo.com/videoplayback") -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(206).message("Partial Content")
                    .body(ByteArray(32) { 4 }.toResponseBody("audio/mp4".toMediaType()))
                    .build()
                else -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                    .body("{}".toResponseBody("application/json".toMediaType()))
                    .build()
            }
        }.build()

        val extractor = YouTubeAudioExtractor(client)
        val healthy = extractor.checkServerAvailability()
        assertEquals(YouTubeMusicServerAvailability.AVAILABLE, healthy.availability)
        assertFalse(extractor.wasBotBlockedRecently())

        simulateBotBlock = true
        val limited = extractor.checkServerAvailability()
        assertEquals(YouTubeMusicServerAvailability.LIMITED, limited.availability)
        assertTrue(extractor.wasBotBlockedRecently())
    }

    @Test
    fun `YouTubeAudioExtractor resolves VISIONOS stream and preserves ei token headers across prefetches`() = runTest {
        val streamTrackA = "https://rr1.googlevideo.com/videoplayback?ei=tokenTrackA&itag=140"
        val segmentTrackA = "https://rr5.googlevideo.com/videoplayback/ei/tokenTrackA/sq/4"
        val streamTrackB = "https://rr2.googlevideo.com/videoplayback?ei=tokenTrackB&itag=140"

        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            val ua = req.header("User-Agent").orEmpty()
            val reqBody = req.body?.let { body ->
                okio.Buffer().apply { body.writeTo(this) }.readUtf8()
            }.orEmpty()

            when {
                url.contains("/youtubei/v1/visitor_id") -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body("""{"responseContext":{"visitorData":"vd_vision"}}""".toResponseBody("application/json".toMediaType()))
                    .build()
                url.contains("/youtubei/v1/player") -> {
                    val isTrackA = reqBody.contains("dQw4w9WgXcQ")
                    val isTrackB = reqBody.contains("fHI8X4OXluQ")
                    val matchedUrl = when {
                        isTrackA && ua.contains("RealityDevice14,1") -> streamTrackA
                        isTrackB && ua.contains("youtube.vr.oculus") -> streamTrackB
                        else -> ""
                    }
                    if (matchedUrl.isEmpty()) {
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                            .body("{}".toResponseBody("application/json".toMediaType())).build()
                    } else {
                        val json = """
                            {
                              "playabilityStatus": { "status": "OK" },
                              "videoDetails": { "lengthSeconds": "200" },
                              "streamingData": {
                                "adaptiveFormats": [
                                  {
                                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                                    "bitrate": 128000,
                                    "url": "$matchedUrl"
                                  }
                                ]
                              }
                            }
                        """.trimIndent()
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                            .body(json.toResponseBody("application/json".toMediaType())).build()
                    }
                }
                url == streamTrackA || url == streamTrackB -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(206).message("Partial Content")
                    .body(ByteArray(32) { 6 }.toResponseBody("audio/mp4".toMediaType())).build()
                else -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                    .body("{}".toResponseBody("application/json".toMediaType())).build()
            }
        }.build()

        val extractor = YouTubeAudioExtractor(client)
        val extractedA = extractor.extractAudioStream(listOf("dQw4w9WgXcQ"))
        assertNotNull(extractedA)
        assertEquals(streamTrackA, extractedA?.url)

        val extractedB = extractor.extractAudioStream(listOf("fHI8X4OXluQ"))
        assertNotNull(extractedB)
        assertEquals(streamTrackB, extractedB?.url)

        val hdrA = YouTubeAudioExtractor.resolveRequestHeaders(Uri.parse(streamTrackA))
        val hdrSegA = YouTubeAudioExtractor.resolveRequestHeaders(Uri.parse(segmentTrackA))
        val hdrB = YouTubeAudioExtractor.resolveRequestHeaders(Uri.parse(streamTrackB))

        assertTrue(hdrA["User-Agent"].orEmpty().contains("RealityDevice14,1"))
        assertTrue(hdrSegA["User-Agent"].orEmpty().contains("RealityDevice14,1"))
        assertTrue(hdrB["User-Agent"].orEmpty().contains("youtube.vr.oculus"))
    }

    @Test
    fun `SonoraPlayerManager resolves streams solely from YouTube Music server and switches video playback`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val ytmAudioUrl = "https://rr3.googlevideo.com/videoplayback?ei=ytmAudio1&itag=140"
        val ytmAdaptiveVideoUrl = "https://rr3.googlevideo.com/videoplayback?ei=ytmVideo1&itag=136"
        var nonYtmRequests = 0

        val ytmSearchJson = """
            {
              "contents": {
                "tabbedSearchResultsRenderer": {
                  "tabs": [
                    {
                      "tabRenderer": {
                        "content": {
                          "sectionListRenderer": {
                            "contents": [
                              {
                                "musicShelfRenderer": {
                                  "contents": [
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "fHI8X4OXluQ" },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights" }] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "The Weeknd" }, { "text": " • " }, { "text": "After Hours" }, { "text": " • " }, { "text": "3:20" }] } } }
                                        ]
                                      }
                                    }
                                  ]
                                }
                              }
                            ]
                          }
                        }
                      }
                    }
                  ]
                }
              }
            }
        """.trimIndent()

        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val url = req.url.toString()
            if (!url.contains("music.youtube.com") && !url.contains("googlevideo.com")) {
                nonYtmRequests++
            }
            when {
                url.contains("music.youtube.com/youtubei/v1/search") -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body(ytmSearchJson.toResponseBody("application/json".toMediaType())).build()
                url.contains("music.youtube.com/youtubei/v1/visitor_id") -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                    .body("""{"responseContext":{"visitorData":"vd_mgr"}}""".toResponseBody("application/json".toMediaType())).build()
                url.contains("music.youtube.com/youtubei/v1/player") -> {
                    val ua = req.header("User-Agent").orEmpty()
                    if (ua.contains("RealityDevice14,1")) {
                        val json = """
                            {
                              "playabilityStatus": { "status": "OK" },
                              "videoDetails": { "lengthSeconds": "200", "musicVideoType": "MUSIC_VIDEO_TYPE_OMV" },
                              "streamingData": {
                                "adaptiveFormats": [
                                  {
                                    "mimeType": "audio/mp4; codecs=\"mp4a.40.2\"",
                                    "bitrate": 128000,
                                    "url": "$ytmAudioUrl"
                                  },
                                  {
                                    "mimeType": "video/mp4; codecs=\"avc1.64001F\"",
                                    "height": 720,
                                    "bitrate": 1200000,
                                    "url": "$ytmAdaptiveVideoUrl"
                                  }
                                ]
                              }
                            }
                        """.trimIndent()
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                            .body(json.toResponseBody("application/json".toMediaType())).build()
                    } else {
                        Response.Builder()
                            .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                            .body("{}".toResponseBody("application/json".toMediaType())).build()
                    }
                }
                url == ytmAudioUrl -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(206).message("Partial Content")
                    .body(ByteArray(32) { 5 }.toResponseBody("audio/mp4".toMediaType())).build()
                else -> Response.Builder()
                    .request(req).protocol(Protocol.HTTP_1_1).code(404).message("Not Found")
                    .body("{}".toResponseBody("application/json".toMediaType())).build()
            }
        }.build()

        val apiService = YouTubeApiService(client = client)
        val extractor = YouTubeAudioExtractor(client)
        val videoResolver = FullTrackVideoResolver(client, AudioStreamResolver(client), apiService)
        val manager = SonoraPlayerManager(context, extractor, videoResolver)

        val spotifyTrack = ImportedTrack(
            trackId = "sp_blinding",
            sourcePlatform = "SPOTIFY",
            title = "Blinding Lights",
            artist = "The Weeknd",
            durationMs = 200_000L
        )

        // 1. With songVideoEnabled = true & dataSaverEnabled = false, resolves YouTube Music Video + adaptive H.264 stream
        manager.updateSettings(SonoraSettings(songVideoEnabled = true, dataSaverEnabled = false))
        val videoSpec = manager.resolvePlayableStreamForTrack(spotifyTrack, forceRefresh = false)
        assertNotNull(videoSpec)
        assertEquals(ytmAudioUrl, videoSpec?.url)
        assertEquals(ytmAdaptiveVideoUrl, videoSpec?.adaptiveVideoUrl)
        assertEquals("YOUTUBE MUSIC VIDEO • 128 KBPS AAC", videoSpec?.sourceLabel)
        assertTrue(videoSpec?.hasVideo == true)
        assertEquals(0, nonYtmRequests)

        // 2. With songVideoEnabled = false (or Data Saver ON), selects audio-only while retaining hasVideo metadata
        val audioStream = ExtractedAudioStream(
            videoId = "fHI8X4OXluQ",
            url = ytmAudioUrl,
            mimeType = "audio/mp4",
            durationMs = 200_000L,
            isM4a = true,
            adaptiveVideoUrl = ytmAdaptiveVideoUrl,
            musicVideoType = "MUSIC_VIDEO_TYPE_OMV"
        )
        val audioOnlySpec = manager.selectPlaybackSpec(audioStream, audioStream, videoDesired = false)
        assertEquals(ytmAudioUrl, audioOnlySpec.url)
        assertNull(audioOnlySpec.adaptiveVideoUrl)
        assertEquals("YOUTUBE MUSIC SERVER", audioOnlySpec.sourceLabel)
        assertTrue(audioOnlySpec.hasVideo)
    }

    @Test
    fun `SonoraSessionPlayer exposes Next and Forward commands on single-item ExoPlayer for lock screen controls`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val exoPlayer = androidx.media3.exoplayer.ExoPlayer.Builder(context).build()
        try {
            val sessionPlayer = com.example.player.SonoraSessionPlayer(exoPlayer)
            exoPlayer.setMediaItem(
                androidx.media3.common.MediaItem.Builder()
                    .setMediaId("yt_fHI8X4OXluQ")
                    .setUri("https://music.youtube.com/watch?v=fHI8X4OXluQ")
                    .build()
            )

            val cmds = sessionPlayer.availableCommands
            assertTrue(cmds.contains(Player.COMMAND_SEEK_TO_NEXT))
            assertTrue(cmds.contains(Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM))
            assertTrue(cmds.contains(Player.COMMAND_SEEK_TO_PREVIOUS))
            assertTrue(cmds.contains(Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM))
            assertTrue(cmds.contains(Player.COMMAND_SEEK_FORWARD))
            assertTrue(cmds.contains(Player.COMMAND_SEEK_BACK))
            assertTrue(sessionPlayer.isCommandAvailable(Player.COMMAND_SEEK_TO_NEXT))
            assertTrue(sessionPlayer.hasNextMediaItem())

            var nextTriggered = 0
            var prevTriggered = 0
            com.example.player.SonoraSessionTransportBridge.handler =
                object : com.example.player.SonoraSessionTransportBridge.Handler {
                    override fun canSkipNext(): Boolean = true
                    override fun canSkipPrevious(): Boolean = true
                    override fun onSkipNext() {
                        nextTriggered++
                    }
                    override fun onSkipPrevious() {
                        prevTriggered++
                    }
                }

            sessionPlayer.seekToNext()
            sessionPlayer.seekToPrevious()
            assertEquals(1, nextTriggered)
            assertEquals(1, prevTriggered)
        } finally {
            com.example.player.SonoraSessionTransportBridge.handler = null
            exoPlayer.release()
        }
    }

    @Test
    fun `SonoraResumptionStore persists and restores last playable MediaItem and position`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        com.example.player.SonoraResumptionStore.saveLastTrack(
            context = context,
            mediaId = "yt_fHI8X4OXluQ",
            title = "Blinding Lights",
            artist = "The Weeknd",
            album = "After Hours",
            artworkUri = "https://i.ytimg.com/vi/fHI8X4OXluQ/hqdefault.jpg",
            mediaUri = "https://rr1.googlevideo.com/videoplayback?id=resume1",
            positionMs = 42_500L
        )
        val restored = com.example.player.SonoraResumptionStore.loadLastMediaItem(context)
        assertNotNull(restored)
        assertEquals("yt_fHI8X4OXluQ", restored!!.first.mediaId)
        assertEquals("Blinding Lights", restored.first.mediaMetadata.title.toString())
        assertEquals("The Weeknd", restored.first.mediaMetadata.artist.toString())
        assertEquals(42_500L, restored.second)
    }

    @Test
    fun `LocalMediaScanner resolveSingleAudioTrack builds LOCAL ImportedTrack from file URI`() = runTest {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val uri = Uri.parse("file:///storage/emulated/0/Music/Midnight_City.flac")
        val track = com.example.data.LocalMediaScanner.resolveSingleAudioTrack(context, uri)
        assertEquals("LOCAL", track.sourcePlatform)
        assertEquals("Midnight_City", track.title)
        assertEquals(uri.toString(), track.previewUrl)
    }

    @Test
    fun `YouTubeBrowseParser parses home chips, shelves, charts countries, artist details, and radio`() {
        val homeJson = JSONObject(
            """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "header": {
                            "chipCloudRenderer": {
                              "chips": [{
                                "chipCloudChipRenderer": {
                                  "text": { "runs": [{ "text": "Energize" }] },
                                  "isSelected": false,
                                  "navigationEndpoint": {
                                    "browseEndpoint": { "browseId": "FEmusic_home", "params": "chip_energize" }
                                  }
                                }
                              }]
                            }
                          },
                          "contents": [{
                            "musicCarouselShelfRenderer": {
                              "header": {
                                "musicCarouselShelfBasicHeaderRenderer": {
                                  "strapline": { "runs": [{ "text": "START RADIO" }] },
                                  "title": { "runs": [{ "text": "Quick picks" }] }
                                }
                              },
                              "contents": [{
                                "musicResponsiveListItemRenderer": {
                                  "playlistItemData": { "videoId": "fHI8X4OXluQ" },
                                  "flexColumns": [
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights" }] } } },
                                    { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "The Weeknd" }] } } }
                                  ]
                                }
                              }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent()
        )
        val home = YouTubeBrowseParser.parseHomeResponse(homeJson, selectedChipParams = "chip_energize", detectedCountryCode = "US")
        assertEquals(1, home.chips.size)
        assertEquals("Energize", home.chips.first().title)
        assertEquals("chip_energize", home.chips.first().params)
        assertEquals(1, home.shelves.size)
        assertEquals("Quick picks", home.shelves.first().title)
        assertEquals("START RADIO", home.shelves.first().strapline)
        assertEquals("yt_fHI8X4OXluQ", home.tracks.first().trackId)

        val charts = YouTubeBrowseParser.parseExplorePage(
            root = JSONObject("{}"),
            defaultTitle = "Charts",
            browseId = "FEmusic_charts",
            selectedCountryCode = "ZZ"
        )
        assertTrue(charts.countries.size >= 70)
        assertEquals("ZZ", charts.countries.first().code)

        val artistJson = JSONObject(
            """
            {
              "header": {
                "musicImmersiveHeaderRenderer": {
                  "title": { "runs": [{ "text": "The Weeknd" }] },
                  "monthlyListenerCount": { "runs": [{ "text": "114M monthly audience" }] },
                  "startRadioButton": {
                    "buttonRenderer": {
                      "navigationEndpoint": {
                        "watchPlaylistEndpoint": { "playlistId": "RDAMUC12345" }
                      }
                    }
                  }
                }
              }
            }
            """.trimIndent()
        )
        val artist = YouTubeBrowseParser.parseDetailPage(artistJson, "UC12345")
        assertEquals(YtmCardKind.ARTIST, artist.kind)
        assertEquals("The Weeknd", artist.title)
        assertEquals("114M monthly audience", artist.audienceOrStats)
        assertEquals("RDAMUC12345", artist.radioPlaylistId)

        val radioJson = JSONObject(
            """
            {
              "contents": {
                "singleColumnMusicWatchNextResultsRenderer": {
                  "tabbedRenderer": {
                    "watchNextTabbedResultsRenderer": {
                      "tabs": [{
                        "tabRenderer": {
                          "content": {
                            "musicQueueRenderer": {
                              "content": {
                                "playlistPanelRenderer": {
                                  "contents": [{
                                    "playlistPanelVideoRenderer": {
                                      "videoId": "4NRXx6U8ABQ",
                                      "title": { "runs": [{ "text": "Blinding Lights" }] },
                                      "longBylineText": { "runs": [{ "text": "The Weeknd" }] },
                                      "lengthText": { "runs": [{ "text": "3:20" }] }
                                    }
                                  }]
                                }
                              }
                            }
                          }
                        }
                      }]
                    }
                  }
                }
              }
            }
            """.trimIndent()
        )
        val radioTracks = YouTubeBrowseParser.parseUpNextRadio(radioJson)
        assertEquals(1, radioTracks.size)
        assertEquals("yt_4NRXx6U8ABQ", radioTracks.first().trackId)

        assertEquals("en", RefusedLocaleGuard.sanitizeLanguage("yi"))
        assertEquals("US", RefusedLocaleGuard.sanitizeCountry("IR"))
        assertEquals("fr", RefusedLocaleGuard.sanitizeLanguage("FR"))
    }

    @Test
    fun `ChunkedRangeDataSource slices open-ended googlevideo streams into bounded chunks`() {
        val openedRanges = mutableListOf<Pair<Long, Long>>()
        val fakeUpstream = object : BaseDataSource(true) {
            private var remaining = 0L
            private var uri: Uri? = null
            override fun open(dataSpec: DataSpec): Long {
                uri = dataSpec.uri
                openedRanges += dataSpec.position to dataSpec.length
                remaining = if (dataSpec.length > 0L) dataSpec.length else 0L
                return remaining
            }
            override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
                if (remaining <= 0L) return C.RESULT_END_OF_INPUT
                val toRead = minOf(length.toLong(), remaining).toInt()
                remaining -= toRead
                return toRead
            }
            override fun getUri(): Uri? = uri
            override fun close() { remaining = 0L }
        }

        val chunked = ChunkedRangeDataSource(fakeUpstream)
        val spec = DataSpec.Builder()
            .setUri("https://rr1.googlevideo.com/videoplayback?clen=1500000&c=ANDROID_VR")
            .setPosition(0L)
            .setLength(C.LENGTH_UNSET.toLong())
            .build()
        val total = chunked.open(spec)
        assertEquals(1_500_000L, total)
        assertEquals(listOf(0L to 524_288L), openedRanges)

        val buf = ByteArray(600_000)
        var consumed = 0
        while (consumed < 1_500_000) {
            val n = chunked.read(buf, 0, buf.size)
            if (n == C.RESULT_END_OF_INPUT) break
            consumed += n
        }
        chunked.close()
        assertEquals(1_500_000, consumed)
        assertEquals(3, openedRanges.size)
        assertEquals(524_288L to 524_288L, openedRanges[1])
        assertEquals(1_048_576L to (1_500_000L - 1_048_576L), openedRanges[2])
    }

    @Test
    fun `SonoraPlayerManager formats measured stream quality labels and updates sleep timer state`() {
        assertEquals(
            "YOUTUBE MUSIC SERVER",
            SonoraPlayerManager.formatSourceQualityLabel("YOUTUBE MUSIC SERVER", 0, "OPUS")
        )
        assertEquals(
            "YOUTUBE MUSIC • 160 KBPS OPUS",
            SonoraPlayerManager.formatSourceQualityLabel("YOUTUBE MUSIC", 160, "opus")
        )

        val context = ApplicationProvider.getApplicationContext<Context>()
        val manager = SonoraPlayerManager(context)
        try {
            manager.setSleepTimerMinutes(15)
            assertEquals(SleepTimerMode.DURATION, manager.state.value.sleepTimerMode)
            assertTrue(manager.state.value.sleepTimerRemainingMs > 0L)

            manager.setSleepTimerAfterSong()
            assertEquals(SleepTimerMode.AFTER_SONG, manager.state.value.sleepTimerMode)

            manager.cancelSleepTimer()
            assertEquals(SleepTimerMode.OFF, manager.state.value.sleepTimerMode)
            assertEquals(0L, manager.state.value.sleepTimerRemainingMs)
        } finally {
            manager.release()
        }
    }

    @Test
    fun `YouTubeBrowseParser extractNextContinuationToken finds nextContinuationData and continuationItemRenderer`() {
        val nextContJson = JSONObject(
            """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "continuations": [
                            { "reloadContinuationData": { "continuation": "reload_should_ignore" } },
                            { "nextContinuationData": { "continuation": "page_2_token" } }
                          ]
                        }
                      }
                    }
                  }]
                }
              }
            }
            """.trimIndent()
        )
        assertEquals("page_2_token", YouTubeBrowseParser.extractNextContinuationToken(nextContJson))

        val itemRendererJson = JSONObject(
            """
            {
              "continuationContents": {
                "musicPlaylistShelfContinuation": {
                  "contents": [
                    {
                      "continuationItemRenderer": {
                        "continuationEndpoint": {
                          "continuationCommand": { "token": "page_3_token" }
                        }
                      }
                    }
                  ]
                }
              }
            }
            """.trimIndent()
        )
        assertEquals("page_3_token", YouTubeBrowseParser.extractNextContinuationToken(itemRendererJson))
    }

    @Test
    fun `YouTubeApiService fetchUserLikedSongs paginates continuations to sync all liked tracks in full`() = runTest {
        fun makeLikedItem(idx: Int): String {
            val vid = String.format("vid%08d", idx)
            return """
                {
                  "musicResponsiveListItemRenderer": {
                    "playlistItemData": { "videoId": "$vid" },
                    "flexColumns": [
                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Liked Song $idx" }] } } },
                      { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Artist $idx" }, { "text": " • " }, { "text": "3:15" }] } } }
                    ]
                  }
                }
            """.trimIndent()
        }

        val page1Items = (1..75).joinToString(",") { makeLikedItem(it) }
        val page2Items = (76..135).joinToString(",") { makeLikedItem(it) }

        val page1Json = """
            {
              "contents": {
                "singleColumnBrowseResultsRenderer": {
                  "tabs": [{
                    "tabRenderer": {
                      "content": {
                        "sectionListRenderer": {
                          "contents": [{
                            "musicPlaylistShelfRenderer": {
                              "contents": [$page1Items],
                              "continuations": [{ "nextContinuationData": { "continuation": "vllm_cont_2" } }]
                            }
                          }]
                        }
                      }
                    }
                  }]
                }
              }
            }
        """.trimIndent()

        val page2Json = """
            {
              "continuationContents": {
                "musicPlaylistShelfContinuation": {
                  "contents": [$page2Items]
                }
              }
            }
        """.trimIndent()

        val requestBodies = mutableListOf<String>()
        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val body = req.body?.let { b -> okio.Buffer().apply { b.writeTo(this) }.readUtf8() }.orEmpty()
            requestBodies.add(body)
            val respBody = when {
                req.url.toString().contains("visitor_id") ->
                    """{"responseContext":{"visitorData":"vd_liked"}}"""
                body.contains("vllm_cont_2") -> page2Json
                body.contains("VLLM") -> page1Json
                else -> "{}"
            }
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(respBody.toResponseBody("application/json".toMediaType())).build()
        }.build()

        val service = YouTubeApiService(client = client)
        val session = com.example.data.YtmAccountSession(
            cookieHeader = "SAPISID=abc123; SID=xyz",
            sapisid = "abc123"
        )
        val allLiked = service.fetchUserLikedSongs(sessionOverride = session, maxResults = 2500)
        assertEquals(135, allLiked.size)
        assertEquals("Liked Song 1", allLiked.first().title)
        assertEquals("Liked Song 135", allLiked.last().title)
        assertTrue(requestBodies.any { it.contains("vllm_cont_2") })
    }

    @Test
    fun `YouTubeApiService fetchYouTubeMusicPlaylist paginates continuation tracks for full folder view`() = runTest {
        val page1Json = """
            {
              "header": {
                "musicDetailHeaderRenderer": {
                  "title": { "runs": [{ "text": "Mega Mix" }] }
                }
              },
              "contents": {
                "twoColumnBrowseResultsRenderer": {
                  "secondaryContents": {
                    "sectionListRenderer": {
                      "contents": [{
                        "musicPlaylistShelfRenderer": {
                          "contents": [{
                            "musicResponsiveListItemRenderer": {
                              "playlistItemData": { "videoId": "fHI8X4OXluQ" },
                              "flexColumns": [
                                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Track One" }] } } },
                                { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Artist A" }] } } }
                              ]
                            }
                          }],
                          "continuations": [{ "nextContinuationData": { "continuation": "pl_cont_2" } }]
                        }
                      }]
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val page2Json = """
            {
              "continuationContents": {
                "musicPlaylistShelfContinuation": {
                  "contents": [{
                    "musicResponsiveListItemRenderer": {
                      "playlistItemData": { "videoId": "4NRXx6U8ABQ" },
                      "flexColumns": [
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Track Two" }] } } },
                        { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Artist B" }] } } }
                      ]
                    }
                  }]
                }
              }
            }
        """.trimIndent()

        val client = OkHttpClient.Builder().addInterceptor { chain ->
            val req = chain.request()
            val body = req.body?.let { b -> okio.Buffer().apply { b.writeTo(this) }.readUtf8() }.orEmpty()
            val respBody = when {
                req.url.toString().contains("visitor_id") ->
                    """{"responseContext":{"visitorData":"vd_pl"}}"""
                body.contains("pl_cont_2") -> page2Json
                else -> page1Json
            }
            Response.Builder()
                .request(req).protocol(Protocol.HTTP_1_1).code(200).message("OK")
                .body(respBody.toResponseBody("application/json".toMediaType())).build()
        }.build()

        val service = YouTubeApiService(client = client)
        val fetched = service.fetchYouTubeMusicPlaylist("PLmega123")
        assertEquals("Mega Mix", fetched.title)
        assertEquals(2, fetched.tracks.size)
        assertEquals("yt_fHI8X4OXluQ", fetched.tracks[0].trackId)
        assertEquals("yt_4NRXx6U8ABQ", fetched.tracks[1].trackId)
    }

    @Test
    fun `YouTubeMusicAccountStore persists session and YTM sign-in host allowlist rejects untrusted domains`() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val store = com.example.data.YouTubeMusicAccountStore(context)
        val profile = com.example.data.YtmAccountProfile(
            name = "Xris.ai™",
            handle = "@Xris.ai78",
            email = "vt782174@gmail.com",
            pageId = "1029384756",
            isSelected = true
        )
        val session = com.example.data.YtmAccountSession(
            cookieHeader = "SAPISID=test_sapisid; SID=test_sid",
            sapisid = "test_sapisid",
            pageId = "1029384756",
            activeProfile = profile,
            availableProfiles = listOf(profile),
            linkedFirebaseUid = "uid_1"
        )
        store.saveSession(session, firebaseUid = "uid_1")
        val loaded = store.loadPreferredSession(firebaseUid = "uid_1", firebaseEmail = "vt782174@gmail.com")
        assertNotNull(loaded)
        assertEquals("Xris.ai™", loaded?.activeProfile?.name)
        assertEquals("1029384756", loaded?.pageId)

        assertTrue(com.example.ui.screens.isAllowedYtmSignInUrl("https://music.youtube.com/"))
        assertTrue(com.example.ui.screens.isAllowedYtmSignInUrl("https://accounts.google.com/ServiceLogin"))
        assertFalse(com.example.ui.screens.isAllowedYtmSignInUrl("http://music.youtube.com/"))
        assertFalse(com.example.ui.screens.isAllowedYtmSignInUrl("https://evil.example.com/phish"))
    }
}
