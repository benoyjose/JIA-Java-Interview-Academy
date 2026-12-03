package com.jia.academy.learning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineQueuePolicyTest {
    @Test fun filtersExpiredFutureAndDuplicateRecordsKeepingNewestSnapshot() {
        val result = OfflineQueuePolicy.eligible(listOf(
            PendingActivity("a", 100, 0, 100),
            PendingActivity("a", 101, 0, 100),
            PendingActivity("old", 1, 0, 100),
            PendingActivity("future", 201, 0, 100)
        ), 200, 150, 1024)

        assertEquals(listOf("a"), result.map { it.id })
        assertEquals(101L, result.single().createdAtEpochMs)
    }

    @Test fun retryDelayGrowsExponentiallyAndRemainsStableForTheSameEvent() {
        val first = PendingActivity("event-1", 100, 0, 100)
        val secondAttempt = first.copy(attempts = 1)
        val thirdAttempt = first.copy(attempts = 2)

        val firstDelay = OfflineQueuePolicy.retryDelayMs(first)
        assertEquals(firstDelay, OfflineQueuePolicy.retryDelayMs(first))
        assertTrue(OfflineQueuePolicy.retryDelayMs(secondAttempt) > firstDelay)
        assertTrue(OfflineQueuePolicy.retryDelayMs(thirdAttempt) > OfflineQueuePolicy.retryDelayMs(secondAttempt))
    }

    @Test fun retryDelayNeverExceedsConfiguredMaximum() {
        val exhausted = PendingActivity("slow-event", 100, 8, 100)
        assertTrue(OfflineQueuePolicy.retryDelayMs(exhausted, baseDelayMs = 2_000, maxDelayMs = 10_000) <= 10_000)
    }
}
