package com.jia.academy.learning.service;
import java.util.Comparator;import java.util.List;
public final class WeaknessAnalytics {
 private WeaknessAnalytics(){}
 public record TopicSignal(String topic,int attempts,int wrong,int confidence){public TopicSignal{if(topic==null||topic.isBlank()||attempts<0||wrong<0||wrong>attempts)throw new IllegalArgumentException("invalid topic evidence");confidence=Math.max(0,Math.min(100,confidence));}}
 public record Weakness(String topic,int riskScore,String reason){}
 public static List<Weakness> rank(List<TopicSignal> signals,int limit){if(limit<1||limit>100)throw new IllegalArgumentException("limit must be 1..100");return signals.stream().map(s->{int error=s.attempts()==0?0:(int)Math.round(s.wrong()*100.0/s.attempts());int risk=Math.min(100,(int)Math.round(error*.65+(100-s.confidence())*.35));return new Weakness(s.topic(),risk,error>=40?"HIGH_ERROR_RATE":s.confidence()<50?"LOW_CONFIDENCE":"MIXED_SIGNAL");}).filter(w->w.riskScore()>0).sorted(Comparator.comparingInt(Weakness::riskScore).reversed().thenComparing(Weakness::topic)).limit(limit).toList();}
}