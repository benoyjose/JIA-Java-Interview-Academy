package com.jia.academy.learning.service;

/** Provider boundary for privacy-safe learner reminder delivery. */
public interface ReminderPushGateway {
    DeliveryResult send(PushMessage message);

    record PushMessage(String idempotencyKey, String token, String platform,
                       String title, String body, String deepLink) {}
    record DeliveryResult(boolean delivered, boolean retryable, boolean invalidToken,
                          String providerMessageId, String errorCode) {}
}
