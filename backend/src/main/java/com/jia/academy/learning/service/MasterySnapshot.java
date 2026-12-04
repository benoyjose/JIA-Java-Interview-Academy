package com.jia.academy.learning.service;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;

public record MasterySnapshot(String learnerId, Map<String, TopicMastery> topics, int overallPercent) {
 public record TopicMastery(int attempted,int correct,int confidencePercent) {
  public TopicMastery { if(attempted<0||correct<0||correct>attempted) throw new IllegalArgumentException("invalid attempt counts"); confidencePercent=Math.max(0,Math.min(100,confidencePercent)); }
  public int accuracyPercent(){return attempted==0?0:(int)Math.round(correct*100.0/attempted);}
  public int score(){return attempted==0?0:(int)Math.round(accuracyPercent()*0.7+confidencePercent*0.3);}
 }
 public MasterySnapshot {
  if(learnerId==null||learnerId.isBlank()) throw new IllegalArgumentException("learnerId required");
  topics=Map.copyOf(new TreeMap<>(topics));
  overallPercent=topics.isEmpty()?0:(int)Math.round(topics.values().stream().mapToInt(TopicMastery::score).average().orElse(0));
 }
 public List<String> atRiskTopics(){return topics.entrySet().stream().filter(e->e.getValue().score()<60).map(Map.Entry::getKey).sorted().toList();}
 public static MasterySnapshot from(String learnerId,Map<String,TopicMastery> topics){return new MasterySnapshot(learnerId,topics,0);}
}