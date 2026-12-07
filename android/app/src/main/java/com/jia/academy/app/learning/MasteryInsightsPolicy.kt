package com.jia.academy.app.learning

data class TopicEvidence(val slug:String,val attempts:Int,val correct:Int,val confidence:Int,val lastActivityEpochMillis:Long?)
data class TopicInsight(val slug:String,val masteryPercent:Int,val risk:String,val stale:Boolean)

object MasteryInsightsPolicy {
 fun assess(rows:List<TopicEvidence>,nowEpochMillis:Long,staleAfterDays:Int=14):List<TopicInsight>{
  require(staleAfterDays>0)
  val staleThresholdMillis=staleAfterDays.toLong()*86_400_000L
  return rows.filter{
   it.slug.isNotBlank() && it.attempts>=0 && it.correct in 0..it.attempts && it.confidence in 0..100
  }.map{e->
   val accuracy=if(e.attempts==0)0 else e.correct*100/e.attempts
   val score=if(e.attempts==0)0 else (accuracy*.7+e.confidence*.3).toInt()
   val ageMillis=e.lastActivityEpochMillis?.let{activity->
    runCatching{Math.subtractExact(nowEpochMillis,activity)}.getOrNull()
   }
   val stale=e.lastActivityEpochMillis==null || ageMillis==null || ageMillis>staleThresholdMillis
   TopicInsight(e.slug,score,if(score<40)"CRITICAL" else if(score<65)"WATCH" else "HEALTHY",stale)
  }.sortedWith(compareBy<TopicInsight>{when(it.risk){"CRITICAL"->0;"WATCH"->1;else->2}}.thenBy{it.masteryPercent}.thenBy{it.slug})
 }
}