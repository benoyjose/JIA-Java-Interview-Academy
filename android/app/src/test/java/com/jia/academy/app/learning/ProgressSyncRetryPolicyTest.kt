package com.jia.academy.app.learning
import org.junit.Assert.*
import org.junit.Test
class ProgressSyncRetryPolicyTest {
 @Test fun retriesTransientAndRateLimitedResponsesOnly(){
  assertTrue(ProgressSyncRetryPolicy.isRetryableHttpStatus(408));assertTrue(ProgressSyncRetryPolicy.isRetryableHttpStatus(429));assertTrue(ProgressSyncRetryPolicy.isRetryableHttpStatus(503))
  assertFalse(ProgressSyncRetryPolicy.isRetryableHttpStatus(400));assertFalse(ProgressSyncRetryPolicy.isRetryableHttpStatus(401));assertFalse(ProgressSyncRetryPolicy.isRetryableHttpStatus(404))
 }
 @Test fun delayDoublesAndCapsAtFifteenMinutes(){
  assertEquals(2_000L,ProgressSyncRetryPolicy.delayMillis(1));assertEquals(4_000L,ProgressSyncRetryPolicy.delayMillis(2));assertEquals(8_000L,ProgressSyncRetryPolicy.delayMillis(3))
  assertEquals(ProgressSyncRetryPolicy.MAX_DELAY_MILLIS,ProgressSyncRetryPolicy.delayMillis(20))
 }
 @Test fun jitterIsBoundedAndDeterministic(){
  assertEquals(3_000L,ProgressSyncRetryPolicy.delayMillis(1,0.5));assertEquals(ProgressSyncRetryPolicy.MAX_DELAY_MILLIS,ProgressSyncRetryPolicy.delayMillis(20,1.0))
 }
 @Test fun retryStopsAtMaximumAttempt(){
  assertTrue(ProgressSyncRetryPolicy.shouldRetry(7,503));assertFalse(ProgressSyncRetryPolicy.shouldRetry(8,503));assertFalse(ProgressSyncRetryPolicy.shouldRetry(2,400))
 }
 @Test(expected=IllegalArgumentException::class) fun rejectsZeroAttempt(){ProgressSyncRetryPolicy.delayMillis(0)}
}