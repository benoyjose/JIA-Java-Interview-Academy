package com.jia.academy.content.service;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.jia.academy.content.api.ContentReleaseResponse.Item;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;

class ContentReleaseManifestPolicyTest {
    private static Item item(String slug, int revision, String checksum, Long byteSize) {
        return new Item(UUID.randomUUID(), slug, slug, revision, checksum, byteSize);
    }

    @Test
    void acceptsValidManifestAndLegacyItemsWithoutByteSize() {
        assertThatCode(() -> ContentReleaseManifestPolicy.validate(List.of(
                item("java-basics", 1, "a".repeat(64), 120L),
                item("spring-core", 2, "B".repeat(64), null))))
                .doesNotThrowAnyException();
    }

    @Test
    void rejectsDuplicateLessonSlugs() {
        assertThatThrownBy(() -> ContentReleaseManifestPolicy.validate(List.of(
                item("java-basics", 1, "a".repeat(64), 120L),
                item("java-basics", 2, "b".repeat(64), 130L))))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("duplicate lesson slug");
    }

    @Test
    void rejectsMalformedChecksumsAndInvalidRevisionsOrSizes() {
        assertThatThrownBy(() -> ContentReleaseManifestPolicy.validate(
                List.of(item("bad-checksum", 1, "not-a-sha", 10L))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("SHA-256");
        assertThatThrownBy(() -> ContentReleaseManifestPolicy.validate(
                List.of(item("bad-revision", 0, "a".repeat(64), 10L))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("revision");
        assertThatThrownBy(() -> ContentReleaseManifestPolicy.validate(
                List.of(item("bad-size", 1, "a".repeat(64), 0L))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("byte size");
    }

    @Test
    void rejectsMissingManifestCollection() {
        assertThatThrownBy(() -> ContentReleaseManifestPolicy.validate(null))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("items are required");
    }
}
