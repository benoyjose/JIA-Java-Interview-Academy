package com.jia.academy.learning.service;

import java.sql.Timestamp;
import java.time.Instant;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Idempotent outbox producer and bounded push dispatcher for opted-in learners. */
@Service
@ConditionalOnProperty(name = "jia.push.enabled", havingValue = "true")
public class ReminderDispatchService {
    private static final int MAX_ATTEMPTS = 8;
    private static final int MAX_BATCH = 100;
    private final JdbcTemplate jdbc;
    private final ReminderPushGateway gateway;

    public ReminderDispatchService(JdbcTemplate jdbc, ReminderPushGateway gateway) {
        this.jdbc = jdbc;
        this.gateway = gateway;
    }

    /** Enqueue one daily reminder per active device; recent progress suppresses stale nudges. */
    @Transactional
    public int enqueueDueReminders(Instant now) {
        List<PreferenceDevice> candidates = jdbc.query("""
                SELECT p.user_id,p.timezone,p.reminder_time,p.quiet_start,p.quiet_end,
                       d.id AS device_id,d.platform,d.token_value
                FROM learner_reminder_preferences p
                JOIN learner_device_push_tokens d ON d.user_id=p.user_id AND d.active=true
                WHERE p.enabled=true
                ORDER BY p.user_id,d.id
                """, (rs, row) -> new PreferenceDevice(
                rs.getObject("user_id", UUID.class), rs.getString("timezone"),
                rs.getTime("reminder_time").toLocalTime(),
                rs.getTime("quiet_start") == null ? null : rs.getTime("quiet_start").toLocalTime(),
                rs.getTime("quiet_end") == null ? null : rs.getTime("quiet_end").toLocalTime(),
                rs.getObject("device_id", UUID.class), rs.getString("platform"), rs.getString("token_value")));
        int inserted = 0;
        for (PreferenceDevice candidate : candidates) {
            ZoneId zone;
            try { zone = ZoneId.of(candidate.timezone()); }
            catch (RuntimeException invalidZone) { continue; }
            var localNow = now.atZone(zone);
            var due = StudyReminderSchedulePolicy.nextOccurrence(
                    new StudyReminderSchedulePolicy.Preferences(true, candidate.reminderTime(),
                            candidate.quietStart(), candidate.quietEnd()),
                    localNow.minusSeconds(62));
            if (due.isEmpty() || due.get().isAfter(localNow)
                    || due.get().isBefore(localNow.minusSeconds(62))) continue;

            Instant dayStart = localNow.toLocalDate().atStartOfDay(zone).toInstant();
            Boolean studiedToday = jdbc.queryForObject("""
                    SELECT EXISTS (
                        SELECT 1 FROM learner_progress_events
                        WHERE user_id=? AND occurred_at>=? AND occurred_at<=?
                    )
                    """, Boolean.class, candidate.userId(), Timestamp.from(dayStart), Timestamp.from(now));
            if (Boolean.TRUE.equals(studiedToday)) continue;
            String dedupeKey = "study-reminder:" + localNow.toLocalDate() + ":"
                    + zone.getId() + ":" + candidate.reminderTime();
            int changed = jdbc.update("""
                    INSERT INTO learner_push_notification_outbox
                        (id,user_id,device_token_id,dedupe_key,notification_type,title,body,payload,status,
                         attempts,next_attempt_at,created_at,updated_at)
                    VALUES (?,?,?,?,?,'Time for your study session',
                        'Your daily study reminder is ready.','{"deepLink":"/study-plan"}'::jsonb,
                        'PENDING',0,?,?,?)
                    ON CONFLICT (user_id,device_token_id,dedupe_key) DO NOTHING
                    """, UUID.randomUUID(), candidate.userId(), candidate.deviceId(), dedupeKey,
                    "DAILY_STUDY", Timestamp.from(now), Timestamp.from(now), Timestamp.from(now));
            inserted += changed;
        }
        return inserted;
    }

    /** Expired claims return to the queue; attempts remain bounded and visible. */
    @Transactional
    public int recoverExpiredClaims(Instant now) {
        return jdbc.update("""
                UPDATE learner_push_notification_outbox
                SET status=CASE WHEN attempts>=? THEN 'FAILED' ELSE 'PENDING' END,
                    next_attempt_at=?,lease_expires_at=NULL,last_error_code='DELIVERY_LEASE_EXPIRED',
                    updated_at=?
                WHERE status='SENDING' AND lease_expires_at<=?
                """, MAX_ATTEMPTS, Timestamp.from(now), Timestamp.from(now), Timestamp.from(now));
    }

    /** Claim rows conditionally so concurrent schedulers cannot send the same row at once. */
    public int dispatchPending(Instant now) {
        List<UUID> ids = jdbc.query("""
                SELECT id FROM learner_push_notification_outbox
                WHERE status='PENDING' AND next_attempt_at<=?
                ORDER BY next_attempt_at,created_at LIMIT ?
                """, (rs, row) -> rs.getObject("id", UUID.class), Timestamp.from(now), MAX_BATCH);
        int delivered = 0;
        for (UUID id : ids) {
            int claimed = jdbc.update("""
                    UPDATE learner_push_notification_outbox
                    SET status='SENDING',attempts=attempts+1,lease_expires_at=?,
                        updated_at=?
                    WHERE id=? AND status='PENDING' AND next_attempt_at<=?
                    """, Timestamp.from(now.plusSeconds(120)), Timestamp.from(now), id, Timestamp.from(now));
            if (claimed != 1) continue;
            OutboxMessage message = jdbc.query("""
                    SELECT o.id,o.user_id,o.device_token_id,o.dedupe_key,o.attempts,o.title,o.body,
                           d.platform,d.token_value,d.active
                    FROM learner_push_notification_outbox o
                    JOIN learner_device_push_tokens d ON d.id=o.device_token_id
                    WHERE o.id=?
                    """, (rs, row) -> new OutboxMessage(
                    rs.getObject("id", UUID.class), rs.getObject("user_id", UUID.class),
                    rs.getObject("device_token_id", UUID.class), rs.getString("dedupe_key"),
                    rs.getInt("attempts"), rs.getString("title"), rs.getString("body"),
                    rs.getString("platform"), rs.getString("token_value"), rs.getBoolean("active")), id)
                    .stream().findFirst().orElse(null);
            if (message == null || !message.active()) {
                markCancelled(id, now);
                continue;
            }
            ReminderPushGateway.DeliveryResult result = gateway.send(new ReminderPushGateway.PushMessage(
                    message.dedupeKey(), message.token(), message.platform(),
                    message.title(), message.body(), "/study-plan"));
            if (result.delivered()) {
                jdbc.update("""
                        UPDATE learner_push_notification_outbox
                        SET status='DELIVERED',provider_message_id=?,last_error_code=NULL,
                            delivered_at=?,lease_expires_at=NULL,updated_at=?
                        WHERE id=? AND status='SENDING'
                        """, result.providerMessageId(), Timestamp.from(now), Timestamp.from(now), id);
                delivered++;
            } else if (result.invalidToken()) {
                jdbc.update("UPDATE learner_device_push_tokens SET active=false,updated_at=? WHERE id=?",
                        Timestamp.from(now), message.deviceTokenId());
                markFailed(id, now, "INVALID_DEVICE_TOKEN");
            } else if (result.retryable() && message.attempts() < MAX_ATTEMPTS) {
                long delaySeconds = Math.min(900, 2L << Math.min(message.attempts() - 1, 9));
                jdbc.update("""
                        UPDATE learner_push_notification_outbox
                        SET status='PENDING',next_attempt_at=?,lease_expires_at=NULL,
                            last_error_code=?,updated_at=?
                        WHERE id=? AND status='SENDING'
                        """, Timestamp.from(now.plusSeconds(delaySeconds)), safeError(result.errorCode()),
                        Timestamp.from(now), id);
            } else {
                markFailed(id, now, safeError(result.errorCode()));
            }
        }
        return delivered;
    }

    private void markCancelled(UUID id, Instant now) {
        jdbc.update("UPDATE learner_push_notification_outbox SET status='CANCELLED',lease_expires_at=NULL,updated_at=? WHERE id=? AND status='SENDING'",
                Timestamp.from(now), id);
    }

    private void markFailed(UUID id, Instant now, String error) {
        jdbc.update("""
                UPDATE learner_push_notification_outbox SET status='FAILED',last_error_code=?,
                    lease_expires_at=NULL,updated_at=? WHERE id=? AND status='SENDING'
                """, error, Timestamp.from(now), id);
    }

    static String safeError(String value) {
        if (value == null || !value.matches("[A-Z0-9_]{1,80}")) return "DELIVERY_FAILED";
        return value;
    }

    private record PreferenceDevice(UUID userId, String timezone, LocalTime reminderTime,
            LocalTime quietStart, LocalTime quietEnd, UUID deviceId, String platform, String token) {}
    private record OutboxMessage(UUID id, UUID userId, UUID deviceTokenId, String dedupeKey,
            int attempts, String title, String body, String platform, String token, boolean active) {}
}
