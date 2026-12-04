package com.jia.academy.app.assessment
import java.time.Instant
data class AttemptJournalEntry(val eventId:String,val learnerId:String,val questionId:String,val occurredAt:Instant,val answer:String,val correct:Boolean)
data class JournalMerge(val accepted:List<AttemptJournalEntry>,val duplicates:List<String>,val rejected:List<String>)
object AttemptJournalPolicy {
 fun merge(local:List<AttemptJournalEntry>,remote:List<AttemptJournalEntry>,learnerId:String):JournalMerge {
  require(learnerId.isNotBlank())
  val seen=mutableSetOf<String>();val accepted=mutableListOf<AttemptJournalEntry>();val duplicates=mutableListOf<String>();val rejected=mutableListOf<String>()
  (local+remote).sortedBy{it.occurredAt}.forEach{e->when{e.learnerId!=learnerId||e.eventId.isBlank()||e.questionId.isBlank()->rejected.add(e.eventId);!seen.add(e.eventId)->duplicates.add(e.eventId);else->accepted.add(e)}}
  return JournalMerge(accepted,duplicates,rejected)
 }
}