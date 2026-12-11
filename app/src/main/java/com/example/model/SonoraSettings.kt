package com.example.model

enum class GlassStyle(val label: String) {
    SIMPLE("SIMPLE"),
    LIQUID("LIQUID")
}

enum class LyricsRenderMode(val label: String) {
    VERSE("VERSE")
}

enum class LyricsProvider(
    val id: String,
    val displayName: String,
    val description: String
) {
    LRC_RED(
        id = "LRC.RED",
        displayName = "LRC.RED",
        description = "Syllable-by-syllable timings matched from music recordings."
    ),
    BINILYRICS(
        id = "BINILYRICS",
        displayName = "BINILYRICS",
        description = "Fine-grained word timings synced directly on the recording."
    ),
    BETTERLYRICS(
        id = "BETTERLYRICS",
        displayName = "BETTERLYRICS",
        description = "Word-by-word synced timings from extended lyrics catalogues."
    ),
    LYRICSPLUS(
        id = "LYRICSPLUS",
        displayName = "LYRICSPLUS",
        description = "Syllable by syllable timings across community mirrors."
    ),
    UNISON(
        id = "UNISON",
        displayName = "UNISON",
        description = "Lyrics written, timed, and refined by listeners."
    ),
    LRCLIB(
        id = "LRCLIB",
        displayName = "LRCLIB",
        description = "Open-source library of line-synced and plain lyrics."
    ),
    NETEASE(
        id = "NETEASE",
        displayName = "NETEASE",
        description = "Synced LRC timings with broad pop, indie, and global song coverage."
    ),
    KUGOU(
        id = "KUGOU",
        displayName = "KUGOU",
        description = "Timed line lyrics with wide international catalogue coverage."
    ),
    YOUTUBE_CAPTIONS(
        id = "YT_CAPTIONS",
        displayName = "YOUTUBE MUSIC CAPTIONS",
        description = "Timed subtitles and lyric tracks read directly from YouTube Music."
    ),
    LYRICS_OVH(
        id = "LYRICS_OVH",
        displayName = "LYRICS.OVH",
        description = "Broad plain-text lyrics catalog for tracks without timed verses."
    );

    companion object {
        val defaultEnabledIds: Set<String> = entries.map { it.id }.toSet()
    }
}

enum class CoverEffectMode(val label: String) {
    ORIGINAL("ORIGINAL"),
    MONO("MONO"),
    HALFTONE("HALFTONE"),
    ASCII("ASCII"),
    DITHER("DITHER")
}

enum class AppFontStyle(val label: String, val subtitle: String) {
    EDITORIAL(
        label = "SONORA",
        subtitle = "Original editorial mix: Pinyon Script, EB Garamond, Montserrat & JetBrains Mono."
    ),
    NORMAL(
        label = "NORMAL",
        subtitle = "Clean, everyday Inter and Roboto system-style sans-serif."
    ),
    ROBOTICS(
        label = "ROBOTICS",
        subtitle = "Futuristic Orbitron geometric display paired with Share Tech Mono."
    ),
    MODERN(
        label = "MODERN",
        subtitle = "Crisp Outfit rounded headings with Plus Jakarta Sans body text."
    )
}

data class SonoraSettings(
    val musicFolderUris: List<String> = emptyList(),
    val lyricsFolderUri: String? = null,
    val dataSaverEnabled: Boolean = false,
    val crossfadeSeconds: Int = 0,
    val automixEnabled: Boolean = false,
    val hapticsEnabled: Boolean = true,
    val reduceMotion: Boolean = false,
    val fullScreenMode: Boolean = false,
    val glassStyle: GlassStyle = GlassStyle.LIQUID,
    val appFontStyle: AppFontStyle = AppFontStyle.EDITORIAL,
    val timedLyricsEnabled: Boolean = true,
    val allowPlainLyricsFallback: Boolean = true,
    val lyricsRenderMode: LyricsRenderMode = LyricsRenderMode.VERSE,
    val enabledLyricsProviderIds: Set<String> = LyricsProvider.defaultEnabledIds,
    val wordsInLatinLetters: Boolean = true,
    val songVideoEnabled: Boolean = true,
    val coverEffectMode: CoverEffectMode = CoverEffectMode.ORIGINAL,
    val artistAndAlbumArtEnabled: Boolean = true,
    val wordsOnCoverEnabled: Boolean = true,
    val ambientLightEnabled: Boolean = true
) {
    fun isProviderEnabled(provider: LyricsProvider): Boolean =
        enabledLyricsProviderIds.contains(provider.id)

    companion object {
        val CROSSFADE_OPTIONS: List<Int> = listOf(0, 2, 4, 6, 8, 12)
    }
}
