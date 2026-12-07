package com.jia.academy.learning.service;

import static org.junit.jupiter.api.Assertions.*;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.time.Instant;
import java.time.Clock;
import java.time.ZoneOffset;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class ProgressEventValidationTest {
    @Test void batchReceiptDeclaresAllOrNothingAtomicity() {
        var receipt = new ProgressEventService.BatchReceipt(
                ProgressEventService.BATCH_ATOMICITY, List.of(), 0, 0);
        assertEquals("ALL_OR_NOTHING", receipt.atomicity());
        assertEquals(0, receipt.acceptedCount());
        assertEquals(0, receipt.duplicateCount());
    }

    private final ObjectMapper mapper = new ObjectMapper();

    @Test void eventIdentityConflictExposesStableMachineReadableCode() {
        var conflict = ProgressEventService.eventIdConflict("event body changed");
        assertEquals(org.springframework.http.HttpStatus.CONFLICT, conflict.getStatusCode());
        assertTrue(conflict.getReason().startsWith("PROGRESS_EVENT_ID_CONFLICT:"));
    }

    @Test void batchSizeIsBoundedAndRejectsEmptyInput() {
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.validateBatchSize(null));
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.validateBatchSize(List.of()));
        var request = new ProgressEventService.EventRequest(UUID.randomUUID(),
                "LESSON_STARTED", java.time.Instant.now(), null, null);
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.validateBatchSize(
                java.util.Collections.nCopies(101, request)));
        assertDoesNotThrow(() -> ProgressEventService.validateBatchSize(List.of(request)));
    }

    @Test void aggregateBatchPayloadBytesAreBoundedBeforeDatabaseWork() throws Exception {
        var requests = new java.util.ArrayList<ProgressEventService.EventRequest>();
        for (int index = 0; index < 33; index++) {
            var payload = mapper.createObjectNode().put("value", "x".repeat(8_192));
            requests.add(new ProgressEventService.EventRequest(UUID.randomUUID(), "QUESTION_ANSWERED",
                    java.time.Instant.now(), null, payload));
        }
        assertThrows(ResponseStatusException.class,
                () -> ProgressEventService.validateBatchPayloadBytes(requests));

        var small = new ProgressEventService.EventRequest(UUID.randomUUID(), "QUESTION_ANSWERED",
                java.time.Instant.now(), null, mapper.createObjectNode().put("value", "ok"));
        assertDoesNotThrow(() -> ProgressEventService.validateBatchPayloadBytes(List.of(small)));
    }

    @Test void explicitAcademyMustBelongToAuthenticatedLearner() {
        UUID member = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        assertEquals(member, ProgressEventService.requireAcademyMembership(List.of(member), member));
        assertThrows(ResponseStatusException.class,
                () -> ProgressEventService.requireAcademyMembership(List.of(member), other));
        assertThrows(ResponseStatusException.class,
                () -> ProgressEventService.requireAcademyMembership(List.of(member), null));
    }

    @Test void academyMembershipMustExistInsteadOfThrowingUnexpectedIndexException() {
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.requireAcademyId(List.of()));
        UUID academy = UUID.randomUUID();
        assertEquals(academy, ProgressEventService.requireAcademyId(List.of(academy)));
    }

    @Test void rejectsSensitiveFieldsRecursivelyAndCaseInsensitively() throws Exception {
        var nested = mapper.readTree("{\"metadata\":{\"Answer_Key\":\"secret\"}}");
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.validatePayload(nested));
        var token = mapper.readTree("{\"accessToken\":\"x\"}");
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.validatePayload(token));
    }

    @Test void rejectsExcessivelyNestedOrWidePayloadsBeforePersistence() throws Exception {
        String nestedJson = "{\"value\":".repeat(18) + "0" + "}".repeat(18);
        assertThrows(ResponseStatusException.class,
                () -> ProgressEventService.validatePayload(mapper.readTree(nestedJson)));

        var wide = mapper.createObjectNode();
        var values = wide.putArray("values");
        for (int index = 0; index < 1_001; index++) values.add(index);
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.validatePayload(wide));
    }

    @Test void acceptsSmallNonSensitiveEventMetadata() throws Exception {
        var payload = mapper.readTree("{\"section\":\"collections\",\"elapsedMs\":4500}");
        assertDoesNotThrow(() -> ProgressEventService.validatePayload(payload));
    }

    @Test void validatesFieldsRequiredForLearnerProjectionEvents() throws Exception {
        var progress = mapper.readTree("{\"contentRevision\":3,\"progressPercent\":67.5,\"lastPosition\":{\"scrollOffsetPx\":10}}");
        assertDoesNotThrow(() -> ProgressEventService.validateProjectionEvent("LESSON_STARTED", "streams", progress));
        var completed = mapper.readTree("{\"contentRevision\":3,\"progressPercent\":100}");
        assertDoesNotThrow(() -> ProgressEventService.validateProjectionEvent("LESSON_COMPLETED", "streams", completed));
        var bookmark = mapper.readTree("{\"bookmarked\":false}");
        assertDoesNotThrow(() -> ProgressEventService.validateProjectionEvent("BOOKMARK_CHANGED", "streams", bookmark));
        assertThrows(ResponseStatusException.class, () ->
                ProgressEventService.validateProjectionEvent("LESSON_STARTED", null, progress));
        assertThrows(ResponseStatusException.class, () ->
                ProgressEventService.validateProjectionEvent("LESSON_COMPLETED", "streams", progress));
        assertThrows(ResponseStatusException.class, () ->
                ProgressEventService.validateProjectionEvent("BOOKMARK_CHANGED", "streams", mapper.readTree("{\"bookmarked\":\"false\"}")));
    }

    @Test void validatesFirstPartyConfidenceEvidenceAndBounds() throws Exception {
        var valid = mapper.readTree("{\"topicSlug\":\"streams\",\"confidencePercent\":80}");
        assertDoesNotThrow(() -> ProgressEventService.validateConfidenceEvent("CONFIDENCE_RECORDED", valid));
        assertDoesNotThrow(() -> ProgressEventService.validateProjectionEvent("CONFIDENCE_RECORDED", null, valid));
        var zero = mapper.readTree("{\"topicSlug\":\"streams\",\"confidencePercent\":0}");
        var hundred = mapper.readTree("{\"topicSlug\":\"streams\",\"confidencePercent\":100}");
        assertDoesNotThrow(() -> ProgressEventService.validateConfidenceEvent("CONFIDENCE_RECORDED", zero));
        assertDoesNotThrow(() -> ProgressEventService.validateConfidenceEvent("CONFIDENCE_RECORDED", hundred));
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.validateConfidenceEvent(
                "CONFIDENCE_RECORDED", mapper.readTree("{\"topicSlug\":\"streams\",\"confidencePercent\":101}")));
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.validateConfidenceEvent(
                "CONFIDENCE_RECORDED", mapper.readTree("{\"topicSlug\":\" \",\"confidencePercent\":50}")));
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.validateConfidenceEvent(
                "CONFIDENCE_RECORDED", mapper.readTree("{\"topicSlug\":\"streams\",\"confidencePercent\":\"50\"}")));
    }

    @Test void occurredAtFutureSkewUsesAnExactDeterministicFiveMinuteBoundary() {
        Instant now = Instant.parse("2026-12-07T10:00:00Z");
        Clock clock = Clock.fixed(now, ZoneOffset.UTC);

        assertDoesNotThrow(() -> ProgressEventService.validateOccurredAt(now, clock));
        assertDoesNotThrow(() -> ProgressEventService.validateOccurredAt(now.plusSeconds(300), clock));
        assertThrows(ResponseStatusException.class,
                () -> ProgressEventService.validateOccurredAt(now.plusSeconds(301), clock));
        assertThrows(ResponseStatusException.class,
                () -> ProgressEventService.validateOccurredAt(null, clock));
        assertThrows(IllegalArgumentException.class,
                () -> ProgressEventService.validateOccurredAt(now, null));
    }

    @Test void batchCannotReuseEventIdForDifferentPayload() throws Exception {
        UUID id = UUID.randomUUID();
        var time = java.time.Instant.now();
        var first = new ProgressEventService.EventRequest(id, "LESSON_STARTED", time,
                "streams", mapper.readTree("{\"contentRevision\":1,\"progressPercent\":10}"));
        var conflict = new ProgressEventService.EventRequest(id, "LESSON_STARTED", time,
                "streams", mapper.readTree("{\"contentRevision\":1,\"progressPercent\":90}"));
        assertThrows(ResponseStatusException.class, () ->
                ProgressEventService.validateBatchEventIdentity(List.of(first, conflict)));
    }

    @Test void identicalRepeatedEventInBatchRemainsIdempotent() throws Exception {
        UUID id = UUID.randomUUID();
        var time = java.time.Instant.now();
        var event = new ProgressEventService.EventRequest(id, "QUESTION_ANSWERED", time,
                "streams", mapper.readTree("{\"questionId\":\"q-1\"}"));
        assertDoesNotThrow(() -> ProgressEventService.validateBatchEventIdentity(List.of(event, event)));
    }

    @Test void eventIdentityCoversEveryProjectionField() throws Exception {
        UUID id = UUID.randomUUID();
        var time = java.time.Instant.parse("2026-12-03T10:00:00Z");
        var payload = mapper.readTree("{\"contentRevision\":2,\"progressPercent\":40}");
        var original = new ProgressEventService.EventRequest(id, "LESSON_STARTED", time, "streams", payload);
        var conflicts = List.of(
                new ProgressEventService.EventRequest(id, "LESSON_COMPLETED", time, "streams", payload),
                new ProgressEventService.EventRequest(id, "LESSON_STARTED", time.plusSeconds(1), "streams", payload),
                new ProgressEventService.EventRequest(id, "LESSON_STARTED", time, "collections", payload),
                new ProgressEventService.EventRequest(id, "LESSON_STARTED", time, "streams",
                        mapper.readTree("{\"contentRevision\":2,\"progressPercent\":41}"))
        );
        for (var conflict : conflicts) {
            assertThrows(ResponseStatusException.class,
                    () -> ProgressEventService.validateBatchEventIdentity(List.of(original, conflict)));
        }
    }

    @Test void eventIdentityUsesTheSameCaseAndWhitespaceNormalizationAsPersistence() throws Exception {
        UUID id = UUID.randomUUID();
        var time = java.time.Instant.parse("2026-12-03T10:00:00Z");
        var payload = mapper.readTree("{\"contentRevision\":2,\"progressPercent\":40}");
        var first = new ProgressEventService.EventRequest(id, " lesson_started ", time, "streams", payload);
        var retry = new ProgressEventService.EventRequest(id, "LESSON_STARTED", time, "streams", payload);
        assertDoesNotThrow(() -> ProgressEventService.validateBatchEventIdentity(List.of(first, retry)));
    }

    @Test void eventIdentityTreatsJsonObjectKeyOrderAsEquivalent() throws Exception {
        UUID id = UUID.randomUUID();
        var time = java.time.Instant.parse("2026-12-03T10:00:00Z");
        var first = new ProgressEventService.EventRequest(id, "QUESTION_ANSWERED", time,
                "streams", mapper.readTree("{\"answer\":\"A\",\"elapsedMs\":1200}"));
        var replay = new ProgressEventService.EventRequest(id, "QUESTION_ANSWERED", time,
                "streams", mapper.readTree("{\"elapsedMs\":1200,\"answer\":\"A\"}"));
        assertDoesNotThrow(() -> ProgressEventService.validateBatchEventIdentity(List.of(first, replay)));
    }

    @Test void projectionPositionOrderingIsStableForOutOfOrderAndEqualTimestampEvents() {
        // Contract: projection uses the latest event-time tuple, with UUID as a deterministic tie-break.
        assertTrue(ProgressEventService.isProjectionEventNewer(
                java.time.Instant.parse("2026-11-24T10:00:01Z"), UUID.fromString("00000000-0000-0000-0000-000000000001"),
                java.time.Instant.parse("2026-11-24T10:00:00Z"), UUID.fromString("00000000-0000-0000-0000-000000000002")));
        assertFalse(ProgressEventService.isProjectionEventNewer(
                java.time.Instant.parse("2026-11-24T10:00:00Z"), UUID.fromString("00000000-0000-0000-0000-000000000002"),
                java.time.Instant.parse("2026-11-24T10:00:01Z"), UUID.fromString("00000000-0000-0000-0000-000000000001")));
        assertTrue(ProgressEventService.isProjectionEventNewer(
                java.time.Instant.parse("2026-11-24T10:00:00Z"), UUID.fromString("00000000-0000-0000-0000-000000000002"),
                java.time.Instant.parse("2026-11-24T10:00:00Z"), UUID.fromString("00000000-0000-0000-0000-000000000001")));
    }
    @Test void eventIdentityCannotBeReusedForAnotherLessonOrTimestamp() throws Exception {
        UUID id = UUID.randomUUID();
        var occurredAt = java.time.Instant.parse("2026-12-03T10:00:00Z");
        var payload = mapper.createObjectNode().put("contentRevision", 1).put("progressPercent", 20);
        var original = new ProgressEventService.EventRequest(id, "LESSON_STARTED",
                occurredAt, "streams", payload);
        var otherLesson = new ProgressEventService.EventRequest(id, "LESSON_STARTED",
                occurredAt, "collections", payload);
        var otherTime = new ProgressEventService.EventRequest(id, "LESSON_STARTED",
                occurredAt.plusSeconds(1), "streams", payload);

        assertThrows(ResponseStatusException.class,
                () -> ProgressEventService.validateBatchEventIdentity(List.of(original, otherLesson)));
        assertThrows(ResponseStatusException.class,
                () -> ProgressEventService.validateBatchEventIdentity(List.of(original, otherTime)));
    }

    @Test void eventTimestampRejectsFutureClockSkewAndAcceptsCurrentOrPastEvents() {
        assertDoesNotThrow(() -> ProgressEventService.validateOccurredAt(java.time.Instant.now()));
        assertDoesNotThrow(() -> ProgressEventService.validateOccurredAt(java.time.Instant.now().minusSeconds(86_400)));
        assertThrows(ResponseStatusException.class, () ->
                ProgressEventService.validateOccurredAt(java.time.Instant.now().plusSeconds(301)));
        assertThrows(ResponseStatusException.class, () -> ProgressEventService.validateOccurredAt(null));
    }
}
