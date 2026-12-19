package com.josh.photosweep.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import android.database.sqlite.SQLiteStatement
import java.io.File
import java.io.InputStream
import java.io.OutputStream
import java.nio.ByteBuffer
import java.security.MessageDigest

class MediaDatabase(context: Context) :
    SQLiteOpenHelper(context, DB_NAME, null, 3) {
    private val appContext = context.applicationContext

    override fun onConfigure(db: SQLiteDatabase) {
        super.onConfigure(db)
        db.enableWriteAheadLogging()
    }

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE media (
                media_key TEXT PRIMARY KEY,
                dedup_key TEXT NOT NULL,
                thumbnail_url TEXT NOT NULL,
                width INTEGER NOT NULL,
                height INTEGER NOT NULL,
                timestamp INTEGER NOT NULL,
                duration_ms INTEGER NOT NULL,
                shuffle_rank INTEGER NOT NULL,
                status INTEGER NOT NULL DEFAULT 0,
                stream_url TEXT,
                source INTEGER NOT NULL DEFAULT 0,
                content_uri TEXT,
                mime_type TEXT,
                available INTEGER NOT NULL DEFAULT 1,
                size_bytes INTEGER NOT NULL DEFAULT 0,
                display_name TEXT
            )
            """.trimIndent()
        )
        db.execSQL("CREATE INDEX idx_media_source_status_rank ON media(source, status, available, shuffle_rank)")
        db.execSQL("CREATE INDEX idx_media_source_status_time ON media(source, status, available, timestamp DESC)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) {
        if (oldVersion < 2) {
            db.execSQL("ALTER TABLE media ADD COLUMN source INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE media ADD COLUMN content_uri TEXT")
            db.execSQL("ALTER TABLE media ADD COLUMN mime_type TEXT")
            db.execSQL("ALTER TABLE media ADD COLUMN available INTEGER NOT NULL DEFAULT 1")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_source_status_rank ON media(source, status, available, shuffle_rank)")
        }
        if (oldVersion < 3) {
            db.execSQL("ALTER TABLE media ADD COLUMN size_bytes INTEGER NOT NULL DEFAULT 0")
            db.execSQL("ALTER TABLE media ADD COLUMN display_name TEXT")
            db.execSQL("CREATE INDEX IF NOT EXISTS idx_media_source_status_time ON media(source, status, available, timestamp DESC)")
        }
    }

    fun upsert(items: List<MediaItem>) {
        if (items.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            upsertItems(db, items)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    /**
     * Replaces the availability snapshot for the device source atomically.
     * Keeping invalidation and upsert in one transaction prevents a process kill
     * from leaving every existing device row hidden with no new rows committed.
     */
    fun replaceDeviceItems(items: List<MediaItem>, complete: Boolean) {
        val db = writableDatabase
        db.beginTransaction()
        try {
            if (complete) {
                db.update(
                    "media",
                    ContentValues().apply { put("available", 0) },
                    "source = ?",
                    arrayOf(MediaSource.DEVICE.value.toString())
                )
            }
            upsertItems(db, items)
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    private fun upsertItems(db: SQLiteDatabase, items: List<MediaItem>) {
        if (items.isEmpty()) return
        val insertStmt = db.compileStatement(
            """
            INSERT OR IGNORE INTO media (
                media_key, dedup_key, thumbnail_url, width, height, timestamp,
                duration_ms, shuffle_rank, source, content_uri, mime_type,
                available, size_bytes, display_name
            ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
            """.trimIndent()
        )
        // Refresh volatile metadata (notably signed Google thumbnail URLs)
        // without overwriting the user's review status or cached stream URL.
        val updateStmt = db.compileStatement(
            """
            UPDATE media SET
                dedup_key = ?,
                thumbnail_url = ?,
                width = ?,
                height = ?,
                timestamp = ?,
                duration_ms = ?,
                content_uri = ?,
                mime_type = ?,
                available = ?,
                size_bytes = ?,
                display_name = ?
            WHERE media_key = ? AND source = ?
            """.trimIndent()
        )
        try {
            items.forEach { item ->
                val availableInt = if (item.available) 1L else 0L
                insertStmt.clearBindings()
                insertStmt.bindString(1, item.mediaKey)
                insertStmt.bindString(2, item.dedupKey)
                insertStmt.bindString(3, item.thumbnailUrl)
                insertStmt.bindLong(4, item.width.toLong())
                insertStmt.bindLong(5, item.height.toLong())
                insertStmt.bindLong(6, item.timestamp)
                insertStmt.bindLong(7, item.durationMs)
                insertStmt.bindLong(8, item.shuffleRank)
                insertStmt.bindLong(9, item.source.value.toLong())
                insertStmt.bindNullableString(10, item.contentUri)
                insertStmt.bindNullableString(11, item.mimeType)
                insertStmt.bindLong(12, availableInt)
                insertStmt.bindLong(13, item.sizeBytes)
                insertStmt.bindNullableString(14, item.displayName)
                val insertedRowId = insertStmt.executeInsert()

                if (insertedRowId == -1L) {
                    updateStmt.clearBindings()
                    updateStmt.bindString(1, item.dedupKey)
                    updateStmt.bindString(2, item.thumbnailUrl)
                    updateStmt.bindLong(3, item.width.toLong())
                    updateStmt.bindLong(4, item.height.toLong())
                    updateStmt.bindLong(5, item.timestamp)
                    updateStmt.bindLong(6, item.durationMs)
                    updateStmt.bindNullableString(7, item.contentUri)
                    updateStmt.bindNullableString(8, item.mimeType)
                    updateStmt.bindLong(9, availableInt)
                    updateStmt.bindLong(10, item.sizeBytes)
                    updateStmt.bindNullableString(11, item.displayName)
                    updateStmt.bindString(12, item.mediaKey)
                    updateStmt.bindLong(13, item.source.value.toLong())
                    updateStmt.executeUpdateDelete()
                }
            }
        } finally {
            insertStmt.close()
            updateStmt.close()
        }
    }

    private fun SQLiteStatement.bindNullableString(index: Int, value: String?) {
        if (value == null) bindNull(index) else bindString(index, value)
    }

    /**
     * Returns the complete persisted list by default. Review queues may be capped
     * separately by [deckList], but basket/kept views must never hide rows just
     * because a library grows beyond an arbitrary UI page size.
     */
    fun list(
        source: MediaSource,
        status: ReviewStatus,
        filter: MediaFilter = MediaFilter.ALL,
        order: DeckOrder = DeckOrder.NEWEST,
        limit: Int = Int.MAX_VALUE
    ): List<MediaItem> {
        val result = mutableListOf<MediaItem>()
        val filterClause = filterSqlClause(filter)
        val orderBy = orderSqlClause(order)
        readableDatabase.query(
            "media",
            COLUMNS,
            "source = ? AND status = ? AND available = 1$filterClause",
            arrayOf(source.value.toString(), status.value.toString()),
            null,
            null,
            orderBy,
            if (limit == Int.MAX_VALUE) null else limit.toString()
        ).use { cursor ->
            while (cursor.moveToNext()) result += cursor.toItem()
        }
        return result
    }

    fun deckList(
        source: MediaSource,
        status: ReviewStatus = ReviewStatus.UNSEEN,
        filter: MediaFilter = MediaFilter.ALL,
        order: DeckOrder = DeckOrder.RANDOM,
        limit: Int = 10_000
    ): List<MediaItem> = list(
        source = source,
        status = status,
        filter = filter,
        order = order,
        limit = limit
    )

    fun randomList(source: MediaSource, status: ReviewStatus, limit: Int = 10_000): List<MediaItem> =
        deckList(source, status, MediaFilter.ALL, DeckOrder.RANDOM, limit)

    /** Loads only the requested active-deck keys, avoiding a full-library allocation. */
    fun listByKeys(source: MediaSource, status: ReviewStatus, mediaKeys: List<String>): List<MediaItem> {
        if (mediaKeys.isEmpty()) return emptyList()
        val result = mutableListOf<MediaItem>()
        // SQLite accepts at most 999 bind parameters; keep a little headroom for
        // the source/status predicates and remain safe if the deck limit changes.
        mediaKeys.chunked(997).forEach { chunk ->
            val placeholders = List(chunk.size) { "?" }.joinToString(",")
            val args = arrayOf(
                source.value.toString(), status.value.toString(), *chunk.toTypedArray()
            )
            readableDatabase.query(
                "media",
                COLUMNS,
                "source = ? AND status = ? AND available = 1 AND media_key IN ($placeholders)",
                args,
                null,
                null,
                null,
                null
            ).use { cursor ->
                while (cursor.moveToNext()) result += cursor.toItem()
            }
        }
        return result
    }

    fun updateStatus(mediaKey: String, status: ReviewStatus) {
        writableDatabase.update(
            "media",
            ContentValues().apply { put("status", status.value) },
            "media_key = ?",
            arrayOf(mediaKey)
        )
    }

    fun updateStatuses(mediaKeys: Collection<String>, status: ReviewStatus) {
        if (mediaKeys.isEmpty()) return
        val db = writableDatabase
        db.beginTransaction()
        try {
            val stmt = db.compileStatement("UPDATE media SET status = ? WHERE media_key = ?")
            try {
                mediaKeys.forEach { key ->
                    stmt.clearBindings()
                    stmt.bindLong(1, status.value.toLong())
                    stmt.bindString(2, key)
                    stmt.executeUpdateDelete()
                }
            } finally {
                stmt.close()
            }
            db.setTransactionSuccessful()
        } finally {
            db.endTransaction()
        }
    }

    fun updateStreamUrl(mediaKey: String, url: String) {
        writableDatabase.update(
            "media",
            ContentValues().apply { put("stream_url", url) },
            "media_key = ?",
            arrayOf(mediaKey)
        )
    }

    fun counts(source: MediaSource): Map<ReviewStatus, Int> {
        val result = ReviewStatus.entries.associateWith { 0 }.toMutableMap()
        readableDatabase.rawQuery(
            "SELECT status, COUNT(*) FROM media WHERE source = ? AND available = 1 GROUP BY status",
            arrayOf(source.value.toString())
        ).use { cursor ->
            while (cursor.moveToNext()) {
                val status = ReviewStatus.from(cursor.getInt(0))
                result[status] = cursor.getInt(1)
            }
        }
        return result
    }

    fun basketTotalBytes(source: MediaSource): Long =
        readableDatabase.rawQuery(
            "SELECT COALESCE(SUM(size_bytes), 0) FROM media WHERE source = ? AND status IN (?, ?) AND available = 1",
            arrayOf(
                source.value.toString(),
                ReviewStatus.BASKET.value.toString(),
                ReviewStatus.FAILED.value.toString()
            )
        ).use { cursor -> if (cursor.moveToFirst()) cursor.getLong(0) else 0L }

    fun clearBasket(source: MediaSource): Int =
        writableDatabase.update(
            "media",
            ContentValues().apply { put("status", ReviewStatus.UNSEEN.value) },
            "source = ? AND status IN (?, ?) AND available = 1",
            arrayOf(
                source.value.toString(),
                ReviewStatus.BASKET.value.toString(),
                ReviewStatus.FAILED.value.toString()
            )
        )

    fun resetHistory(source: MediaSource) {
        writableDatabase.execSQL(
            "UPDATE media SET status = ? WHERE source = ? AND status IN (?, ?)",
            arrayOf(ReviewStatus.UNSEEN.value, source.value, ReviewStatus.KEPT.value, ReviewStatus.FAILED.value)
        )
    }

    fun markSourceUnavailable(source: MediaSource) {
        writableDatabase.update(
            "media",
            ContentValues().apply { put("available", 0) },
            "source = ?",
            arrayOf(source.value.toString())
        )
    }

    fun exportTo(output: OutputStream) {
        // Flush WAL frames into the main database file before copying.
        writableDatabase.rawQuery("PRAGMA wal_checkpoint(FULL)", null).use { it.moveToFirst() }
        val dbFile = appContext.getDatabasePath(DB_NAME)
        dbFile.inputStream().use { input -> input.copyTo(output) }
    }

    fun importFrom(input: InputStream) {
        val tempFile = File(appContext.cacheDir, "photosweep-import.tmp")
        try {
            tempFile.outputStream().use { out -> input.copyTo(out) }
            // Verify the selected file is a valid PhotoSweep SQLite database.
            SQLiteDatabase.openDatabase(
                tempFile.path,
                null,
                SQLiteDatabase.OPEN_READONLY
            ).use { probe ->
                probe.rawQuery("SELECT media_key, status FROM media LIMIT 1", null).use { it.moveToFirst() }
            }
            close()
            val dbFile = appContext.getDatabasePath(DB_NAME)
            dbFile.parentFile?.mkdirs()
            listOf("-wal", "-shm", "-journal").forEach { suffix ->
                File("${dbFile.path}$suffix").delete()
            }
            tempFile.inputStream().use { src ->
                dbFile.outputStream().use { dst -> src.copyTo(dst) }
            }
            // Trigger onUpgrade if the imported backup is from an older schema version.
            writableDatabase
        } finally {
            tempFile.delete()
        }
    }

    private fun android.database.Cursor.toItem() = MediaItem(
        mediaKey = getString(0),
        dedupKey = getString(1),
        thumbnailUrl = getString(2),
        width = getInt(3),
        height = getInt(4),
        timestamp = getLong(5),
        durationMs = getLong(6),
        shuffleRank = getLong(7),
        status = ReviewStatus.from(getInt(8)),
        streamUrl = getString(9),
        source = MediaSource.from(getInt(10)),
        contentUri = getString(11),
        mimeType = getString(12),
        available = getInt(13) != 0,
        sizeBytes = getLong(14),
        displayName = getString(15)
    )

    companion object {
        private const val DB_NAME = "photosweep.db"
        private val COLUMNS = arrayOf(
            "media_key", "dedup_key", "thumbnail_url", "width", "height",
            "timestamp", "duration_ms", "shuffle_rank", "status", "stream_url",
            "source", "content_uri", "mime_type", "available", "size_bytes", "display_name"
        )

        internal fun filterSqlClause(filter: MediaFilter): String = when (filter) {
            MediaFilter.ALL -> ""
            MediaFilter.PHOTOS -> " AND duration_ms <= 0"
            MediaFilter.VIDEOS -> " AND duration_ms > 0"
        }

        internal fun orderSqlClause(order: DeckOrder): String = when (order) {
            DeckOrder.RANDOM -> "RANDOM()"
            DeckOrder.NEWEST -> "timestamp DESC, shuffle_rank ASC"
            DeckOrder.OLDEST -> "timestamp ASC, shuffle_rank ASC"
            DeckOrder.LARGEST -> "size_bytes DESC, duration_ms DESC, timestamp DESC"
        }

        fun shuffleRank(mediaKey: String): Long {
            val bytes = MessageDigest.getInstance("SHA-256")
                .digest("photosweep-v1:$mediaKey".toByteArray())
            return ByteBuffer.wrap(bytes, 0, Long.SIZE_BYTES).long and Long.MAX_VALUE
        }
    }
}
