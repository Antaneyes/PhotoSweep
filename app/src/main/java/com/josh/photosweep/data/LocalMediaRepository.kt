package com.josh.photosweep.data

import android.content.ContentUris
import android.content.Context
import android.os.Build
import android.provider.MediaStore

data class LocalMediaScanResult(
    val items: List<MediaItem>,
    val complete: Boolean
)

class LocalMediaRepository(private val context: Context) {
    fun scan(): LocalMediaScanResult {
        val result = ArrayList<MediaItem>()
        var failures = 0
        var lastFailure: Throwable? = null
        runCatching {
            scanCollection(MediaStore.Images.Media.EXTERNAL_CONTENT_URI, false, result)
        }.onFailure {
            failures++
            lastFailure = it
        }
        runCatching {
            scanCollection(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, true, result)
        }.onFailure {
            failures++
            lastFailure = it
        }
        // A partial permission grant (for example, images only) can legitimately
        // make one collection fail. If both providers fail, however, treating the
        // empty result as a successful scan would hide every previously indexed
        // item. Preserve the old data by reporting the scan failure instead.
        if (failures == 2) throw lastFailure ?: IllegalStateException("No se pudo leer la galería")
        return LocalMediaScanResult(result, complete = failures == 0)
    }

    private fun scanCollection(
        collection: android.net.Uri,
        video: Boolean,
        result: MutableList<MediaItem>
    ) {
        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.WIDTH)
            add(MediaStore.MediaColumns.HEIGHT)
            add(MediaStore.MediaColumns.DATE_TAKEN)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.MIME_TYPE)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            if (video) add(MediaStore.Video.VideoColumns.DURATION)
        }.toTypedArray()
        val selection = if (Build.VERSION.SDK_INT >= 30) {
            "${MediaStore.MediaColumns.IS_TRASHED} = 0 AND ${MediaStore.MediaColumns.IS_PENDING} = 0"
        } else null
        context.contentResolver.query(
            collection,
            projection,
            selection,
            null,
            "${MediaStore.MediaColumns.DATE_ADDED} DESC"
        )?.use { cursor ->
            val idColumn = cursor.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
            val widthColumn = cursor.getColumnIndex(MediaStore.MediaColumns.WIDTH)
            val heightColumn = cursor.getColumnIndex(MediaStore.MediaColumns.HEIGHT)
            val dateTakenColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_TAKEN)
            val dateColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
            val mimeColumn = cursor.getColumnIndex(MediaStore.MediaColumns.MIME_TYPE)
            val sizeColumn = cursor.getColumnIndex(MediaStore.MediaColumns.SIZE)
            val nameColumn = cursor.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
            val durationColumn = if (video) {
                cursor.getColumnIndex(MediaStore.Video.VideoColumns.DURATION)
            } else -1
            while (cursor.moveToNext()) {
                val id = cursor.getLong(idColumn)
                val uri = ContentUris.withAppendedId(collection, id).toString()
                val key = "device:${if (video) "video" else "image"}:$id"
                val dateTaken = if (dateTakenColumn >= 0) cursor.getLong(dateTakenColumn) else 0L
                val dateAdded = if (dateColumn >= 0) cursor.getLong(dateColumn) * 1_000L else 0L
                val rawDuration = if (durationColumn >= 0) cursor.getLong(durationColumn) else 0L
                result += MediaItem(
                    mediaKey = key,
                    dedupKey = "",
                    thumbnailUrl = uri,
                    width = if (widthColumn >= 0) cursor.getInt(widthColumn) else 0,
                    height = if (heightColumn >= 0) cursor.getInt(heightColumn) else 0,
                    timestamp = dateTaken.takeIf { it > 0L } ?: dateAdded,
                    durationMs = if (video) rawDuration.coerceAtLeast(1L) else 0L,
                    shuffleRank = MediaDatabase.shuffleRank(key),
                    status = ReviewStatus.UNSEEN,
                    source = MediaSource.DEVICE,
                    contentUri = uri,
                    mimeType = if (mimeColumn >= 0) cursor.getString(mimeColumn) else null,
                    sizeBytes = if (sizeColumn >= 0) cursor.getLong(sizeColumn).coerceAtLeast(0L) else 0L,
                    displayName = if (nameColumn >= 0) cursor.getString(nameColumn) else null
                )
            }
        }
    }
}
