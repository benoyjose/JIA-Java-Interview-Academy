package com.jia.academy.learning;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.jia.academy.learning.service.ProgressEventService;
import com.jia.academy.security.CurrentUser;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.server.ResponseStatusException;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@Testcontainers
class ProgressEventServicePostgresIntegrationTest {
    private static final UUID JIA_ACADEMY = UUID.fromString("50000000-0000-0000-0000-000000000001");
    @Container
    private static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18.7-alpine")
            .withDatabaseName("jia_progress_test").withUsername("jia").withPassword("jia_test_only");

    private static JdbcTemplate jdbc;
    private static ProgressEventService service;
    private static TransactionTemplate transactions;
    private static ObjectMapper mapper;
    private static CurrentUser learner;

    @BeforeAll
    static void migrate() {
        Flyway.configure().dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration").load().migrate();
        var dataSource = new DriverManagerDataSource(POSTGRES.getJdbcUrl(),
                POSTGRES.getUsername(), POSTGRES.getPassword());
        jdbc = new JdbcTemplate(dataSource);
        transactions = new TransactionTemplate(new DataSourceTransactionManager(dataSource));
        mapper = new ObjectMapper();
        service = new ProgressEventService(jdbc, mapper);
        learner = user("Progress learner", "progress-learner@example.test");
    }

    @Test
    void concurrentIdenticalEventSubmissionsProduceOneAcceptanceAndOneDuplicate() throws Exception {
        UUID eventId = UUID.randomUUID();
        var event = event(eventId, "QUESTION_ANSWERED", Instant.now().minusSeconds(5), "question-42");
        CountDownLatch ready = new CountDownLatch(2);
        CountDownLatch start = new CountDownLatch(1);
        try (var executor = Executors.newFixedThreadPool(2)) {
            var first = executor.submit(() -> appendAfterBarrier(ready, start, event));
            var second = executor.submit(() -> appendAfterBarrier(ready, start, event));
            assertThat(ready.await(5, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            var receipts = List.of(first.get(20, TimeUnit.SECONDS), second.get(20, TimeUnit.SECONDS));
            assertThat(receipts.stream().mapToInt(ProgressEventService.BatchReceipt::acceptedCount).sum()).isEqualTo(1);
            assertThat(receipts.stream().mapToInt(ProgressEventService.BatchReceipt::duplicateCount).sum()).isEqualTo(1);
        }
        assertThat(countEvents(eventId)).isEqualTo(1);
    }

    @Test
    void invalidEventRollsBackEarlierRowsInTheSameAtomicBatch() {
        UUID firstId = UUID.randomUUID();
        UUID secondId = UUID.randomUUID();
        var valid = event(firstId, "QUESTION_ANSWERED", Instant.now().minusSeconds(5), "question-valid");
        var invalid = event(secondId, "UNSUPPORTED_EVENT", Instant.now().minusSeconds(4), "question-invalid");

        assertThatThrownBy(() -> transactions.execute(status ->
                service.appendBatch(learner, JIA_ACADEMY, List.of(valid, invalid))))
                .isInstanceOf(ResponseStatusException.class);
        assertThat(countEvents(firstId)).isZero();
        assertThat(countEvents(secondId)).isZero();
    }

    @Test
    void reusingAnEventIdWithDifferentContentReturnsConflictWithoutOverwritingEvidence() {
        UUID eventId = UUID.randomUUID();
        var original = event(eventId, "QUESTION_ANSWERED", Instant.now().minusSeconds(5), "question-original");
        transactions.execute(status -> service.appendBatch(learner, JIA_ACADEMY, List.of(original)));
        var changed = event(eventId, "QUESTION_ANSWERED", Instant.now().minusSeconds(4), "question-mutated");

        assertThatThrownBy(() -> transactions.execute(status ->
                service.appendBatch(learner, JIA_ACADEMY, List.of(changed))))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(409));
        assertThat(jdbc.queryForObject("""
                SELECT payload->>'questionId' FROM learner_progress_events
                WHERE user_id=? AND academy_code=? AND event_id=?
                """, String.class, learner.id(), JIA_ACADEMY.toString(), eventId))
                .isEqualTo("question-original");
    }

    @Test
    void learnerCannotWriteProgressIntoAnotherAcademy() {
        UUID otherAcademy = UUID.randomUUID();
        var event = event(UUID.randomUUID(), "QUESTION_ANSWERED", Instant.now().minusSeconds(5), "question-1");
        assertThatThrownBy(() -> transactions.execute(status ->
                service.appendBatch(learner, otherAcademy, List.of(event))))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(403));
    }

    private static ProgressEventService.BatchReceipt appendAfterBarrier(
            CountDownLatch ready, CountDownLatch start, ProgressEventService.EventRequest event) throws Exception {
        ready.countDown();
        if (!start.await(5, TimeUnit.SECONDS)) throw new IllegalStateException("Concurrency barrier timed out");
        return transactions.execute(status -> service.appendBatch(learner, JIA_ACADEMY, List.of(event)));
    }

    private static ProgressEventService.EventRequest event(UUID id, String type, Instant occurredAt, String questionId) {
        return new ProgressEventService.EventRequest(id, type, occurredAt, null,
                mapper.createObjectNode().put("questionId", questionId));
    }

    private static int countEvents(UUID eventId) {
        return jdbc.queryForObject("""
                SELECT COUNT(*) FROM learner_progress_events
                WHERE user_id=? AND academy_code=? AND event_id=?
                """, Integer.class, learner.id(), JIA_ACADEMY.toString(), eventId);
    }

    private static CurrentUser user(String name, String email) {
        UUID id = UUID.randomUUID();
        jdbc.update("INSERT INTO users(id,name,email,password_hash,status) VALUES (?,?,?,'test-hash','ACTIVE')",
                id, name, email);
        jdbc.update("INSERT INTO user_roles(user_id,role_id) SELECT ?,id FROM roles WHERE code='LEARNER'", id);
        return new CurrentUser(id, name, email, List.of("LEARNER"), List.of(), List.of(JIA_ACADEMY));
    }
}
