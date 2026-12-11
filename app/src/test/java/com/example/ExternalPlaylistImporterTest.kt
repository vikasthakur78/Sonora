package com.example

import com.example.data.AudioStreamResolver
import com.example.data.ExternalPlaylistImporter
import com.example.model.ExternalPlatform
import com.example.model.ImportedTrack
import kotlinx.coroutines.test.runTest
import okhttp3.Interceptor
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Protocol
import okhttp3.Response
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [36])
class ExternalPlaylistImporterTest {

    private fun clientWithRoutes(bodyByHostContains: Map<String, String>): OkHttpClient {
        val interceptor = Interceptor { chain ->
            val request = chain.request()
            val url = request.url.toString()
            val body = bodyByHostContains.entries.firstOrNull { url.contains(it.key) }?.value
                ?: return@Interceptor Response.Builder()
                    .request(request)
                    .protocol(Protocol.HTTP_1_1)
                    .code(404)
                    .message("Not Found")
                    .body("".toResponseBody("text/plain".toMediaType()))
                    .build()

            val mime = if (url.contains("itunes.apple.com")) "application/json" else "text/html"
            Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(200)
                .message("OK")
                .body(body.toResponseBody(mime.toMediaType()))
                .build()
        }
        return OkHttpClient.Builder().addInterceptor(interceptor).build()
    }

    @Test
    fun `parses spotify playlist embed html`() = runTest {
        val spotifyHtml = """
            <html><body>
            <script id="__NEXT_DATA__" type="application/json">{
              "props": {
                "pageProps": {
                  "state": {
                    "data": {
                      "entity": {
                        "name": "Late Night Drives",
                        "coverArt": { "sources": [{ "url": "https://i.scdn.co/image/cover123" }] },
                        "trackList": [
                          {
                            "uri": "spotify:track:4uLU6hMCjMI75M1A2tKUQC",
                            "title": "Midnight City",
                            "subtitle": "M83\u00A0Anthony Gonzalez",
                            "duration": 243000,
                            "audioPreview": { "url": "https://p.scdn.co/mp3-preview/abc123" }
                          }
                        ]
                      }
                    }
                  }
                }
              }
            }</script>
            </body></html>
        """.trimIndent()

        val importer = ExternalPlaylistImporter(
            clientWithRoutes(mapOf("open.spotify.com/embed/playlist/" to spotifyHtml))
        )
        val result = importer.importFromInput(
            "https://open.spotify.com/playlist/37i9dQZF1DXcBWIGoYBM5M?si=xyz",
            ExternalPlatform.AUTO
        )

        assertTrue(result.isSuccess)
        val playlist = result.getOrThrow()
        assertEquals("SPOTIFY", playlist.platform)
        assertEquals("Late Night Drives", playlist.title)
        assertEquals("https://i.scdn.co/image/cover123", playlist.artworkUrl)
        assertEquals(1, playlist.tracks.size)
        assertEquals("Midnight City", playlist.tracks[0].title)
        assertEquals("M83 Anthony Gonzalez", playlist.tracks[0].artist)
        assertEquals(null, playlist.tracks[0].previewUrl)
    }

    @Test
    fun `parses youtube playlist lockupViewModel html and enriches audio stream`() = runTest {
        val youtubeHtml = """
            <html><body><script>var ytInitialData = {
              "metadata": {
                "playlistMetadataRenderer": { "title": "Synthwave Focus" }
              },
              "contents": {
                "items": [
                  {
                    "lockupViewModel": {
                      "contentId": "dQw4w9WgXcQ",
                      "contentImage": {
                        "thumbnailViewModel": {
                          "image": { "sources": [{ "url": "https://i.ytimg.com/vi/dQw4w9WgXcQ/hqdefault.jpg" }] },
                          "overlays": [
                            {
                              "thumbnailBottomOverlayViewModel": {
                                "badges": [{ "thumbnailBadgeViewModel": { "text": "3:33" } }]
                              }
                            }
                          ]
                        }
                      },
                      "metadata": {
                        "lockupMetadataViewModel": {
                          "title": { "content": "Neon Horizon (Official Music Video) [4K]" },
                          "metadata": {
                            "contentMetadataViewModel": {
                              "metadataRows": [
                                { "metadataParts": [{ "text": { "content": "Kairo PulseVEVO" } }] }
                              ]
                            }
                          }
                        }
                      }
                    }
                  }
                ]
              }
            };</script></body></html>
        """.trimIndent()
        val itunesJson = """
            {
              "resultCount": 1,
              "results": [
                {
                  "trackName": "Neon Horizon",
                  "previewUrl": "https://audio-ssl.itunes.apple.com/itunes-assets/neon.m4a"
                }
              ]
            }
        """.trimIndent()

        val client = clientWithRoutes(
            mapOf(
                "music.youtube.com/playlist?list=" to youtubeHtml,
                "itunes.apple.com/search" to itunesJson
            )
        )
        val importer = ExternalPlaylistImporter(client, AudioStreamResolver(client))
        val result = importer.importFromInput(
            "https://music.youtube.com/playlist?list=PL1234567890ABCDEF",
            ExternalPlatform.AUTO
        )

        assertTrue(result.isSuccess)
        val playlist = result.getOrThrow()
        assertEquals("YOUTUBE", playlist.platform)
        assertEquals("Synthwave Focus", playlist.title)
        assertEquals(1, playlist.tracks.size)
        assertEquals("yt_dQw4w9WgXcQ", playlist.tracks[0].trackId)
        assertEquals(null, playlist.tracks[0].previewUrl)
        assertEquals(213_000L, playlist.tracks[0].durationMs)
    }

    @Test
    fun `cleans noisy youtube titles for stream lookup`() = runTest {
        val resolver = AudioStreamResolver(clientWithRoutes(emptyMap()))
        val queries = resolver.buildSearchQueries(
            rawTitle = "Daft Punk - Instant Crush (Video) ft. Julian Casablancas",
            rawArtist = "Daft PunkVEVO"
        )
        assertTrue(queries.contains("Daft Punk - Instant Crush ft. Julian Casablancas"))
        assertTrue(queries.contains("Daft Punk - Instant Crush"))
    }

    @Test
    fun `rejects unrecognized url input`() = runTest {
        val importer = ExternalPlaylistImporter(clientWithRoutes(emptyMap()))
        val result = importer.importFromInput("not a playlist link", ExternalPlatform.AUTO)
        assertTrue(result.isFailure)
    }

    @Test
    fun `resolves full track youtube music candidates for spotify track`() = runTest {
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
                                    },
                                    {
                                      "musicResponsiveListItemRenderer": {
                                        "playlistItemData": { "videoId": "4NRXx6U8ABQ" },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Blinding Lights" }] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "The Weeknd" }, { "text": " • " }, { "text": "After Hours" }, { "text": " • " }, { "text": "3:21" }] } } }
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
        val client = clientWithRoutes(mapOf("music.youtube.com/youtubei/v1/search" to ytmSearchJson))
        val resolver = com.example.data.FullTrackVideoResolver(client)

        val candidates = resolver.resolveCandidates(
            ImportedTrack(
                trackId = "sp_01",
                title = "Blinding Lights",
                artist = "The Weeknd",
                album = "After Hours",
                durationMs = 200_000L,
                artworkUrl = "",
                previewUrl = "https://p.scdn.co/mp3-preview/sample",
                externalUrl = "https://open.spotify.com/track/0VjIjW4GlUZAMYd2vXMi3b",
                sourcePlatform = "SPOTIFY"
            )
        )

        assertEquals(listOf("fHI8X4OXluQ", "4NRXx6U8ABQ"), candidates)
    }

    @Test
    fun `extracts direct youtube id first for youtube music track`() = runTest {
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
                                        "playlistItemData": { "videoId": "backupId123" },
                                        "flexColumns": [
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Never Gonna Give You Up" }] } } },
                                          { "musicResponsiveListItemFlexColumnRenderer": { "text": { "runs": [{ "text": "Rick Astley" }, { "text": " • " }, { "text": "3:33" }] } } }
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
        val client = clientWithRoutes(mapOf("music.youtube.com/youtubei/v1/search" to ytmSearchJson))
        val resolver = com.example.data.FullTrackVideoResolver(client)

        val candidates = resolver.resolveCandidates(
            ImportedTrack(
                trackId = "yt_dQw4w9WgXcQ",
                title = "Never Gonna Give You Up",
                artist = "Rick Astley",
                album = "YouTube Music",
                durationMs = 213_000L,
                artworkUrl = "",
                previewUrl = null,
                externalUrl = "https://music.youtube.com/watch?v=dQw4w9WgXcQ",
                sourcePlatform = "YOUTUBE"
            )
        )

        assertEquals("dQw4w9WgXcQ", candidates.first())
        assertTrue(candidates.contains("backupId123"))
    }
}
