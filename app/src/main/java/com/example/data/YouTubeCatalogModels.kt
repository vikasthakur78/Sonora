package com.example.data

import androidx.compose.runtime.Immutable
import com.example.model.ImportedTrack

enum class YtmCardKind {
    TRACK,
    VIDEO,
    ALBUM,
    PLAYLIST,
    ARTIST,
    MOOD_CATEGORY,
    PODCAST
}

@Immutable
data class YtmHomeChip(
    val title: String,
    val params: String,
    val isSelected: Boolean = false
)

@Immutable
data class YtmCountryOption(
    val code: String,
    val name: String
)

@Immutable
data class YtmBrowseCard(
    val id: String,
    val title: String,
    val subtitle: String,
    val artworkUrl: String,
    val browseId: String? = null,
    val browseParams: String? = null,
    val videoId: String? = null,
    val kind: YtmCardKind = YtmCardKind.ALBUM,
    val accentColorHex: Long? = null
) {
    fun toImportedTrackOrNull(): ImportedTrack? {
        val vid = videoId?.takeIf { it.isNotBlank() } ?: return null
        return ImportedTrack(
            trackId = "yt_$vid",
            sourcePlatform = "YOUTUBE",
            title = title,
            artist = subtitle.ifBlank { "YouTube Music" },
            album = "YouTube Music",
            artworkUrl = artworkUrl.ifBlank { "https://i.ytimg.com/vi/$vid/hqdefault.jpg" },
            externalUrl = "https://music.youtube.com/watch?v=$vid",
            durationMs = 180_000L
        )
    }
}

@Immutable
data class YtmShelf(
    val title: String,
    val strapline: String? = null,
    val tracks: List<ImportedTrack> = emptyList(),
    val cards: List<YtmBrowseCard> = emptyList(),
    val browseId: String? = null,
    val browseParams: String? = null
)

@Immutable
data class YtmHomeResponse(
    val chips: List<YtmHomeChip> = emptyList(),
    val shelves: List<YtmShelf> = emptyList(),
    val tracks: List<ImportedTrack> = emptyList(),
    val selectedChipParams: String? = null,
    val detectedCountryCode: String = "US"
)

@Immutable
data class YtmExplorePage(
    val title: String,
    val browseId: String,
    val shelves: List<YtmShelf> = emptyList(),
    val countries: List<YtmCountryOption> = emptyList(),
    val selectedCountryCode: String = "ZZ"
)

@Immutable
data class YtmDetailPage(
    val browseId: String,
    val kind: YtmCardKind,
    val title: String,
    val subtitle: String,
    val description: String? = null,
    val artworkUrl: String = "",
    val audienceOrStats: String? = null,
    val radioPlaylistId: String? = null,
    val tracks: List<ImportedTrack> = emptyList(),
    val shelves: List<YtmShelf> = emptyList()
)

object RefusedLocaleGuard {
    private val REFUSED_LANGUAGES = setOf(
        "yi", "ji", "sat", "mni", "ckb", "ks", "sd", "doi", "kok", "mai", "brx", ""
    )
    private val REFUSED_COUNTRIES = setOf(
        "CN", "IR", "AF", "KP", "CU", "SY", "SD", "MM", "XK", "419", ""
    )

    fun sanitizeLanguage(hl: String?): String {
        val code = hl?.trim()?.lowercase().orEmpty()
        return if (code in REFUSED_LANGUAGES) "en" else code
    }

    fun sanitizeCountry(gl: String?): String {
        val code = gl?.trim()?.uppercase().orEmpty()
        return if (code in REFUSED_COUNTRIES) "US" else code
    }
}

@Immutable
data class YtmAccountProfile(
    val name: String,
    val handle: String = "",
    val email: String = "",
    val avatarUrl: String = "",
    val pageId: String? = null,
    val authUser: String = "0",
    val isSelected: Boolean = false
)

@Immutable
data class YtmAccountSession(
    val cookieHeader: String = "",
    val sapisid: String = "",
    val pageId: String? = null,
    val authUser: String = "0",
    val activeProfile: YtmAccountProfile? = null,
    val availableProfiles: List<YtmAccountProfile> = emptyList(),
    val linkedFirebaseUid: String = "",
    val updatedAtMs: Long = 0L
) {
    val isSignedIn: Boolean
        get() = cookieHeader.isNotBlank() && sapisid.isNotBlank()
}
