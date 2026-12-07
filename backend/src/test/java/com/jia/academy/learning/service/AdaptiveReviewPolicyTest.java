package com.jia.academy.learning.service;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;

class AdaptiveReviewPolicyTest {
 @Test void errorsAndLowConfidenceAreDueTomorrow() {
  var e = new AdaptiveReviewPolicy.Evidence("q1", Instant.parse("2026-01-01T00:00:00Z"), 1, 4, 90);
  assertEquals(1, AdaptiveReviewPolicy.intervalDays(e));
 }
 @Test void ranksWeakEvidenceBeforeStableEvidence() {
  var now=Instant.parse("2026-01-10T00:00:00Z");
  var weak=new AdaptiveReviewPolicy.Evidence("weak",now.minusSeconds(86400),2,1,30);
  var stable=new AdaptiveReviewPolicy.Evidence("stable",now.minusSeconds(86400*20),0,5,95);
  assertEquals("weak",AdaptiveReviewPolicy.due(List.of(stable,weak),now,10).get(0).questionId());
 }
 @Test void rejectsInvalidLimit(){assertThrows(IllegalArgumentException.class,()->AdaptiveReviewPolicy.due(List.of(),Instant.now(),0));}
 @Test void rejectsConfidenceOutsideTheEvidenceContract() {
  assertThrows(IllegalArgumentException.class, () -> new AdaptiveReviewPolicy.Evidence("low", null, 0, 0, -1));
  assertThrows(IllegalArgumentException.class, () -> new AdaptiveReviewPolicy.Evidence("high", null, 0, 0, 101));
 }
}