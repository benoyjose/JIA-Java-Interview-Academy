package com.jia.academy.app.learning

/** Minimal cached metadata required to decide whether a lesson needs downloading. */
internal data class CachedOfflineLessonIdentity(
    val contentRevision: Int,
    val checksum: String
)

internal data class OfflineManifestDiff(
    val downloads: List<OfflineReleaseItem>,
    val unchangedSlugs: Set<String>,
    val removedSlugs: Set<String>
) {
    val isEmpty: Boolean
        get() = downloads.isEmpty() && removedSlugs.isEmpty()
}

/**
 * Plans an incremental content refresh without mutating the cache.
 *
 * A lesson is current only when both revision and checksum match. A revision match alone
 * is insufficient because content may have been republished without a client-side revision bug.
 */
internal object OfflineManifestDiffPlanner {
    fun compare(
        manifest: OfflineReleaseManifest,
        cached: Map<String, CachedOfflineLessonIdentity>
    ): OfflineManifestDiff {
        val publishedSlugs = manifest.items.mapTo(linkedSetOf()) { it.slug }
        val downloads = mutableListOf<OfflineReleaseItem>()
        val unchanged = linkedSetOf<String>()

        manifest.items.forEach { item ->
            val cachedItem = cached[item.slug]
            if (cachedItem != null &&
                cachedItem.contentRevision == item.contentRevision &&
                cachedItem.checksum.equals(item.checksum, ignoreCase = true)
            ) {
                unchanged += item.slug
            } else {
                downloads += item
            }
        }

        return OfflineManifestDiff(
            downloads = downloads,
            unchangedSlugs = unchanged,
            removedSlugs = cached.keys - publishedSlugs
        )
    }
}
