package com.jia.academy.learning.service;

import java.util.List;
import java.util.Objects;

public final class CoachingSessionPlanner {
 private CoachingSessionPlanner() {}
 public enum Activity { REVIEW, EXPLANATION, CODING, REFLECTION }
 public record LearnerSignal(String topic,int masteryPercent,int recentErrors,int minutesSinceLastSession) {
  public LearnerSignal { if(topic==null||topic.isBlank()) throw new IllegalArgumentException("topic required"); if(recentErrors<0) throw new IllegalArgumentException("recentErrors cannot be negative"); masteryPercent=Math.max(0,Math.min(100,masteryPercent)); }
 }
 public record Step(Activity activity,String topic,int minutes,String objective) {}
 public static List<Step> plan(LearnerSignal s,int availableMinutes) {
  Objects.requireNonNull(s); if(availableMinutes<5||availableMinutes>180) throw new IllegalArgumentException("availableMinutes must be 5..180");
  int review=Math.max(2,Math.min(availableMinutes/4, s.recentErrors()>0?availableMinutes/3:availableMinutes/5));
  int practice=Math.max(2,availableMinutes-review);
  Activity explanation=s.masteryPercent()<50?Activity.EXPLANATION:Activity.CODING;
  return List.of(new Step(Activity.REVIEW,s.topic(),review,"Retrieve prior knowledge and resolve missed concepts"),
   new Step(explanation,s.topic(),Math.max(1,practice/3),s.masteryPercent()<50?"Rebuild the mental model":"Connect the concept to an implementation"),
   new Step(Activity.CODING,s.topic(),Math.max(1,practice/2),"Solve a progressively harder interview exercise"),
   new Step(Activity.REFLECTION,s.topic(),Math.max(1,practice-practice/3-practice/2),"Record confidence, gaps and next action"));
 }
}