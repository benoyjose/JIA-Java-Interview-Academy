package com.jia.academy.app.learning
import kotlin.math.min
import kotlin.math.pow
/** Bounded exponential retry policy; callers supply jitter for deterministic tests. */
internal object ProgressSyncRetryPolicy {
 const val BASE_DELAY_MILLIS=2_000L
 const val MAX_DELAY_MILLIS=15*60*1_000L
 const val MAX_ATTEMPTS=8
 fun isRetryableHttpStatus(statusCode:Int):Boolean=statusCode==408||statusCode==425||statusCode==429||statusCode in 500..599
 fun delayMillis(attempt:Int,jitterFraction:Double=0.0):Long {
  require(attempt>=1){"Attempt must be one-based"}
  require(jitterFraction in 0.0..1.0){"Jitter fraction must be between 0 and 1"}
  val exponent=min(attempt-1,20)
  val raw=BASE_DELAY_MILLIS*2.0.pow(exponent.toDouble())
  return (min(raw,MAX_DELAY_MILLIS.toDouble())*(1.0+jitterFraction)).toLong().coerceAtMost(MAX_DELAY_MILLIS)
 }
 fun shouldRetry(attempt:Int,statusCode:Int):Boolean=attempt in 1 until MAX_ATTEMPTS&&isRetryableHttpStatus(statusCode)
}