package com.jia.academy.learning.service;
import static org.junit.jupiter.api.Assertions.*;
import java.time.LocalTime;
import org.junit.jupiter.api.Test;
class ReminderDeliveryEligibilityPolicyTest {
 private ReminderDeliveryEligibilityPolicy.Decision decide(boolean enabled, boolean channel, boolean device, String time, String start, String end) {
  return ReminderDeliveryEligibilityPolicy.evaluate(enabled, channel, device, LocalTime.parse(time), start == null ? null : LocalTime.parse(start), end == null ? null : LocalTime.parse(end));
 }
 @Test void disabledAndUnavailablePrerequisitesFailClosed() {
  assertEquals(ReminderDeliveryEligibilityPolicy.Decision.DISABLED, decide(false,true,true,"10:00",null,null));
  assertEquals(ReminderDeliveryEligibilityPolicy.Decision.CHANNEL_DISABLED, decide(true,false,true,"10:00",null,null));
  assertEquals(ReminderDeliveryEligibilityPolicy.Decision.NO_ACTIVE_DEVICE, decide(true,true,false,"10:00",null,null));
 }
 @Test void overnightWindowIsStartInclusiveAndEndExclusive() {
  assertEquals(ReminderDeliveryEligibilityPolicy.Decision.QUIET_HOURS, decide(true,true,true,"22:00","22:00","07:00"));
  assertEquals(ReminderDeliveryEligibilityPolicy.Decision.QUIET_HOURS, decide(true,true,true,"06:59","22:00","07:00"));
  assertEquals(ReminderDeliveryEligibilityPolicy.Decision.SEND, decide(true,true,true,"07:00","22:00","07:00"));
 }
 @Test void daytimeAndDisabledQuietWindowsWork() {
  assertEquals(ReminderDeliveryEligibilityPolicy.Decision.QUIET_HOURS, decide(true,true,true,"12:00","12:00","13:00"));
  assertEquals(ReminderDeliveryEligibilityPolicy.Decision.SEND, decide(true,true,true,"12:00",null,null));
 }
 @Test void invalidQuietWindowIsRejected() {
  assertThrows(IllegalArgumentException.class, () -> decide(true,true,true,"10:00","22:00",null));
  assertThrows(IllegalArgumentException.class, () -> decide(true,true,true,"10:00","08:00","08:00"));
 }
}