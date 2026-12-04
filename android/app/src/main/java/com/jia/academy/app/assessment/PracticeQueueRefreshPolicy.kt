package com.jia.academy.app.assessment
import java.time.Instant
import java.time.Duration
data class QueueRefreshState(val lastSuccessfulSync:Instant?,val pendingEvents:Int,val consecutiveFailures:Int)
data class QueueRefreshDecision(val shouldSync:Boolean,val delay:Duration,val reason:String)
object PracticeQueueRefreshPolicy {
 fun decide(state:QueueRefreshState,now:Instant):QueueRefreshDecision {
  require(state.pendingEvents>=0&&state.consecutiveFailures>=0)
  if(state.pendingEvents==0)return QueueRefreshDecision(false,Duration.ZERO,"EMPTY")
  if(state.lastSuccessfulSync==null)return QueueRefreshDecision(true,Duration.ZERO,"NEVER_SYNCED")
  val exponent=state.consecutiveFailures.coerceIn(0,8);val backoff=Duration.ofSeconds((15L shl exponent).coerceAtMost(3600))
  val due=state.lastSuccessfulSync.plus(backoff)
  return QueueRefreshDecision(!due.isAfter(now),if(due.isAfter(now))Duration.between(now,due) else Duration.ZERO,if(due.isAfter(now))"BACKOFF" else "RETRY_DUE")
 }
}