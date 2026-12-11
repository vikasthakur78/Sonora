package com.example.data

import okhttp3.OkHttpClient
import java.util.concurrent.TimeUnit

class AudioStreamResolver(
    @Suppress("unused")
    private val client: OkHttpClient = OkHttpClient.Builder()
        .connectTimeout(8, TimeUnit.SECONDS)
        .readTimeout(10, TimeUnit.SECONDS)
        .build()
) {
    internal fun buildSearchQueries(rawTitle: String, rawArtist: String): List<String> {
        val cleanedTitle = rawTitle
            .replace(BRACKET_NOISE_REGEX, " ")
            .replace(VIDEO_NOISE_REGEX, " ")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim(' ', '-', '–', '—', '|')

        val cleanedArtist = rawArtist
            .replace(ARTIST_NOISE_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim()
            .takeIf {
                it.isNotEmpty() &&
                    !it.equals("YouTube Artist", ignoreCase = true) &&
                    !it.equals("Spotify Artist", ignoreCase = true)
            } ?: ""

        val queries = linkedSetOf<String>()

        fun appendCandidate(titlePart: String) {
            if (titlePart.isBlank()) return
            val hasDashPair = titlePart.contains(" - ") || titlePart.contains(" – ")
            val artistAlreadyInTitle = cleanedArtist.isNotEmpty() &&
                titlePart.contains(cleanedArtist, ignoreCase = true)

            if (hasDashPair || cleanedArtist.isEmpty() || artistAlreadyInTitle) {
                queries.add(titlePart)
            } else {
                queries.add("$cleanedArtist $titlePart".trim())
            }
        }

        appendCandidate(cleanedTitle)

        val primaryTitle = cleanedTitle
            .substringBefore('|')
            .substringBefore("//")
            .trim(' ', '-', '–', '—', '|')
        if (primaryTitle.isNotBlank() && primaryTitle != cleanedTitle) {
            appendCandidate(primaryTitle)
        }

        val withoutFeat = primaryTitle
            .replace(FEAT_REGEX, "")
            .replace(MULTI_SPACE_REGEX, " ")
            .trim(' ', '-', '–', '—', '|')
        appendCandidate(withoutFeat)

        if (queries.isEmpty() && rawTitle.isNotBlank()) {
            queries.add(rawTitle.trim())
        }
        return queries.toList()
    }

    private companion object {
        val BRACKET_NOISE_REGEX = Regex("\\[[^\\]]*]|\\([^)]*\\)")
        val VIDEO_NOISE_REGEX = Regex(
            "(?i)\\b(official|music|video|audio|lyrics?|lyric|hd|4k|uhd|remaster(ed)?|visualizer|live|mv|hq)\\b"
        )
        val ARTIST_NOISE_REGEX = Regex("(?i)(vevo|-?\\s*topic|official)$")
        val FEAT_REGEX = Regex("(?i)\\b(ft\\.?|feat\\.?|featuring)\\b.*$")
        val MULTI_SPACE_REGEX = Regex("\\s+")
    }
}
