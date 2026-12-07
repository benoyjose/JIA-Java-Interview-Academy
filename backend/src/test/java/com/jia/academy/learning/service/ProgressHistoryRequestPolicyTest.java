package com.jia.academy.learning.service;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;
class ProgressHistoryRequestPolicyTest {
 @Test void pageSizeDefaultsAndAcceptsInclusiveBounds() {
  assertEquals(30,ProgressHistoryRequestPolicy.pageSize(null));
  assertEquals(1,ProgressHistoryRequestPolicy.pageSize(1));
  assertEquals(100,ProgressHistoryRequestPolicy.pageSize(100));
 }
 @Test void pageSizeRejectsOutOfRangeValues() {
  for(int size:new int[]{-1,0,101,Integer.MAX_VALUE}) assertThrows(IllegalArgumentException.class,()->ProgressHistoryRequestPolicy.pageSize(size));
 }
 @Test void eventTypeIsNormalizedAndAllowListed() {
  assertEquals("LESSON_COMPLETED",ProgressHistoryRequestPolicy.eventType(" lesson_completed "));
  assertNull(ProgressHistoryRequestPolicy.eventType("  "));
  assertNull(ProgressHistoryRequestPolicy.eventType(null));
  assertThrows(IllegalArgumentException.class,()->ProgressHistoryRequestPolicy.eventType("DROP TABLE"));
 }
 @Test void cursorIsTrimmedAndBounded() {
  assertEquals("abc",ProgressHistoryRequestPolicy.cursor(" abc "));
  assertNull(ProgressHistoryRequestPolicy.cursor(" "));
  assertThrows(IllegalArgumentException.class,()->ProgressHistoryRequestPolicy.cursor("x".repeat(513)));
  assertThrows(IllegalArgumentException.class,()->ProgressHistoryRequestPolicy.cursor("abc\nxyz"));
 }
}