package com.jia.academy.app.learning

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineManifestDiffTest {
    private fun item(slug: String, revision: Int, checksum: String) =
        OfflineReleaseItem(slug, revision, checksum, null)

    @Test fun unchangedRequiresBothRevisionAndChecksumToMatch() {
        val checksum = "a".repeat(64)
        val manifest = OfflineReleaseManifest(3, listOf(item("same", 4, checksum), item("changed", 4, checksum)))
        val cached = mapOf(
            "same" to CachedOfflineLessonIdentity(4, checksum.uppercase()),
            "changed" to CachedOfflineLessonIdentity(4, "b".repeat(64))
        )
        val diff = OfflineManifestDiffPlanner.compare(manifest, cached)
        assertEquals(setOf("same"), diff.unchangedSlugs)
        assertEquals(listOf("changed"), diff.downloads.map { it.slug })
    }

    @Test fun plansNewLessonsAndRemovesUnpublishedCacheEntries() {
        val manifest = OfflineReleaseManifest(4, listOf(item("new-lesson", 1, "c".repeat(64))))
        val cached = mapOf("retired-lesson" to CachedOfflineLessonIdentity(1, "d".repeat(64)))
        val diff = OfflineManifestDiffPlanner.compare(manifest, cached)
        assertEquals(listOf("new-lesson"), diff.downloads.map { it.slug })
        assertEquals(setOf("retired-lesson"), diff.removedSlugs)
        assertTrue(diff.unchangedSlugs.isEmpty())
    }

    @Test fun emptyDiffMeansNoDownloadsOrRemovals() {
        val checksum = "e".repeat(64)
        val manifest = OfflineReleaseManifest(5, listOf(item("stable", 2, checksum)))
        val diff = OfflineManifestDiffPlanner.compare(
            manifest, mapOf("stable" to CachedOfflineLessonIdentity(2, checksum))
        )
        assertTrue(diff.isEmpty)
        assertTrue(diff.downloads.isEmpty())
    }

    @Test fun plannerDoesNotMutateCachedMetadata() {
        val checksum = "f".repeat(64)
        val cached = linkedMapOf("stable" to CachedOfflineLessonIdentity(2, checksum))
        OfflineManifestDiffPlanner.compare(OfflineReleaseManifest(6, listOf(item("stable", 2, checksum))), cached)
        assertEquals(setOf("stable"), cached.keys)
    }

    @Test fun checksumMismatchAlwaysSchedulesRefreshEvenWhenRevisionIsUnchanged() {
        val manifest = OfflineReleaseManifest(7, listOf(item("stable", 9, "a".repeat(64))))
        val cached = mapOf("stable" to CachedOfflineLessonIdentity(9, "b".repeat(64)))
        val diff = OfflineManifestDiffPlanner.compare(manifest, cached)
        assertEquals(listOf("stable"), diff.downloads.map { it.slug })
        assertTrue(diff.unchangedSlugs.isEmpty())
    }
}
