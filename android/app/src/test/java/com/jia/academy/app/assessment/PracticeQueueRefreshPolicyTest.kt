package com.jia.academy.app.assessment
import org.junit.Assert.*;import org.junit.Test;import java.time.Instant
class PracticeQueueRefreshPolicyTest {
 @Test fun pendingQueueSyncsImmediatelyWhenNeverSynced(){val d=PracticeQueueRefreshPolicy.decide(QueueRefreshState(null,1,0),Instant.EPOCH);assertTrue(d.shouldSync);assertEquals("NEVER_SYNCED",d.reason)}
 @Test fun failuresUseBoundedBackoff(){val now=Instant.parse("2026-01-01T00:00:00Z");val d=PracticeQueueRefreshPolicy.decide(QueueRefreshState(now,2,3),now.plusSeconds(100));assertFalse(d.shouldSync);assertEquals("BACKOFF",d.reason)}
 @Test fun emptyQueueDoesNotScheduleWork(){assertFalse(PracticeQueueRefreshPolicy.decide(QueueRefreshState(null,0,0),Instant.EPOCH).shouldSync)}
}