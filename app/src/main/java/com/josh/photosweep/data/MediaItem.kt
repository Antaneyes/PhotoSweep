package com.josh.photosweep.data

enum class MediaSource(val value: Int) {
    GOOGLE_PHOTOS(0),
    DEVICE(1);

    companion object {
        fun from(value: Int) = entries.firstOrNull { it.value == value } ?: GOOGLE_PHOTOS
    }
}

enum class ReviewStatus(val value: Int) {
    UNSEEN(0),
    KEPT(1),
    BASKET(2),
    TRASHED(3),
    FAILED(4);

    companion object {
        fun from(value: Int) = entries.firstOrNull { it.value == value } ?: UNSEEN
    }
}

enum class MediaFilter(val value: Int, val label: String) {
    ALL(0, "Todo"),
    PHOTOS(1, "Fotos"),
    VIDEOS(2, "Vídeos");

    companion object {
        fun from(value: Int) = entries.firstOrNull { it.value == value } ?: ALL
    }
}

enum class DeckOrder(val value: Int, val label: String) {
    RANDOM(0, "Aleatorio"),
    NEWEST(1, "Más recientes"),
    OLDEST(2, "Más antiguos"),
    LARGEST(3, "Más grandes");

    companion object {
        fun from(value: Int) = entries.firstOrNull { it.value == value } ?: RANDOM
    }
}

data class MediaItem(
    val mediaKey: String,
    val dedupKey: String,
    val thumbnailUrl: String,
    val width: Int,
    val height: Int,
    val timestamp: Long,
    val durationMs: Long,
    val shuffleRank: Long,
    val status: ReviewStatus,
    val streamUrl: String? = null,
    val source: MediaSource = MediaSource.GOOGLE_PHOTOS,
    val contentUri: String? = null,
    val mimeType: String? = null,
    val available: Boolean = true,
    val sizeBytes: Long = 0L,
    val displayName: String? = null
) {
    val isVideo: Boolean get() = durationMs > 0
    val imageModel: Any?
        get() = if (source == MediaSource.DEVICE) {
            contentUri
        } else {
            // The Gecko bridge supplies authenticated bytes when available, but
            // Coil can still load the persisted Google Photos thumbnail URL while
            // the session is starting or temporarily disconnected.
            thumbnailUrl.takeIf(String::isNotBlank)?.let { displayThumbnail }
        }
    val playableUri: String?
        get() = if (source == MediaSource.DEVICE) {
            contentUri
        } else {
            streamUrl?.takeIf { it.startsWith("photosweep-video://") }
        }
    val displayThumbnail: String
        get() = if (thumbnailUrl.contains("=")) thumbnailUrl
        else "$thumbnailUrl=w1200-h1600-no?authuser=0"
}
