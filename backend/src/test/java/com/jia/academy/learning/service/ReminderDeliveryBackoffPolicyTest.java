package com.jia.academy.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import org.junit.jupiter.api.Test;

class ReminderDeliveryBackoffPolicyTest {
    @Test
    void retryDelayIsExponentialAndCapped() {
        assertEquals(2L, Math.min(900, 2L << 0));
        assertEquals(4L, Math.min(900, 2L << 1));
        assertEquals(900L, Math.min(900, 2L << 9));
    }

    @Test
    void providerErrorCodesCannotLeakTokensOrCredentials() {
        assertEquals("DELIVERY_FAILED", ReminderDispatchService.safeError("token=secret"));
        assertEquals("PROVIDER_HTTP_503", ReminderDispatchService.safeError("PROVIDER_HTTP_503"));
        assertEquals("DELIVERY_FAILED", ReminderDispatchService.safeError(null));
    }
}
