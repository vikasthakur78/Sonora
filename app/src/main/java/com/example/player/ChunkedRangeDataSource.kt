package com.example.player

import android.net.Uri
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import androidx.media3.datasource.TransferListener
import kotlin.math.min

/**
 * Bounded range DataSource inspired by LastWave/BitChord's ChunkedDataSource:
 * googlevideo throttles single open-ended GET requests down toward real-time bitrate;
 * slicing un-bounded googlevideo reads into ~1 MB HTTP range segments keeps buffering rapid.
 */
@UnstableApi
class ChunkedRangeDataSource(
    private val upstream: DataSource
) : BaseDataSource(/* isNetwork = */ true) {

    private var activeSpec: DataSpec? = null
    private var chunkSizeBytes: Long = DEFAULT_CHUNK_BYTES
    private var totalKnownLength: Long = C.LENGTH_UNSET.toLong()
    private var readPosition: Long = 0L
    private var bytesRemainingInEnvelope: Long = C.LENGTH_UNSET.toLong()
    private var currentChunkRemaining: Long = 0L
    private var upstreamOpened: Boolean = false

    class Factory(
        private val upstreamFactory: DataSource.Factory
    ) : DataSource.Factory {
        override fun createDataSource(): DataSource {
            return ChunkedRangeDataSource(upstreamFactory.createDataSource())
        }
    }

    override fun open(dataSpec: DataSpec): Long {
        activeSpec = dataSpec
        readPosition = dataSpec.position.coerceAtLeast(0L)
        bytesRemainingInEnvelope = dataSpec.length

        val uri = dataSpec.uri
        if (!shouldChunkUri(uri, dataSpec)) {
            val openedLen = upstream.open(dataSpec)
            upstreamOpened = true
            currentChunkRemaining = openedLen
            transferInitializing(dataSpec)
            transferStarted(dataSpec)
            return openedLen
        }

        chunkSizeBytes = chunkBytesForUri(uri)
        totalKnownLength = parseContentLengthFromUri(uri) ?: C.LENGTH_UNSET.toLong()
        if (bytesRemainingInEnvelope == C.LENGTH_UNSET.toLong() && totalKnownLength > 0L) {
            bytesRemainingInEnvelope = (totalKnownLength - readPosition).coerceAtLeast(0L)
        }

        transferInitializing(dataSpec)
        val firstChunkLen = openNextChunk()
        transferStarted(dataSpec)
        return when {
            bytesRemainingInEnvelope != C.LENGTH_UNSET.toLong() -> bytesRemainingInEnvelope
            firstChunkLen == C.RESULT_END_OF_INPUT.toLong() -> 0L
            else -> C.LENGTH_UNSET.toLong()
        }
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemainingInEnvelope == 0L) return C.RESULT_END_OF_INPUT

        val spec = activeSpec ?: return C.RESULT_END_OF_INPUT
        if (!shouldChunkUri(spec.uri, spec)) {
            val n = upstream.read(buffer, offset, length)
            if (n > 0) {
                readPosition += n
                bytesTransferred(n)
            }
            return n
        }

        if (currentChunkRemaining == 0L) {
            closeUpstreamSilently()
            val nextLen = openNextChunk()
            if (nextLen <= 0L && nextLen != C.LENGTH_UNSET.toLong()) {
                return C.RESULT_END_OF_INPUT
            }
        }

        val maxToRead = if (currentChunkRemaining > 0L) {
            min(length.toLong(), currentChunkRemaining).toInt()
        } else {
            length
        }

        val readBytes = upstream.read(buffer, offset, maxToRead)
        if (readBytes == C.RESULT_END_OF_INPUT) {
            closeUpstreamSilently()
            if (totalKnownLength > 0L && readPosition >= totalKnownLength) {
                return C.RESULT_END_OF_INPUT
            }
            // Attempt next chunk if server ended early without hitting known total length
            if (bytesRemainingInEnvelope == 0L) return C.RESULT_END_OF_INPUT
            val nextLen = openNextChunk()
            if (nextLen <= 0L && nextLen != C.LENGTH_UNSET.toLong()) {
                return C.RESULT_END_OF_INPUT
            }
            val retryRead = upstream.read(buffer, offset, length)
            if (retryRead > 0) {
                onChunkBytesRead(retryRead)
            }
            return retryRead
        }

        if (readBytes > 0) {
            onChunkBytesRead(readBytes)
        }
        return readBytes
    }

    private fun onChunkBytesRead(count: Int) {
        readPosition += count
        if (currentChunkRemaining > 0L) {
            currentChunkRemaining = (currentChunkRemaining - count).coerceAtLeast(0L)
        }
        if (bytesRemainingInEnvelope > 0L) {
            bytesRemainingInEnvelope = (bytesRemainingInEnvelope - count).coerceAtLeast(0L)
        }
        bytesTransferred(count)
    }

    private fun openNextChunk(): Long {
        val baseSpec = activeSpec ?: return C.RESULT_END_OF_INPUT.toLong()
        if (totalKnownLength > 0L && readPosition >= totalKnownLength) {
            return C.RESULT_END_OF_INPUT.toLong()
        }
        val remainingByEnvelope = if (bytesRemainingInEnvelope > 0L) {
            bytesRemainingInEnvelope
        } else if (totalKnownLength > 0L) {
            (totalKnownLength - readPosition).coerceAtLeast(0L)
        } else {
            chunkSizeBytes
        }
        if (remainingByEnvelope <= 0L) return C.RESULT_END_OF_INPUT.toLong()

        val requestLen = min(chunkSizeBytes, remainingByEnvelope)
        val chunkSpec = baseSpec.buildUpon()
            .setPosition(readPosition)
            .setLength(requestLen)
            .build()

        val opened = upstream.open(chunkSpec)
        upstreamOpened = true
        currentChunkRemaining = if (opened != C.LENGTH_UNSET.toLong()) opened else requestLen
        return currentChunkRemaining
    }

    override fun getUri(): Uri? = upstream.uri ?: activeSpec?.uri

    override fun getResponseHeaders(): Map<String, List<String>> = upstream.responseHeaders

    override fun close() {
        activeSpec = null
        closeUpstreamSilently()
        transferEnded()
    }

    private fun closeUpstreamSilently() {
        if (upstreamOpened) {
            upstreamOpened = false
            runCatching { upstream.close() }
        }
    }

    private fun shouldChunkUri(uri: Uri, spec: DataSpec): Boolean {
        val host = uri.host.orEmpty()
        if (!host.contains("googlevideo.com", ignoreCase = true)) return false
        val path = uri.toString()
        if (path.contains(".m3u8", ignoreCase = true) || path.contains("hls_playlist", ignoreCase = true)) {
            return false
        }
        return spec.length == C.LENGTH_UNSET.toLong() || spec.length > chunkBytesForUri(uri)
    }

    private fun chunkBytesForUri(uri: Uri): Long {
        val url = uri.toString()
        return if (url.contains("c=ANDROID_VR", ignoreCase = true) ||
            url.contains("/c/ANDROID_VR", ignoreCase = true)
        ) {
            ANDROID_VR_CHUNK_BYTES
        } else {
            DEFAULT_CHUNK_BYTES
        }
    }

    private fun parseContentLengthFromUri(uri: Uri): Long? {
        uri.getQueryParameter("clen")?.toLongOrNull()?.takeIf { it > 0L }?.let { return it }
        val segs = uri.pathSegments
        val idx = segs.indexOf("clen")
        if (idx >= 0 && idx + 1 < segs.size) {
            segs[idx + 1].toLongOrNull()?.takeIf { it > 0L }?.let { return it }
        }
        return null
    }

    companion object {
        private const val DEFAULT_CHUNK_BYTES = 1_048_576L // 1 MB for VISIONOS
        private const val ANDROID_VR_CHUNK_BYTES = 524_288L // 512 KB for ANDROID_VR
    }
}
