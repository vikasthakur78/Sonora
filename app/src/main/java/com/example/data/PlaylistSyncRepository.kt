package com.example.data

import android.content.Context
import com.example.R
import com.example.model.FetchedExternalPlaylist
import com.example.model.ImportedTrack
import com.example.model.LikedTrack
import com.example.model.SyncStatus
import com.example.model.SyncedPlaylist
import com.example.model.UserProfile
import com.google.firebase.Firebase
import com.google.firebase.auth.FirebaseAuth
import com.google.firebase.auth.auth
import com.google.firebase.firestore.DocumentSnapshot
import com.google.firebase.firestore.FieldValue
import com.google.firebase.firestore.FirebaseFirestore
import com.google.firebase.firestore.FirebaseFirestoreException
import com.google.firebase.firestore.MetadataChanges
import com.google.firebase.firestore.snapshots
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.tasks.await

class PlaylistSyncRepository(
    private val db: FirebaseFirestore,
    private val auth: FirebaseAuth = Firebase.auth
) {
    constructor(context: Context) : this(
        FirebaseFirestore.getInstance(
            context.applicationContext.getString(R.string.firestore_database_id)
        )
    )

    private fun requireSignedInUser(expectedUserId: String): String {
        val uid = auth.currentUser?.uid
            ?: throw IllegalStateException("User must be signed in with Google before syncing.")
        check(uid == expectedUserId) { "Active user changed; refusing cross-user Firestore operation." }
        return uid
    }

    fun observeUserProfile(userId: String): Flow<UserProfile?> = flow {
        val uid = requireSignedInUser(userId)
        val path = "users/$uid"
        db.collection("users").document(uid)
            .snapshots()
            .map { snapshot ->
                if (snapshot.exists()) {
                    snapshot.toObject(
                        UserProfile::class.java,
                        DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                    )
                } else null
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.GET, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun ensureUserProfile(
        userId: String,
        displayName: String,
        photoUrl: String?
    ): Result<Unit> {
        val path = "users/$userId"
        return try {
            val uid = requireSignedInUser(userId)
            val docRef = db.collection("users").document(uid)
            val existingSnap = docRef.get().await()
            val safeName = displayName.trim().ifBlank { "Sonora Listener" }.take(80)
            val safePhoto = photoUrl?.trim()?.takeIf { it.isNotEmpty() && it.length <= 500 }

            if (!existingSnap.exists()) {
                val payload = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "displayName" to safeName,
                    "offlineModeEnabled" to false,
                    "createdAt" to FieldValue.serverTimestamp(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
                if (safePhoto != null) {
                    payload["photoUrl"] = safePhoto
                }
                docRef.set(payload).await()
            } else {
                val prevName = existingSnap.getString("displayName").orEmpty()
                val prevPhoto = existingSnap.getString("photoUrl")
                val needsNameUpdate = prevName != safeName
                val needsPhotoUpdate = safePhoto != null && prevPhoto != safePhoto
                if (needsNameUpdate || needsPhotoUpdate) {
                    val updates = mutableMapOf<String, Any>(
                        "displayName" to safeName,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                    if (safePhoto != null) {
                        updates["photoUrl"] = safePhoto
                    }
                    docRef.update(updates).await()
                }
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }

    suspend fun updateUserProfile(
        userId: String,
        displayName: String,
        photoUrl: String?
    ): Result<Unit> = ensureUserProfile(userId, displayName, photoUrl)

    fun observePlaylistsWithSyncState(userId: String): Flow<Pair<List<SyncedPlaylist>, SyncStatus>> = flow {
        val uid = requireSignedInUser(userId)
        val path = "users/$uid/playlists"
        db.collection("users").document(uid).collection("playlists")
            .snapshots(MetadataChanges.INCLUDE)
            .map { snapshot ->
                val playlists = snapshot.toObjects(
                    SyncedPlaylist::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.updatedAt ?: it.createdAt }
                val syncStatus = when {
                    snapshot.metadata.hasPendingWrites() -> SyncStatus.SYNCING
                    snapshot.metadata.isFromCache -> SyncStatus.OFFLINE_CACHE
                    else -> SyncStatus.LIVE_SYNCED
                }
                playlists to syncStatus
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    fun observeImportedTracks(userId: String): Flow<Map<String, ImportedTrack>> = flow {
        val uid = requireSignedInUser(userId)
        val path = "users/$uid/importedTracks"
        db.collection("users").document(uid).collection("importedTracks")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    ImportedTrack::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).associateBy { it.trackId }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun importExternalPlaylist(
        userId: String,
        fetched: FetchedExternalPlaylist
    ): Result<String> {
        val basePath = "users/$userId/playlists"
        return try {
            val uid = requireSignedInUser(userId)
            val safeTitle = fetched.title.trim().ifBlank { "Imported Playlist" }.take(80)
            val safeDesc = fetched.description.trim().take(200)
            val coverKey = if (fetched.platform == "SPOTIFY") "cyber_echo" else "midnight_bloom"
            val boundedTracks = fetched.tracks.distinctBy { it.trackId }.take(100)

            // Batch write imported track metadata (max 500 ops per batch; <=100 tracks fits cleanly)
            val batch = db.batch()
            val importedCol = db.collection("users").document(uid).collection("importedTracks")
            for (track in boundedTracks) {
                val trackDoc = importedCol.document(track.trackId)
                val trackMap = mutableMapOf<String, Any>(
                    "userId" to uid,
                    "trackId" to track.trackId,
                    "sourcePlatform" to track.sourcePlatform,
                    "title" to track.title.take(160),
                    "artist" to track.artist.take(160),
                    "album" to track.album.take(160),
                    "artworkUrl" to track.artworkUrl.take(500),
                    "externalUrl" to track.externalUrl.take(500),
                    "durationMs" to track.durationMs.coerceIn(0L, 36_000_000L),
                    "createdAt" to FieldValue.serverTimestamp()
                )
                track.previewUrl?.takeIf { it.isNotBlank() && it.length <= 500 }?.let {
                    trackMap["previewUrl"] = it
                }
                batch.set(trackDoc, trackMap)
            }

            val playlistRef = db.collection("users").document(uid).collection("playlists").document()
            val trackIds = boundedTracks.map { it.trackId }
            val playlistMap = mutableMapOf<String, Any>(
                "userId" to uid,
                "title" to safeTitle,
                "description" to safeDesc,
                "coverKey" to coverKey,
                "trackIds" to trackIds,
                "trackCount" to trackIds.size.toLong(),
                "sourcePlatform" to fetched.platform,
                "sourceUrl" to fetched.sourceUrl.take(500),
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            fetched.artworkUrl?.takeIf { it.isNotBlank() && it.length <= 500 }?.let {
                playlistMap["artworkUrl"] = it
            }
            batch.set(playlistRef, playlistMap)
            batch.commit().await()
            Result.success(playlistRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun createPlaylist(
        userId: String,
        title: String,
        description: String,
        coverKey: String,
        initialTrack: ImportedTrack? = null
    ): Result<String> {
        val basePath = "users/$userId/playlists"
        return try {
            val uid = requireSignedInUser(userId)
            val safeTitle = title.trim().take(80)
            require(safeTitle.isNotEmpty()) { "Playlist title cannot be empty." }
            val safeDescription = description.trim().take(200)
            val safeCover = coverKey.trim().ifBlank { "midnight_bloom" }.take(60)
            val boundedTracks = if (initialTrack != null) listOf(initialTrack.trackId) else emptyList()

            val batch = db.batch()
            if (initialTrack != null) {
                val trackDoc = db.collection("users").document(uid)
                    .collection("importedTracks").document(initialTrack.trackId)
                batch.set(trackDoc, importedTrackPayload(uid, initialTrack))
            }

            val docRef = db.collection("users").document(uid).collection("playlists").document()
            val payload = mapOf(
                "userId" to uid,
                "title" to safeTitle,
                "description" to safeDescription,
                "coverKey" to safeCover,
                "trackIds" to boundedTracks,
                "trackCount" to boundedTracks.size.toLong(),
                "sourcePlatform" to "SONORA",
                "createdAt" to FieldValue.serverTimestamp(),
                "updatedAt" to FieldValue.serverTimestamp()
            )
            batch.set(docRef, payload)
            batch.commit().await()
            Result.success(docRef.id)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.CREATE, basePath)
            Result.failure(e)
        }
    }

    suspend fun renamePlaylist(
        userId: String,
        playlistId: String,
        title: String,
        description: String
    ): Result<Unit> {
        val path = "users/$userId/playlists/$playlistId"
        return try {
            val uid = requireSignedInUser(userId)
            require(playlistId.isNotBlank()) { "Playlist ID required." }
            val safeTitle = title.trim().take(80)
            require(safeTitle.isNotEmpty()) { "Playlist title cannot be empty." }
            val safeDesc = description.trim().take(200)
            db.collection("users").document(uid).collection("playlists").document(playlistId)
                .update(
                    mapOf(
                        "title" to safeTitle,
                        "description" to safeDesc,
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun updatePlaylistTracks(
        userId: String,
        playlistId: String,
        updatedTrackIds: List<String>
    ): Result<Unit> {
        val path = "users/$userId/playlists/$playlistId"
        return try {
            val uid = requireSignedInUser(userId)
            require(playlistId.isNotBlank()) { "Playlist ID required." }
            val bounded = updatedTrackIds.distinct().take(100)
            db.collection("users").document(uid).collection("playlists").document(playlistId)
                .update(
                    mapOf(
                        "trackIds" to bounded,
                        "trackCount" to bounded.size.toLong(),
                        "updatedAt" to FieldValue.serverTimestamp()
                    )
                )
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    suspend fun deletePlaylist(userId: String, playlistId: String): Result<Unit> {
        val path = "users/$userId/playlists/$playlistId"
        return try {
            val uid = requireSignedInUser(userId)
            require(playlistId.isNotBlank()) { "Playlist ID required." }
            db.collection("users").document(uid).collection("playlists").document(playlistId)
                .delete()
                .await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.DELETE, path)
            Result.failure(e)
        }
    }

    fun observeLikedTracks(userId: String): Flow<List<LikedTrack>> = flow {
        val uid = requireSignedInUser(userId)
        val path = "users/$uid/likedTracks"
        db.collection("users").document(uid).collection("likedTracks")
            .snapshots()
            .map { snapshot ->
                snapshot.toObjects(
                    LikedTrack::class.java,
                    DocumentSnapshot.ServerTimestampBehavior.ESTIMATE
                ).sortedByDescending { it.createdAt }
            }
            .catch { error ->
                val firestoreError = generateSequence(error) { it.cause }
                    .filterIsInstance<FirebaseFirestoreException>()
                    .firstOrNull()
                if (firestoreError == null && error is CancellationException) throw error
                val toLog = firestoreError ?: (error as? Exception)
                if (toLog != null && auth.currentUser?.uid == uid) {
                    handleFirestoreError(toLog, OperationType.LIST, path)
                }
                throw error
            }
            .collect { emit(it) }
    }

    suspend fun addTrackToPlaylist(
        userId: String,
        playlistId: String,
        updatedTrackIds: List<String>,
        track: ImportedTrack
    ): Result<Unit> {
        val path = "users/$userId/playlists/$playlistId"
        return try {
            val uid = requireSignedInUser(userId)
            require(playlistId.isNotBlank()) { "Playlist ID required." }
            val bounded = updatedTrackIds.distinct().take(100)
            val batch = db.batch()
            val trackDoc = db.collection("users").document(uid)
                .collection("importedTracks").document(track.trackId)
            batch.set(trackDoc, importedTrackPayload(uid, track))

            val playlistDoc = db.collection("users").document(uid)
                .collection("playlists").document(playlistId)
            batch.update(
                playlistDoc,
                mapOf(
                    "trackIds" to bounded,
                    "trackCount" to bounded.size.toLong(),
                    "updatedAt" to FieldValue.serverTimestamp()
                )
            )
            batch.commit().await()
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.UPDATE, path)
            Result.failure(e)
        }
    }

    private fun importedTrackPayload(uid: String, track: ImportedTrack): MutableMap<String, Any> {
        val trackMap = mutableMapOf<String, Any>(
            "userId" to uid,
            "trackId" to track.trackId.take(100),
            "sourcePlatform" to track.sourcePlatform.ifBlank { "YOUTUBE" },
            "title" to track.title.ifBlank { "Untitled Track" }.take(160),
            "artist" to track.artist.ifBlank { "YouTube Artist" }.take(160),
            "album" to track.album.take(160),
            "artworkUrl" to track.artworkUrl.take(500),
            "externalUrl" to track.externalUrl.ifBlank { "https://music.youtube.com/watch?v=${track.trackId.removePrefix("yt_")}" }.take(500),
            "durationMs" to track.durationMs.coerceIn(0L, 36_000_000L),
            "createdAt" to FieldValue.serverTimestamp()
        )
        track.previewUrl?.takeIf { it.isNotBlank() && it.length <= 500 }?.let {
            trackMap["previewUrl"] = it
        }
        return trackMap
    }

    suspend fun toggleLikeTrack(
        userId: String,
        track: ImportedTrack,
        currentlyLiked: Boolean
    ): Result<Unit> {
        val path = "users/$userId/likedTracks/${track.trackId}"
        return try {
            val uid = requireSignedInUser(userId)
            val safeId = track.trackId.take(64)
            val docRef = db.collection("users").document(uid).collection("likedTracks").document(safeId)
            if (currentlyLiked) {
                docRef.delete().await()
            } else {
                val safeTitle = track.title.trim().ifBlank { "Untitled Track" }.take(100)
                val safeArtist = track.artist.trim().ifBlank { "YouTube Artist" }.take(100)
                val safeAlbum = track.album.trim().ifBlank { "YouTube Music" }.take(100)
                val safeDuration = track.durationMs.coerceIn(1L, 3_600_000L)
                val payload = mapOf(
                    "userId" to uid,
                    "trackId" to safeId,
                    "title" to safeTitle,
                    "artist" to safeArtist,
                    "album" to safeAlbum,
                    "coverKey" to "midnight_bloom",
                    "durationMs" to safeDuration,
                    "createdAt" to FieldValue.serverTimestamp()
                )
                docRef.set(payload).await()
            }
            Result.success(Unit)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            handleFirestoreError(e, OperationType.WRITE, path)
            Result.failure(e)
        }
    }
}
