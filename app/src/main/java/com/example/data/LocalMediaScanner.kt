package com.example.data

import android.content.Context
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.DocumentsContract
import android.provider.OpenableColumns
import com.example.model.ImportedTrack
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlin.math.abs

object LocalMediaScanner {
    private val AUDIO_EXTENSIONS = setOf("mp3", "flac", "m4a", "aac", "wav", "ogg", "opus")

    suspend fun scanFolders(
        context: Context,
        folderUris: List<String>
    ): List<ImportedTrack> = withContext(Dispatchers.IO) {
        if (folderUris.isEmpty()) return@withContext emptyList()
        val seenIds = hashSetOf<String>()
        val results = mutableListOf<ImportedTrack>()

        for (rawUri in folderUris) {
            val treeUri = runCatching { Uri.parse(rawUri) }.getOrNull() ?: continue
            scanTree(context, treeUri, seenIds, results)
        }
        results.sortedBy { it.title.lowercase() }
    }

    private fun scanTree(
        context: Context,
        treeUri: Uri,
        seenIds: MutableSet<String>,
        out: MutableList<ImportedTrack>
    ) {
        runCatching {
            val rootDocId = DocumentsContract.getTreeDocumentId(treeUri)
            scanDirectory(context, treeUri, rootDocId, depth = 0, seenIds = seenIds, out = out)
        }
    }

    private fun scanDirectory(
        context: Context,
        treeUri: Uri,
        parentDocId: String,
        depth: Int,
        seenIds: MutableSet<String>,
        out: MutableList<ImportedTrack>
    ) {
        if (depth > 3 || out.size >= 300) return
        val childrenUri = DocumentsContract.buildChildDocumentsUriUsingTree(treeUri, parentDocId)
        val projection = arrayOf(
            DocumentsContract.Document.COLUMN_DOCUMENT_ID,
            DocumentsContract.Document.COLUMN_DISPLAY_NAME,
            DocumentsContract.Document.COLUMN_MIME_TYPE
        )

        context.contentResolver.query(childrenUri, projection, null, null, null)?.use { cursor ->
            val idCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DOCUMENT_ID)
            val nameCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_DISPLAY_NAME)
            val mimeCol = cursor.getColumnIndex(DocumentsContract.Document.COLUMN_MIME_TYPE)

            while (cursor.moveToNext() && out.size < 300) {
                val docId = if (idCol >= 0) cursor.getString(idCol).orEmpty() else continue
                val name = if (nameCol >= 0) cursor.getString(nameCol).orEmpty() else continue
                val mime = if (mimeCol >= 0) cursor.getString(mimeCol).orEmpty() else ""

                if (mime == DocumentsContract.Document.MIME_TYPE_DIR) {
                    scanDirectory(context, treeUri, docId, depth + 1, seenIds, out)
                    continue
                }

                val ext = name.substringAfterLast('.', "").lowercase()
                val isAudio = mime.startsWith("audio/", ignoreCase = true) || AUDIO_EXTENSIONS.contains(ext)
                if (!isAudio) continue

                val docUri = DocumentsContract.buildDocumentUriUsingTree(treeUri, docId)
                val uriStr = docUri.toString()
                val trackId = "local_${abs(uriStr.hashCode())}"
                if (!seenIds.add(trackId)) continue

                val meta = extractAudioMetadata(context, docUri, fallbackFilename = name)
                out.add(
                    ImportedTrack(
                        trackId = trackId,
                        title = meta.title,
                        artist = meta.artist,
                        album = meta.album,
                        durationMs = meta.durationMs,
                        artworkUrl = "",
                        previewUrl = uriStr,
                        externalUrl = uriStr,
                        sourcePlatform = "LOCAL"
                    )
                )
            }
        }
    }

    private data class LocalAudioMeta(
        val title: String,
        val artist: String,
        val album: String,
        val durationMs: Long
    )

    private fun extractAudioMetadata(
        context: Context,
        uri: Uri,
        fallbackFilename: String
    ): LocalAudioMeta {
        val fallbackTitle = fallbackFilename.substringBeforeLast('.').ifBlank { "Unknown Track" }
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(context, uri)
            val title = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_TITLE)
                ?.trim()?.takeIf { it.isNotEmpty() } ?: fallbackTitle
            val artist = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ARTIST)
                ?.trim()?.takeIf { it.isNotEmpty() } ?: "On This Phone"
            val album = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_ALBUM)
                ?.trim()?.takeIf { it.isNotEmpty() } ?: "Local Folder"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull()?.coerceAtLeast(0L) ?: 0L
            LocalAudioMeta(title = title, artist = artist, album = album, durationMs = durationMs)
        } catch (_: Exception) {
            LocalAudioMeta(
                title = fallbackTitle,
                artist = "On This Phone",
                album = "Local Folder",
                durationMs = 0L
            )
        } finally {
            runCatching { retriever.release() }
        }
    }

    suspend fun resolveSingleAudioTrack(
        context: Context,
        uri: Uri
    ): ImportedTrack = withContext(Dispatchers.IO) {
        val displayName = runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME),
                null,
                null,
                null
            )?.use { cursor ->
                val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && cursor.moveToFirst()) cursor.getString(idx) else null
            }
        }.getOrNull()
            ?: uri.lastPathSegment?.substringAfterLast('/')
            ?: "Local Track"

        val meta = extractAudioMetadata(context, uri, fallbackFilename = displayName)
        val uriStr = uri.toString()
        ImportedTrack(
            trackId = "local_${abs(uriStr.hashCode())}",
            title = meta.title,
            artist = meta.artist,
            album = meta.album,
            durationMs = meta.durationMs,
            artworkUrl = "",
            previewUrl = uriStr,
            externalUrl = uriStr,
            sourcePlatform = "LOCAL"
        )
    }

    fun readableFolderLabel(rawUri: String): String {
        return runCatching {
            val uri = Uri.parse(rawUri)
            val last = uri.lastPathSegment.orEmpty()
            last.substringAfterLast(':', last).substringAfterLast('/').ifBlank { "Selected Folder" }
        }.getOrDefault("Selected Folder")
    }
}
