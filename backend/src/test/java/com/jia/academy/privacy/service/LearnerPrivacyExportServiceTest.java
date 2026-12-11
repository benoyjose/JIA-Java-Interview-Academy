package com.jia.academy.privacy.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.jia.academy.security.CurrentUser;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class LearnerPrivacyExportServiceTest {
    private JdbcTemplate jdbc;
    private LearnerPrivacyExportService service;
    private UUID learnerId;

    @BeforeEach
    void setUp() {
        jdbc = mock(JdbcTemplate.class);
        when(jdbc.queryForList(anyString(), eq(learnerId = UUID.randomUUID())))
                .thenReturn(List.of());
        service = new LearnerPrivacyExportService(jdbc);
    }

    @Test
    void exportsVersionedLearnerDataAndScopesEveryCollectionToPrincipal() {
        CurrentUser learner = new CurrentUser(learnerId, "Learner", "learner@example.test",
                List.of("LEARNER"), List.of(), List.of(UUID.randomUUID()));

        var archive = service.export(learner);

        assertThat(archive).containsKeys("formatVersion", "generatedAt", "manifest", "profile",
                "lessonProgress", "progressEvents", "bookmarks", "quizAttempts", "quizResponses",
                "revisionSchedule", "notificationPreferences", "notifications", "dailyCommitments", "commitmentSessions");
        assertThat(archive.get("formatVersion")).isEqualTo(1);
        assertThat(archive.get("generatedAt")).isInstanceOf(String.class);
        assertThat(archive).doesNotContainKeys("password", "passwordHash", "accessToken",
                "refreshToken", "providerSecret", "answerKey", "hiddenTests");

        @SuppressWarnings("unchecked")
        Map<String, Object> manifest = (Map<String, Object>) archive.get("manifest");
        assertThat(manifest).containsEntry("schemaVersion", 1);
        assertThat(manifest.get("generatedAtUtc")).isEqualTo(archive.get("generatedAt"));
        assertThat(manifest.get("includedSections")).asList()
                .contains("profile", "lessonProgress", "progressEvents", "bookmarks",
                        "quizAttempts", "quizResponses", "revisionSchedule",
                        "notificationPreferences", "notifications", "dailyCommitments",
                        "commitmentSessions");
        assertThat(manifest.get("excludedSections")).asList()
                .contains("credentials", "accessTokens", "refreshTokens", "providerSecrets",
                        "otpSecrets", "internalRiskSignals", "adminOnlyNotes", "answerKeys", "hiddenTests");
        assertThat(manifest.get("omissions")).asList().hasSize(3);

        // Eleven learner-owned collections are fetched; each SQL call receives only the
        // authenticated principal's UUID, never a client-supplied identifier.
        verify(jdbc, times(11)).queryForList(anyString(), eq(learnerId));
    }
}
