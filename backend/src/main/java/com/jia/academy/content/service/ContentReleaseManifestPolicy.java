package com.jia.academy.content.service;

import com.jia.academy.content.api.ContentReleaseResponse.Item;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Validates immutable release metadata before it is persisted or exposed to clients. */
public final class ContentReleaseManifestPolicy {
    public static final int MAX_ITEMS = 1_000;
    public static final long MAX_ITEM_BYTES = 5L * 1024 * 1024;
    public static final long MAX_TOTAL_BYTES = 50L * 1024 * 1024;
    private static final java.util.regex.Pattern SAFE_SLUG =
            java.util.regex.Pattern.compile("[a-z0-9]+(?:-[a-z0-9]+)*");

    private ContentReleaseManifestPolicy() {}

    public static void validate(List<Item> items) {
        if (items == null) {
            throw new IllegalArgumentException("Content release items are required");
        }
        if (items.size() > MAX_ITEMS) {
            throw new IllegalArgumentException("Content release exceeds the maximum item count");
        }
        Set<String> slugs = new HashSet<>();
        Set<java.util.UUID> ids = new HashSet<>();
        long totalBytes = 0L;
        for (Item item : items) {
            if (item == null || item.id() == null || item.slug() == null || item.slug().isBlank()) {
                throw new IllegalArgumentException("Content release item identity is invalid");
            }
            if (!SAFE_SLUG.matcher(item.slug()).matches()) {
                throw new IllegalArgumentException("Content release contains an unsafe lesson slug");
            }
            if (!slugs.add(item.slug())) {
                throw new IllegalArgumentException("Content release contains duplicate lesson slug: " + item.slug());
            }
            if (!ids.add(item.id())) {
                throw new IllegalArgumentException("Content release contains duplicate item identity: " + item.id());
            }
            if (item.contentRevision() < 1) {
                throw new IllegalArgumentException("Content release revision must be positive for " + item.slug());
            }
            if (item.checksum() == null || !item.checksum().matches("(?i)[0-9a-f]{64}")) {
                throw new IllegalArgumentException("Content release checksum must be SHA-256 for " + item.slug());
            }
            if (item.byteSize() != null) {
                if (item.byteSize() < 1 || item.byteSize() > MAX_ITEM_BYTES) {
                    throw new IllegalArgumentException("Content release byte size is outside the supported limit for " + item.slug());
                }
                try {
                    totalBytes = Math.addExact(totalBytes, item.byteSize());
                } catch (ArithmeticException overflow) {
                    throw new IllegalArgumentException("Content release byte size total overflowed", overflow);
                }
                if (totalBytes > MAX_TOTAL_BYTES) {
                    throw new IllegalArgumentException("Content release exceeds the maximum aggregate byte size");
                }
            }
        }
    }
}
