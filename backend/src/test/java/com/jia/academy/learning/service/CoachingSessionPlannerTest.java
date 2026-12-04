package com.jia.academy.learning.service;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class CoachingSessionPlannerTest {
 @Test void weakMasteryStartsWithExplanation(){var p=CoachingSessionPlanner.plan(new CoachingSessionPlanner.LearnerSignal("Concurrency",35,2,60),30);assertEquals(CoachingSessionPlanner.Activity.EXPLANATION,p.get(1).activity());}
 @Test void everySessionHasFourOrderedStages(){var p=CoachingSessionPlanner.plan(new CoachingSessionPlanner.LearnerSignal("JPA",80,0,120),45);assertEquals(4,p.size());assertEquals(CoachingSessionPlanner.Activity.REVIEW,p.get(0).activity());assertEquals(CoachingSessionPlanner.Activity.REFLECTION,p.get(3).activity());assertTrue(p.stream().allMatch(s->s.minutes()>0));}
 @Test void rejectsUnrealisticDuration(){assertThrows(IllegalArgumentException.class,()->CoachingSessionPlanner.plan(new CoachingSessionPlanner.LearnerSignal("Java",50,0,0),2));}
}