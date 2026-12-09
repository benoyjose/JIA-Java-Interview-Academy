package com.jia.academy.learning.api;

import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class LearnerDeviceTokenControllerTest {
    @Test
    void acceptsAndroidAndIosTokens() {
        LearnerDeviceTokenController.validate(new LearnerDeviceTokenController.DeviceTokenRequest(
            "ANDROID", "a".repeat(32)));
        LearnerDeviceTokenController.validate(new LearnerDeviceTokenController.DeviceTokenRequest(
            "ios", "b".repeat(32)));
    }

    @Test
    void rejectsUnsupportedPlatformAndMissingOrMalformedTokens() {
        assertBadRequest(null);
        assertBadRequest(new LearnerDeviceTokenController.DeviceTokenRequest("WEB", "a".repeat(32)));
        assertBadRequest(new LearnerDeviceTokenController.DeviceTokenRequest("ANDROID", "short"));
        assertBadRequest(new LearnerDeviceTokenController.DeviceTokenRequest("IOS", "token with spaces 123456"));
        assertBadRequest(new LearnerDeviceTokenController.DeviceTokenRequest("IOS", "x".repeat(4097)));
    }

    @Test
    void hashesAreStableAndDoNotExposeTheProviderToken() {
        String token = "provider-token-value-123456789";
        String hash = LearnerDeviceTokenController.sha256(token);
        assertEquals(64, hash.length());
        assertEquals(hash, LearnerDeviceTokenController.sha256(token));
        assertNotEquals(token, hash);
        assertNotEquals(hash, LearnerDeviceTokenController.sha256(token + "-rotated"));
    }

    private static void assertBadRequest(LearnerDeviceTokenController.DeviceTokenRequest request) {
        ResponseStatusException error = assertThrows(ResponseStatusException.class,
            () -> LearnerDeviceTokenController.validate(request));
        assertEquals(400, error.getStatusCode().value());
    }
}
