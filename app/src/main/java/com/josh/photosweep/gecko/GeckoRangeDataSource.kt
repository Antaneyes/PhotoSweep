package com.josh.photosweep.gecko

import android.net.Uri
import android.util.Base64
import androidx.media3.common.C
import androidx.media3.common.util.UnstableApi
import androidx.media3.datasource.BaseDataSource
import androidx.media3.datasource.DataSource
import androidx.media3.datasource.DataSpec
import java.io.IOException
import kotlin.math.min

/**
 * Streams Google Photos videos directly into ExoPlayer using authenticated HTTP Range
 * requests executed inside GeckoView, avoiding both full-file downloads and HTTP 403
 * cookie mismatches.
 */
@androidx.annotation.OptIn(UnstableApi::class)
class GeckoRangeDataSource(
    private val bridge: GeckoBridge
) : BaseDataSource(/* isNetwork = */ true) {

    class Factory(private val bridge: GeckoBridge) : DataSource.Factory {
        override fun createDataSource(): DataSource = GeckoRangeDataSource(bridge)
    }

    private var uri: Uri? = null
    private var mediaKey: String = ""
    private var baseUrl: String = ""
    private var opened = false

    private var currentPosition = 0L
    private var totalLength = C.LENGTH_UNSET.toLong()
    private var bytesRemaining = C.LENGTH_UNSET.toLong()

    private var chunk = ByteArray(0)
    private var chunkOffset = 0
    private var eof = false

    override fun open(dataSpec: DataSpec): Long {
        uri = dataSpec.uri
        mediaKey = dataSpec.uri.getQueryParameter(PARAM_KEY).orEmpty()
        baseUrl = dataSpec.uri.getQueryParameter(PARAM_BASE).orEmpty()
        if (mediaKey.isBlank()) {
            throw IOException("Falta mediaKey en la URI de vídeo")
        }

        transferInitializing(dataSpec)
        currentPosition = dataSpec.position
        chunk = ByteArray(0)
        chunkOffset = 0
        eof = false

        val initialSize = if (dataSpec.length != C.LENGTH_UNSET.toLong()) {
            min(dataSpec.length, CHUNK_SIZE.toLong()).toInt().coerceAtLeast(1)
        } else {
            INITIAL_CHUNK_SIZE
        }

        val first = bridge.fetchVideoRangeBlocking(mediaKey, baseUrl, currentPosition, initialSize)
        if (first.error != null) {
            throw IOException(first.error)
        }

        totalLength = if (first.totalLength > 0L) first.totalLength else C.LENGTH_UNSET.toLong()
        chunk = decodeChunk(first.encodedData)
        chunkOffset = 0
        eof = first.eof || chunk.isEmpty()

        bytesRemaining = when {
            dataSpec.length != C.LENGTH_UNSET.toLong() -> dataSpec.length
            totalLength != C.LENGTH_UNSET.toLong() -> (totalLength - currentPosition).coerceAtLeast(0L)
            else -> C.LENGTH_UNSET.toLong()
        }

        opened = true
        transferStarted(dataSpec)
        return bytesRemaining
    }

    override fun read(buffer: ByteArray, offset: Int, length: Int): Int {
        if (length == 0) return 0
        if (bytesRemaining == 0L) return C.RESULT_END_OF_INPUT

        if (chunkOffset >= chunk.size) {
            if (eof) return C.RESULT_END_OF_INPUT
            val toFetch = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
                min(bytesRemaining, CHUNK_SIZE.toLong()).toInt().coerceAtLeast(1)
            } else {
                CHUNK_SIZE
            }
            val next = bridge.fetchVideoRangeBlocking(mediaKey, baseUrl, currentPosition, toFetch)
            if (next.error != null) {
                throw IOException(next.error)
            }
            if (next.totalLength > 0L) totalLength = next.totalLength
            chunk = decodeChunk(next.encodedData)
            chunkOffset = 0
            eof = next.eof || chunk.isEmpty()
            if (chunk.isEmpty()) return C.RESULT_END_OF_INPUT
        }

        val available = chunk.size - chunkOffset
        val maxRead = if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            min(length.toLong(), min(available.toLong(), bytesRemaining)).toInt()
        } else {
            min(length, available)
        }
        if (maxRead <= 0) return C.RESULT_END_OF_INPUT

        System.arraycopy(chunk, chunkOffset, buffer, offset, maxRead)
        chunkOffset += maxRead
        currentPosition += maxRead
        if (bytesRemaining != C.LENGTH_UNSET.toLong()) {
            bytesRemaining -= maxRead
        }
        bytesTransferred(maxRead)
        return maxRead
    }

    private fun decodeChunk(encoded: String): ByteArray =
        if (encoded.isBlank()) ByteArray(0) else Base64.decode(encoded, Base64.DEFAULT)

    override fun getUri(): Uri? = uri

    override fun close() {
        uri = null
        chunk = ByteArray(0)
        chunkOffset = 0
        if (opened) {
            opened = false
            transferEnded()
        }
    }

    companion object {
        const val SCHEME = "photosweep-video"
        private const val PARAM_KEY = "key"
        private const val PARAM_BASE = "base"
        private const val INITIAL_CHUNK_SIZE = 256 * 1024
        private const val CHUNK_SIZE = 512 * 1024

        fun buildUri(mediaKey: String, baseUrl: String): String =
            Uri.Builder()
                .scheme(SCHEME)
                .authority("stream")
                .appendQueryParameter(PARAM_KEY, mediaKey)
                .appendQueryParameter(PARAM_BASE, baseUrl)
                .build()
                .toString()
    }
}
