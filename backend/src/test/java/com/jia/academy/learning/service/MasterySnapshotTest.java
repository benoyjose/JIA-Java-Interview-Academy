package com.jia.academy.learning.service;
import static org.junit.jupiter.api.Assertions.*;
import java.util.Map;
import org.junit.jupiter.api.Test;
class MasterySnapshotTest {
 @Test void computesWeightedMasteryAndRiskTopics(){var s=MasterySnapshot.from("learner-1",Map.of("Streams",new MasterySnapshot.TopicMastery(10,9,90),"Concurrency",new MasterySnapshot.TopicMastery(10,3,40)));assertEquals(67,s.overallPercent());assertEquals(java.util.List.of("Concurrency"),s.atRiskTopics());}
 @Test void emptyTopicHasZeroMastery(){assertEquals(0,MasterySnapshot.from("l1",Map.of()).overallPercent());}
 @Test void rejectsImpossibleEvidence(){assertThrows(IllegalArgumentException.class,()->new MasterySnapshot.TopicMastery(2,3,50));}
}