package com.jia.academy.learning.service;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

public final class SessionEvidenceLedger {
 private SessionEvidenceLedger() {}
 public record Event(String eventId,String learnerId,String sessionId,String questionId,boolean correct,int confidence,Instant occurredAt) {
  public Event { if(blank(eventId)||blank(learnerId)||blank(sessionId)||blank(questionId)||occurredAt==null) throw new IllegalArgumentException("event identity and timestamp are required"); confidence=Math.max(0,Math.min(100,confidence)); }
 }
 public record Summary(int attempts,int correct,int wrong,int averageConfidence,Instant latestEventAt) {}
 public static Summary summarize(String learnerId,List<Event> events) {
  if(blank(learnerId)) throw new IllegalArgumentException("learnerId required");
  Set<String> seen=new HashSet<>(); var own=events.stream().filter(e->e.learnerId().equals(learnerId)).filter(e->seen.add(e.eventId())).toList();
  int correct=(int)own.stream().filter(Event::correct).count();
  int confidence=own.isEmpty()?0:(int)Math.round(own.stream().mapToInt(Event::confidence).average().orElse(0));
  Instant latest=own.stream().map(Event::occurredAt).max(Instant::compareTo).orElse(null);
  return new Summary(own.size(),correct,own.size()-correct,confidence,latest);
 }
 private static boolean blank(String s){return s==null||s.isBlank();}
}