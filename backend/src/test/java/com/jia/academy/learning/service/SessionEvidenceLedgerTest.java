package com.jia.academy.learning.service;
import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;import java.util.List;import org.junit.jupiter.api.Test;
class SessionEvidenceLedgerTest {
 @Test void deduplicatesEventsAndScopesToLearner(){var t=Instant.parse("2026-01-01T00:00:00Z");var e=new SessionEvidenceLedger.Event("e1","a","s","q",true,80,t);var s=SessionEvidenceLedger.summarize("a",List.of(e,e,new SessionEvidenceLedger.Event("e2","b","s","q",false,10,t)));assertEquals(1,s.attempts());assertEquals(1,s.correct());assertEquals(80,s.averageConfidence());}
 @Test void emptyEvidenceIsSafe(){assertEquals(0,SessionEvidenceLedger.summarize("a",List.of()).attempts());}
 @Test void requiresEventIdentity(){assertThrows(IllegalArgumentException.class,()->new SessionEvidenceLedger.Event(" ","a","s","q",true,50,Instant.now()));}
}