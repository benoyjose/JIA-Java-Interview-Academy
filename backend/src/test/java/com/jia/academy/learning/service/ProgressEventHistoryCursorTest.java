package com.jia.academy.learning.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Base64;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

class ProgressEventHistoryCursorTest {
    @Test
    void cursorRoundTripsTimestampAndEventIdForStablePagination() {
        var eventId = UUID.fromString("7a000000-0000-0000-0000-000000000001");
        var occurredAt = Instant.parse("2026-12-04T10:15:30.123Z");
        var item = new ProgressEventService.HistoryItem(eventId, "LESSON_COMPLETED", occurredAt, "java-streams");

        var encoded = ProgressEventService.encodeCursor(item);
        var decoded = ProgressEventService.decodeCursor(encoded);

        assertEquals(occurredAt, decoded.occurredAt());
        assertEquals(eventId, decoded.eventId());
    }

    @Test
    void blankCursorStartsAtTheNewestHistoryPage() {
        assertNull(ProgressEventService.decodeCursor(null));
        assertNull(ProgressEventService.decodeCursor("  "));
    }

    @Test
    void malformedBase64AndCursorShapeReturnBadRequest() {
        assertBadCursor("not-base64");
        assertBadCursor(Base64.getUrlEncoder().withoutPadding()
                .encodeToString("only-one-part".getBytes(StandardCharsets.UTF_8)));
    }

    @Test
    void invalidTimestampAndEventIdReturnBadRequest() {
        assertBadCursor(Base64.getUrlEncoder().withoutPadding()
                .encodeToString("not-an-instant|7a000000-0000-0000-0000-000000000001".getBytes(StandardCharsets.UTF_8)));
        assertBadCursor(Base64.getUrlEncoder().withoutPadding()
                .encodeToString("2026-12-04T10:15:30Z|not-a-uuid".getBytes(StandardCharsets.UTF_8)));
    }

    private static void assertBadCursor(String value) {
        var error = assertThrows(ResponseStatusException.class,
                () -> ProgressEventService.decodeCursor(value));
        assertEquals(HttpStatus.BAD_REQUEST, error.getStatusCode());
    }
}
