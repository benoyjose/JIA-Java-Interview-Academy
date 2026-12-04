package com.jia.academy.learning.service;
public final class MasteryProgressionPolicy {
 private MasteryProgressionPolicy(){}
 public enum Decision { ADVANCE, REPEAT, REVIEW }
 public record Evidence(int attempts,int correct,int confidence,int consecutiveCorrect,int recentWrong){}
 public static Decision decide(Evidence e){if(e.attempts()<0||e.correct()<0||e.correct()>e.attempts()||e.consecutiveCorrect()<0||e.recentWrong()<0)throw new IllegalArgumentException("invalid evidence");int confidence=Math.max(0,Math.min(100,e.confidence()));if(e.recentWrong()>=2||confidence<35)return Decision.REVIEW;if(e.attempts()>=3&&e.correct()/(double)e.attempts()>=.8&&e.consecutiveCorrect()>=2&&confidence>=70)return Decision.ADVANCE;return Decision.REPEAT;}
}