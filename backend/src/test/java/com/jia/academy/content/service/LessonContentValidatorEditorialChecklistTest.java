package com.jia.academy.content.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

class LessonContentValidatorEditorialChecklistTest {
    private final LessonContentValidator validator = new LessonContentValidator(new ObjectMapper());

    @Test
    void keepsSchemaV1BackwardCompatible() {
        assertThatCode(() -> validator.validate("""
                {"schemaVersion":1,"blocks":[{"type":"markdown","body":"Legacy lesson"}]}
                """)).doesNotThrowAnyException();
    }

    @Test
    void acceptsSchemaV2WithEveryEditorialAttestation() {
        assertThatCode(() -> validator.validate("""
                {
                  "schemaVersion":2,
                  "editorialChecklist":{
                    "version":1,
                    "checks":{
                      "learningObjectives":true,
                      "speakableAnswer":true,
                      "deepExplanation":true,
                      "codeVersionVerified":true,
                      "tradeoffs":true,
                      "pitfalls":true,
                      "practice":true,
                      "referencesReviewed":true
                    }
                  },
                  "blocks":[{"type":"markdown","body":"Reviewed lesson"}]
                }
                """)).doesNotThrowAnyException();
    }

    @Test
    void rejectsSchemaV2WithoutChecklist() {
        assertThatThrownBy(() -> validator.validate("""
                {"schemaVersion":2,"blocks":[{"type":"markdown","body":"Incomplete lesson"}]}
                """))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("editorialChecklist must be an object");
    }

    @Test
    void rejectsSchemaV2WhenARequiredEditorialCheckIsFalse() {
        assertThatThrownBy(() -> validator.validate("""
                {
                  "schemaVersion":2,
                  "editorialChecklist":{
                    "version":1,
                    "checks":{
                      "learningObjectives":true,
                      "speakableAnswer":true,
                      "deepExplanation":true,
                      "codeVersionVerified":true,
                      "tradeoffs":true,
                      "pitfalls":false,
                      "practice":true,
                      "referencesReviewed":true
                    }
                  },
                  "blocks":[{"type":"markdown","body":"Incomplete lesson"}]
                }
                """))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("editorialChecklist.checks.pitfalls must be true");
    }

    @Test
    void rejectsUnsupportedEditorialChecklistVersion() {
        assertThatThrownBy(() -> validator.validate("""
                {
                  "schemaVersion":2,
                  "editorialChecklist":{"version":2,"checks":{}},
                  "blocks":[{"type":"markdown","body":"Lesson"}]
                }
                """))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("editorialChecklist.version must be 1");
    }
}
