package com.josh.photosweep.data

import com.josh.photosweep.UiState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DeckQueryTest {
    @Test
    fun mediaFilterRoundTripsAndFallsBack() {
        MediaFilter.entries.forEach { filter ->
            assertEquals(filter, MediaFilter.from(filter.value))
        }
        assertEquals(MediaFilter.ALL, MediaFilter.from(999))
    }

    @Test
    fun deckOrderRoundTripsAndFallsBack() {
        DeckOrder.entries.forEach { order ->
            assertEquals(order, DeckOrder.from(order.value))
        }
        assertEquals(DeckOrder.RANDOM, DeckOrder.from(-1))
    }

    @Test
    fun sqlFilterClausesMatchExpectedDurationPredicates() {
        assertEquals("", MediaDatabase.filterSqlClause(MediaFilter.ALL))
        assertTrue(MediaDatabase.filterSqlClause(MediaFilter.PHOTOS).contains("duration_ms <= 0"))
        assertTrue(MediaDatabase.filterSqlClause(MediaFilter.VIDEOS).contains("duration_ms > 0"))
    }

    @Test
    fun sqlOrderClausesMatchExpectedSortCriteria() {
        assertEquals("RANDOM()", MediaDatabase.orderSqlClause(DeckOrder.RANDOM))
        assertTrue(MediaDatabase.orderSqlClause(DeckOrder.NEWEST).startsWith("timestamp DESC"))
        assertTrue(MediaDatabase.orderSqlClause(DeckOrder.OLDEST).startsWith("timestamp ASC"))
        assertTrue(MediaDatabase.orderSqlClause(DeckOrder.LARGEST).startsWith("size_bytes DESC"))
    }

    @Test
    fun uiStateComputesCountsAndProgressAccurately() {
        val state = UiState(
            counts = mapOf(
                ReviewStatus.UNSEEN to 50,
                ReviewStatus.KEPT to 30,
                ReviewStatus.BASKET to 15,
                ReviewStatus.FAILED to 5,
                ReviewStatus.TRASHED to 10
            )
        )
        assertEquals(50, state.unseenCount)
        assertEquals(30, state.keptCount)
        assertEquals(20, state.basketCount)
        assertEquals(5, state.failedCount)
        assertEquals(100, state.totalIndexedCount)
        assertEquals(0.5f, state.reviewedProgress, 0.001f)
    }

    @Test
    fun uiStateProgressIsZeroWhenLibraryEmpty() {
        val state = UiState()
        assertEquals(0, state.totalIndexedCount)
        assertEquals(0f, state.reviewedProgress, 0.001f)
    }
}
