package com.jia.academy.content.service;

import com.jia.academy.content.api.ContentReleaseResponse.Item;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Validates immutable release metadata before it is persisted or exposed to clients. */
public final class ContentReleaseManifestPolicy {
    private ContentReleaseManifestPolicy() {}

    public static void validate(List<Item> items) {
        if (items == null) {
            throw new IllegalArgumentException("Content release items are required");
        }
        Set<String> slugs = new HashSet<>();
        for (Item item : items) {
            if (item == null || item.id() == null || item.slug() == null || item.slug().isBlank()) {
                throw new IllegalArgumentException("Content release item identity is invalid");
            }
            if (!slugs.add(item.slug())) {
                throw new IllegalArgumentException("Content release contains duplicate lesson slug: " + item.slug());
            }
            if (item.contentRevision() < 1) {
                throw new IllegalArgumentException("Content release revision must be positive for " + item.slug());
            }
            if (item.checksum() == null || !item.checksum().matches("(?i)[0-9a-f]{64}")) {
                throw new IllegalArgumentException("Content release checksum must be SHA-256 for " + item.slug());
            }
            if (item.byteSize() != null && item.byteSize() < 1) {
                throw new IllegalArgumentException("Content release byte size must be positive for " + item.slug());
            }
        }
    }
}
