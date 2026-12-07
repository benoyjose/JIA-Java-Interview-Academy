package com.jia.academy.app.learning
import org.junit.Assert.*
import org.junit.Test

class MasteryInsightsPolicyTest {
 @Test fun weakAndStaleTopicsRankFirst(){
  val r=MasteryInsightsPolicy.assess(listOf(TopicEvidence("strong",10,9,90,990000000000L),TopicEvidence("weak",10,2,20,null)),1000000000000L)
  assertEquals("weak",r.first().slug);assertEquals("CRITICAL",r.first().risk);assertTrue(r.first().stale)
 }
 @Test fun emptyEvidenceIsNotMastered(){
  assertEquals(0,MasteryInsightsPolicy.assess(listOf(TopicEvidence("x",0,0,100,null)),1000).first().masteryPercent)
 }
 @Test fun rejectsInvalidWindow(){try{MasteryInsightsPolicy.assess(emptyList(),0,0);fail()}catch(_:IllegalArgumentException){}}
 @Test fun excludesImpossibleConfidenceAndFutureActivityIsNotStale(){
  val result=MasteryInsightsPolicy.assess(listOf(
   TopicEvidence("invalid",5,4,101,900L),
   TopicEvidence("future",5,4,90,2_000L)
  ),1_000L)
  assertEquals(listOf("future"),result.map{it.slug})
  assertFalse(result.single().stale)
 }
}