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
    @Test
    void rejectsUnsafeSlugsDuplicateIdsAndOversizedManifests() {
        UUID sharedId = UUID.randomUUID();
        assertThatThrownBy(() -> ContentReleaseManifestPolicy.validate(List.of(
                new Item(sharedId, "../escape", "Unsafe", 1, "a".repeat(64), 10L))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("unsafe");

        assertThatThrownBy(() -> ContentReleaseManifestPolicy.validate(List.of(
                new Item(sharedId, "java-basics", "One", 1, "a".repeat(64), 10L),
                new Item(sharedId, "spring-core", "Two", 1, "b".repeat(64), 10L))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("duplicate item identity");

        assertThatThrownBy(() -> ContentReleaseManifestPolicy.validate(List.of(
                item("too-large", 1, "a".repeat(64), ContentReleaseManifestPolicy.MAX_ITEM_BYTES + 1))))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("supported limit");
    }

    @Test
    void filtersUnpublishedLessonsFromReleaseDeliveryWithoutMutatingStoredManifest() {
        Item published = item("published-lesson", 2, "a".repeat(64), 120L);
        Item revoked = item("revoked-lesson", 1, "b".repeat(64), 100L);
        List<Item> storedManifest = List.of(published, revoked);

        List<Item> deliverable = ContentReleaseManifestPolicy.retainPublishedItems(
                storedManifest, java.util.Set.of(published.id()));

        org.assertj.core.api.Assertions.assertThat(deliverable).containsExactly(published);
        org.assertj.core.api.Assertions.assertThat(storedManifest).containsExactly(published, revoked);
    }

    @Test
    void rejectsMissingPublishedLessonIdentitySet() {
        assertThatThrownBy(() -> ContentReleaseManifestPolicy.retainPublishedItems(
                List.of(item("lesson", 1, "a".repeat(64), 1L)), null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsAggregateManifestSizeAboveClientBudget() {
        long each = ContentReleaseManifestPolicy.MAX_ITEM_BYTES;
        List<Item> items = java.util.stream.IntStream.range(0, 11)
                .mapToObj(index -> item("lesson-" + index, 1, "a".repeat(64), each))
                .toList();
        assertThatThrownBy(() -> ContentReleaseManifestPolicy.validate(items))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("aggregate");
    }
}
