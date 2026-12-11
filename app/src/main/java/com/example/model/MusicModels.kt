package com.example.model

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfile(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val photoUrl: String? = null,
    val offlineModeEnabled: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SyncedPlaylist(
    @DocumentId val id: String = "",
    val userId: String = "",
    val title: String = "",
    val description: String = "",
    val coverKey: String = "midnight_bloom",
    val trackIds: List<String> = emptyList(),
    val trackCount: Long = 0L,
    val sourcePlatform: String? = null,
    val sourceUrl: String? = null,
    val artworkUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ImportedTrack(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val sourcePlatform: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val artworkUrl: String = "",
    val externalUrl: String = "",
    val previewUrl: String? = null,
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class LikedTrack(
    @DocumentId val id: String = "",
    val userId: String = "",
    val trackId: String = "",
    val title: String = "",
    val artist: String = "",
    val album: String = "",
    val coverKey: String = "midnight_bloom",
    val durationMs: Long = 0L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toImportedTrack(): ImportedTrack {
        val isSpotify = trackId.startsWith("sp_")
        val rawId = trackId.removePrefix("yt_").removePrefix("sp_")
        val art = if (isSpotify) "" else "https://i.ytimg.com/vi/$rawId/hqdefault.jpg"
        val url = if (isSpotify) {
            "https://open.spotify.com/track/$rawId"
        } else {
            "https://music.youtube.com/watch?v=$rawId"
        }
        return ImportedTrack(
            id = id,
            userId = userId,
            trackId = trackId,
            sourcePlatform = if (isSpotify) "SPOTIFY" else "YOUTUBE",
            title = title,
            artist = artist,
            album = album,
            artworkUrl = art,
            externalUrl = url,
            previewUrl = null,
            durationMs = durationMs
        )
    }
}

data class YouTubePlaylistPreview(
    val playlistId: String,
    val title: String,
    val channelTitle: String,
    val description: String,
    val artworkUrl: String
)

enum class ExternalPlatform {
    AUTO,
    YOUTUBE,
    SPOTIFY
}

data class FetchedExternalPlaylist(
    val platform: String,
    val title: String,
    val description: String,
    val sourceUrl: String,
    val artworkUrl: String?,
    val tracks: List<ImportedTrack>
)

enum class SyncStatus {
    LIVE_SYNCED,
    SYNCING,
    OFFLINE_CACHE
}

sealed interface UiState<out T> {
    data object Loading : UiState<Nothing>
    data class Success<T>(val data: T) : UiState<T>
    data class Error(val message: String) : UiState<Nothing>
}
