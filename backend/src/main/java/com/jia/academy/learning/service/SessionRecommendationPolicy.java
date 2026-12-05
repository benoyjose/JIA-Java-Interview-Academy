package com.jia.academy.learning.service;
import java.util.Comparator;import java.util.List;
public final class SessionRecommendationPolicy {
 private SessionRecommendationPolicy(){}
 public record Signal(String topic,int mastery,int daysSincePractice,int unansweredQuestions){}
 public record Recommendation(String topic,int score,String action){}
 public static List<Recommendation> recommend(List<Signal> signals,int limit){if(limit<1||limit>50)throw new IllegalArgumentException("limit must be 1..50");return signals.stream().filter(s->s.topic()!=null&&!s.topic().isBlank()&&s.daysSincePractice()>=0&&s.unansweredQuestions()>=0).map(s->{int score=Math.min(100,(100-Math.max(0,Math.min(100,s.mastery())))+Math.min(30,s.daysSincePractice())+Math.min(20,s.unansweredQuestions()*5));return new Recommendation(s.topic(),score,s.mastery()<40?"RETEACH":s.daysSincePractice()>14?"SPACED_REVIEW":"PRACTICE");}).sorted(Comparator.comparingInt(Recommendation::score).reversed().thenComparing(Recommendation::topic)).limit(limit).toList();}
}