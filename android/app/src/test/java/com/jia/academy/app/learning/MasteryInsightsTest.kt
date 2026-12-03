package com.jia.academy.app.learning
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
class MasteryInsightsTest {
 @Test fun noEvidenceDoesNotClaimMastery(){ val t=TopicMastery("jvm","JVM",0,0,0); assertEquals("Not assessed",t.band); assertEquals(0,t.accuracy) }
 @Test fun serverBandIsAuthoritative(){ assertEquals("Review due",TopicMastery("a","A",20,19,8,72,"REVIEW_DUE",80,true,true).band); assertEquals("Mastered",TopicMastery("b","B",20,19,8,91,"MASTERED").band) }
 @Test fun reviewDueIsIndependentFromAccuracy(){ val t=TopicMastery("a","A",20,19,8,72,"REVIEW_DUE",80,true,true); assertTrue(t.reviewDue) }
}
