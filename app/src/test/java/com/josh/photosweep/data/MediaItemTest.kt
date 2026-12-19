package com.josh.photosweep.data

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class MediaItemTest {
    private fun item(
        source: MediaSource = MediaSource.GOOGLE_PHOTOS,
        thumbnailUrl: String = "https://example.test/thumb",
        contentUri: String? = null,
        durationMs: Long = 0L
    ) = MediaItem(
        mediaKey = "key",
        dedupKey = "dedup",
        thumbnailUrl = thumbnailUrl,
        width = 100,
        height = 100,
        timestamp = 0L,
        durationMs = durationMs,
        shuffleRank = 0L,
        status = ReviewStatus.UNSEEN,
        source = source,
        contentUri = contentUri
    )

    @Test
    fun googleItemUsesResizedThumbnailAsFallback() {
        val media = item()

        assertEquals(
            "https://example.test/thumb=w1200-h1600-no?authuser=0",
            media.imageModel
        )
    }

    @Test
    fun blankGoogleThumbnailDoesNotCreateInvalidUrl() {
        assertNull(item(thumbnailUrl = "").imageModel)
    }

    @Test
    fun blankThumbnailIsNotConsideredDisplayable() {
        assertTrue(item(thumbnailUrl = "   ").imageModel == null)
    }

    @Test
    fun alreadySizedThumbnailUrlIsNotSuffixedAgain() {
        val url = "https://example.test/thumb=w900-h1400-no"

        assertEquals(url, item(thumbnailUrl = url).displayThumbnail)
    }

    @Test
    fun deviceItemUsesContentUri() {
        val media = item(
            source = MediaSource.DEVICE,
            thumbnailUrl = "content://media/external/images/media/4",
            contentUri = "content://media/external/images/media/4"
        )

        assertEquals(media.contentUri, media.imageModel)
    }

    @Test
    fun positiveDurationIdentifiesVideo() {
        assertTrue(item(durationMs = 1L).isVideo)
    }
}
