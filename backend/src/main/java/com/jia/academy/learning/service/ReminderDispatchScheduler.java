package com.jia.academy.learning.service;

import java.time.Instant;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Scheduler is inert by default and activates only after a push provider is configured. */
@Component
@EnableScheduling
@ConditionalOnProperty(name = "jia.push.enabled", havingValue = "true")
public class ReminderDispatchScheduler {
    private final ReminderDispatchService dispatch;

    public ReminderDispatchScheduler(ReminderDispatchService dispatch) {
        this.dispatch = dispatch;
    }

    @Scheduled(fixedDelayString = "${jia.push.poll-ms:60000}")
    public void run() {
        Instant now = Instant.now();
        dispatch.recoverExpiredClaims(now);
        dispatch.enqueueDueReminders(now);
        dispatch.dispatchPending(now);
    }
}
