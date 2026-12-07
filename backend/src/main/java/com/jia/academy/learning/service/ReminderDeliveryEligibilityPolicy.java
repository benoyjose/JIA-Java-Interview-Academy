package com.jia.academy.learning.service;
import java.time.LocalTime;
import java.util.Objects;
/** Pure delivery gate evaluated immediately before dispatching a learner reminder. */
public final class ReminderDeliveryEligibilityPolicy {
 private ReminderDeliveryEligibilityPolicy() {}
 public enum Decision { SEND, DISABLED, CHANNEL_DISABLED, NO_ACTIVE_DEVICE, QUIET_HOURS }
 public static Decision evaluate(boolean enabled, boolean channelEnabled, boolean hasActiveDevice, LocalTime localTime, LocalTime quietStart, LocalTime quietEnd) {
  Objects.requireNonNull(localTime, "localTime");
  if ((quietStart == null) != (quietEnd == null)) throw new IllegalArgumentException("Quiet start and end must be configured together");
  if (quietStart != null && quietStart.equals(quietEnd)) throw new IllegalArgumentException("Quiet start and end must differ");
  if (!enabled) return Decision.DISABLED;
  if (!channelEnabled) return Decision.CHANNEL_DISABLED;
  if (!hasActiveDevice) return Decision.NO_ACTIVE_DEVICE;
  if (quietStart != null && isQuiet(localTime, quietStart, quietEnd)) return Decision.QUIET_HOURS;
  return Decision.SEND;
 }
 static boolean isQuiet(LocalTime time, LocalTime start, LocalTime end) {
  return start.isBefore(end) ? !time.isBefore(start) && time.isBefore(end) : !time.isBefore(start) || time.isBefore(end);
 }
}