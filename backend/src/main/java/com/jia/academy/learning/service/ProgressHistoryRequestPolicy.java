package com.jia.academy.learning.service;
import java.util.Locale;
import java.util.Set;
/** Validates public paging/filter inputs before history queries reach PostgreSQL. */
public final class ProgressHistoryRequestPolicy {
 public static final int DEFAULT_PAGE_SIZE=30, MAX_PAGE_SIZE=100;
 private static final Set<String> EVENT_TYPES=Set.of("LESSON_STARTED","LESSON_COMPLETED","QUESTION_ANSWERED","QUIZ_SUBMITTED","BOOKMARK_CHANGED","REVIEW_COMPLETED","CONFIDENCE_RECORDED");
 private ProgressHistoryRequestPolicy() {}
 public static int pageSize(Integer requested) {
  int size=requested==null?DEFAULT_PAGE_SIZE:requested;
  if(size<1||size>MAX_PAGE_SIZE) throw new IllegalArgumentException("History page size must be between 1 and "+MAX_PAGE_SIZE);
  return size;
 }
 public static String eventType(String requested) {
  if(requested==null||requested.isBlank()) return null;
  String normalized=requested.trim().toUpperCase(Locale.ROOT);
  if(!EVENT_TYPES.contains(normalized)) throw new IllegalArgumentException("Unsupported progress event type filter");
  return normalized;
 }
 public static String cursor(String requested) {
  if(requested==null||requested.isBlank()) return null;
  String normalized=requested.trim();
  if(normalized.length()>512||normalized.chars().anyMatch(Character::isISOControl)) throw new IllegalArgumentException("History cursor is invalid");
  return normalized;
 }
}