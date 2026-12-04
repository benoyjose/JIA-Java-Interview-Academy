package com.jia.academy.app.learning

import com.jia.academy.app.catalogue.LessonDetail
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import java.nio.charset.StandardCharsets

/** Observable outcome for a manifest-driven offline content refresh. */
data class OfflineDownloadProgress(
    val manifestVersion: Long,
    val completedItems: Int,
    val totalItems: Int,
    val currentSlug: String?
)

data class OfflineDownloadSummary(
    val manifestVersion: Long,
    val downloadedCount: Int,
    val alreadyCurrentCount: Int
)

/**
 * Downloads a validated release manifest sequentially. The caller owns the coroutine Job and can
 * cancel it at any time; cancellation is checked before each item and is never swallowed.
 * Lesson bytes are validated before cacheLesson, preserving the last-known-good revision on error.
 */
internal class OfflineManifestDownloadCoordinator(
    private val store: OfflineLearningStore,
    private val maximumTotalBytes: Long = OfflineReleaseManifest.MAX_TOTAL_BYTES,
    private val loadLesson: suspend (slug: String) -> LessonDetail
) {
    init { require(maximumTotalBytes > 0L) { "Offline release storage budget must be positive" } }
    suspend fun download(
        manifest: OfflineReleaseManifest,
        onProgress: (OfflineDownloadProgress) -> Unit = {}
    ): OfflineDownloadSummary {
        store.requireManifestVersionNotOlder(manifest.version)
        var downloaded = 0
        var current = 0
        var totalBytes = 0L
        val verifiedDownloads = mutableListOf<Pair<LessonDetail, String>>()
        val cachedInfo = store.cachedLessonLibrary().associateBy { it.slug }
        val diff = OfflineManifestDiffPlanner.compare(
            manifest,
            cachedInfo.mapValues { (_, cached) ->
                CachedOfflineLessonIdentity(cached.contentRevision, cached.checksum)
            }
        )
        manifest.items.forEachIndexed { index, item ->
            currentCoroutineContext().ensureActive()
            onProgress(OfflineDownloadProgress(manifest.version, index, manifest.items.size, item.slug))
            // Progress callbacks may synchronously cancel the caller's Job.
            // Re-check before any cache work or network fetch for this item.
            currentCoroutineContext().ensureActive()
            if (item.slug in diff.unchangedSlugs) {
                val cachedBytes = cachedInfo[item.slug]?.contentBytes
                    ?: throw IllegalStateException("Cached lesson size is unavailable for ${item.slug}")
                item.byteSize?.let { expected -> require(cachedBytes == expected) {
                    "Cached lesson byte size does not match manifest for ${item.slug}"
                } }
                totalBytes = Math.addExact(totalBytes, cachedBytes)
                require(totalBytes <= maximumTotalBytes) { "Offline release exceeds the configured storage budget" }
                current++
            } else {
                val lesson = loadLesson(item.slug)
                require(lesson.slug == item.slug) { "Downloaded lesson slug does not match manifest" }
                require(lesson.contentRevision == item.contentRevision) {
                    "Downloaded lesson revision does not match manifest for ${item.slug}"
                }
                val content = lesson.contentJson
                    ?: throw IllegalArgumentException("Manifest lesson ${item.slug} has no content")
                val actualBytes = content.toByteArray(StandardCharsets.UTF_8).size.toLong()
                require(actualBytes <= OfflineReleaseManifest.MAX_ITEM_BYTES) {
                    "Downloaded lesson ${item.slug} exceeds the offline item size limit"
                }
                item.byteSize?.let { expected ->
                    require(actualBytes == expected) {
                        "Downloaded lesson byte size does not match manifest for ${item.slug}"
                    }
                }
                require(OfflineContentChecksum.sha256(content).equals(item.checksum, ignoreCase = true)) {
                    "Downloaded lesson checksum does not match manifest for ${item.slug}"
                }
                totalBytes = Math.addExact(totalBytes, actualBytes)
                require(totalBytes <= maximumTotalBytes) { "Offline release exceeds the configured storage budget" }
                currentCoroutineContext().ensureActive()
                verifiedDownloads += lesson to item.checksum
                downloaded++
            }
            onProgress(OfflineDownloadProgress(manifest.version, index + 1, manifest.items.size, null))
        }
        // Commit every downloaded item together only after the complete release verifies.
        store.cacheLessonsAtomically(verifiedDownloads)
        // Advance rollback watermark only after every item passed integrity validation.
        store.recordValidatedManifestVersion(manifest.version)
        // Prune only after every manifest item was fetched and integrity-checked.
        if (OfflineReleaseReconciliation.shouldPruneAfterDownload(true, true)) {
            store.reconcileCachedLessons(manifest.items.map { it.slug }.toSet())
        }
        return OfflineDownloadSummary(manifest.version, downloaded, current)
    }
}
