package com.jia.academy.app.assessment
import org.junit.Assert.*;import org.junit.Test;import java.time.Instant
class AttemptJournalPolicyTest {
 @Test fun mergesIdempotentlyWithinLearner(){val e=AttemptJournalEntry("e1","u1","q1",Instant.EPOCH,"a",true);val r=AttemptJournalPolicy.merge(listOf(e),listOf(e),"u1");assertEquals(1,r.accepted.size);assertEquals(listOf("e1"),r.duplicates)}
 @Test fun rejectsCrossLearnerEvents(){val e=AttemptJournalEntry("e1","u2","q1",Instant.EPOCH,"a",true);assertEquals(1,AttemptJournalPolicy.merge(emptyList(),listOf(e),"u1").rejected.size)}
 @Test fun requiresLearnerScope(){try{AttemptJournalPolicy.merge(emptyList(),emptyList(),"");fail()}catch(_:IllegalArgumentException){}}
}