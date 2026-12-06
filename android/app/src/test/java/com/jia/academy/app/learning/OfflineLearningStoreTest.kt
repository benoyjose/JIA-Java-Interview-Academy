package com.jia.academy.app.learning

import android.content.Context
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import androidx.work.testing.WorkManagerTestInitHelper

@RunWith(RobolectricTestRunner::class)
class OfflineLearningStoreTest {
    private lateinit var context: Context
    private lateinit var store: OfflineLearningStore

    @Before
    fun setUp() {
        context = RuntimeEnvironment.getApplication()
        context.deleteDatabase("jia-offline-learning.db")
        WorkManagerTestInitHelper.initializeTestWorkManager(context)
        store = OfflineLearningStore(context)
    }

    @After
    fun tearDown() {
        store.close()
        context.deleteDatabase("jia-offline-learning.db")
    }

    @Test
    fun checksumFailureDoesNotReplaceLastKnownGoodLesson() {
        val old = lesson("streams", 1, """{"schemaVersion":1,"blocks":[]}""")
        store.cacheLesson(old)
        val rejected = lesson("streams", 2, """{"schemaVersion":1,"blocks":[{"type":"text"}]}""")

        org.junit.Assert.assertThrows(IllegalArgumentException::class.java) {
            store.cacheLesson(rejected, "not-the-content-sha")
        }

        assertEquals(1, store.cachedLesson("streams")?.contentRevision)
        assertTrue(store.hasCachedLesson("streams", OfflineContentChecksum.sha256(old.contentJson!!)))
    }

    @Test
    fun detectsAndEvictsCorruptedCachedContent() {
        val item = lesson("jvm", 3, """{"schemaVersion":1,"blocks":[{"type":"text","text":"valid"}]}""")
        store.cacheLesson(item)
        store.writableDatabase.execSQL(
            "UPDATE cached_lessons SET content_json=? WHERE slug=?",
            arrayOf("""{"tampered":true}""", "jvm")
        )

        assertNull(store.cachedLesson("jvm"))
        assertFalse(store.hasCachedLesson("jvm", OfflineContentChecksum.sha256(item.contentJson!!)))
    }

    @Test
    fun cacheQuotaEvictsOldestLessonsAndPreservesNewLesson() {
        store.setCacheLimitBytes(OfflineLearningStore.MIN_CACHE_LIMIT_BYTES)
        val largeContent = """{"body":"${"y".repeat(400_000)}"}"""
        store.cacheLesson(lesson("old-cache-a", 1, largeContent))
        store.cacheLesson(lesson("old-cache-b", 1, largeContent))
        store.cacheLesson(lesson("new-cache", 1, largeContent))

        assertTrue(store.cachedContentBytes() <= store.cacheLimitBytes())
        assertEquals(1, store.cachedLesson("new-cache")?.contentRevision)
        assertNull(store.cachedLesson("old-cache-a"))
        assertEquals(1, store.cachedLesson("old-cache-b")?.contentRevision)
    }

    @Test
    fun loweringCacheQuotaEvictsImmediatelyWithoutTouchingProgressQueue() {
        store.enqueueProgress("queued-progress", 1, 25.0)
        val largeContent = """{"body":"${"y".repeat(400_000)}"}"""
        store.cacheLesson(lesson("cached-a", 1, largeContent))
        store.cacheLesson(lesson("cached-b", 1, largeContent))
        store.cacheLesson(lesson("cached-c", 1, largeContent))
        store.setCacheLimitBytes(OfflineLearningStore.MIN_CACHE_LIMIT_BYTES)

        assertTrue(store.cachedContentBytes() <= store.cacheLimitBytes())
        assertEquals(1, store.pendingProgress().size)
    }

    @Test
    fun failedProgressQueueInsertDoesNotReportSuccessOrCreatePartialState() {
        store.writableDatabase.execSQL(
            "CREATE TRIGGER reject_pending_progress BEFORE INSERT ON pending_progress BEGIN SELECT RAISE(ABORT, 'forced failure'); END"
        )

        assertThrows(RuntimeException::class.java) {
            store.enqueueProgress("failed-progress", 1, 25.0)
        }
        assertTrue(store.pendingProgress().isEmpty())
        assertEquals(0, store.pendingQueueSize())
    }

    @Test
    fun failedBookmarkQueueInsertRollsBackTheLocalBookmarkMutation() {
        store.writableDatabase.execSQL(
            "CREATE TRIGGER reject_pending_bookmark BEFORE INSERT ON pending_bookmarks BEGIN SELECT RAISE(ABORT, 'forced failure'); END"
        )

        assertThrows(RuntimeException::class.java) {
            store.setBookmarkAndSchedule(context, "https://example.test", "failed-bookmark", true)
        }
        assertFalse(store.isBookmarked("failed-bookmark"))
        assertTrue(store.pendingBookmarks().isEmpty())
    }

    @Test
    fun progressQueueDeduplicatesAndNeverRegressesAcrossRevision() {
        store.enqueueProgress("lesson-a", 4, 45.0, """{"block":4}""")
        val first = store.pendingProgress().single()
        store.enqueueProgress("lesson-a", 4, 80.0, """{"block":8}""")
        store.enqueueProgress("lesson-a", 3, 20.0, """{"block":1}""")

        val merged = store.pendingProgress().single()
        assertEquals(4, merged.contentRevision)
        assertEquals(80.0, merged.progressPercent, 0.0)
        assertEquals("""{"block":8}""", merged.lastPositionJson)
        assertTrue(merged.updatedAt > first.updatedAt)
    }

    @Test
    fun futureRevisionRebaseUpdatesOnlyExactSnapshotAndPreservesProgress() {
        store.enqueueProgress("revision-rebase", 12, 74.0, """{"offset":740}""")
        val original = store.pendingProgress().single()
        assertTrue(store.rebaseProgressSnapshot(original, 9))
        val rebased = store.pendingProgress().single()
        assertEquals(9, rebased.contentRevision)
        assertEquals(74.0, rebased.progressPercent, 0.0)
        assertEquals("""{"offset":740}""", rebased.lastPositionJson)
        assertTrue(rebased.updatedAt > original.updatedAt)
        assertFalse(store.rebaseProgressSnapshot(original, 8))
    }

    @Test
    fun acknowledgementForOldSnapshotCannotDeleteNewerQueuedProgress() {
        store.enqueueProgress("lesson-b", 1, 20.0, """{"offset":1}""")
        val sent = store.pendingProgress().single()
        store.enqueueProgress("lesson-b", 1, 60.0, """{"offset":6}""")

        store.markProgressSynced(sent)

        assertEquals(60.0, store.pendingProgress().single().progressPercent, 0.0)
    }

    @Test
    fun bookmarkQueueKeepsLatestIntentAndConditionalAck() {
        store.setBookmarkAndSchedule(context, "https://example.test", "lesson-c", true)
        val sent = store.pendingBookmarks().single()
        store.setBookmarkAndSchedule(context, "https://example.test", "lesson-c", false)

        store.markBookmarkSynced(sent)

        assertFalse(store.isBookmarked("lesson-c"))
        assertEquals(false, store.pendingBookmarks().single().bookmarked)
    }

    @Test
    fun pendingQueueCannotBeReassignedToAnotherAuthenticatedAccount() {
        store.enqueueProgress("account-bound-progress", 1, 40.0)
        store.setBookmarkAndSchedule(context, "https://example.test", "account-bound-bookmark", true)
        store.bindQueueOwner("account-a")

        val error = org.junit.Assert.assertThrows(IllegalStateException::class.java) {
            store.bindQueueOwner("account-b")
        }

        assertTrue(error.message.orEmpty().contains("original account"))
        assertEquals(1, store.pendingProgress().size)
        assertEquals(1, store.pendingBookmarks().size)
        store.bindQueueOwner("account-a")

        store.markProgressSynced(store.pendingProgress().single())
        store.markBookmarkSynced(store.pendingBookmarks().single())

        // Once every receipt has been acknowledged, the next signed-in account can own a new queue.
        store.bindQueueOwner("account-b")
    }

    @Test
    fun queueCannotBeReassignedToAnotherAcademyAppWhileEventsRemainPending() {
        store.enqueueProgress("academy-bound-progress", 1, 35.0)
        store.bindQueueAppCode("JIA_ANDROID")

        val error = assertThrows(IllegalStateException::class.java) {
            store.bindQueueAppCode("PIA_ANDROID")
        }

        assertTrue(error.message.orEmpty().contains("another academy app"))
        assertEquals(1, store.pendingProgress().size)
        store.bindQueueAppCode("JIA_ANDROID")
        store.markProgressSynced(store.pendingProgress().single())
        store.bindQueueAppCode("PIA_ANDROID")
    }

    @Test
    fun academyAppBindingSurvivesStoreRecreationAndPreservesPendingEvents() {
        store.enqueueProgress("academy-restart-progress", 1, 42.0)
        store.bindQueueAppCode("JIA_ANDROID")
        store.close()
        store = OfflineLearningStore(context)

        val error = assertThrows(IllegalStateException::class.java) {
            store.bindQueueAppCode("OTHER_ANDROID")
        }

        assertTrue(error.message.orEmpty().contains("another academy app"))
        assertEquals("academy-restart-progress", store.pendingProgress().single().lessonSlug)
        store.bindQueueAppCode("JIA_ANDROID")
    }

    @Test
    fun queueOwnershipSurvivesStoreRecreationAndBlocksCrossAccountSync() {
        store.enqueueProgress("process-death-progress", 1, 58.0)
        store.bindQueueOwner("account-before-restart")
        store.close()
        store = OfflineLearningStore(context)

        assertThrows(IllegalStateException::class.java) {
            store.bindQueueOwner("account-after-restart")
        }
        assertEquals("process-death-progress", store.pendingProgress().single().lessonSlug)
        store.bindQueueOwner("account-before-restart")
    }

    @Test
    fun syncFailureIsObservableAndDoesNotEraseLastSuccess() {
        store.recordSyncSuccess(progressCount = 2, bookmarkCount = 1)
        store.recordSyncFailure("network timeout")

        val diagnostics = store.syncDiagnostics()
        assertEquals("network timeout", diagnostics?.lastError)
        assertTrue((diagnostics?.lastSuccessAt ?: 0L) > 0L)
        assertTrue((diagnostics?.lastAttemptAt ?: 0L) >= (diagnostics?.lastSuccessAt ?: 0L))
    }

    @Test
    fun libraryInventoryReportsSizeAndRevisionAndRemovalPreservesQueuedProgress() {
        val saved = lesson("library-one", 7, """{"body":"offline"}""")
        store.cacheLesson(saved)
        store.enqueueProgress("library-one", 7, 35.0)

        val info = store.cachedLessonLibrary().single()
        assertEquals("library-one", info.slug)
        assertEquals(7, info.contentRevision)
        assertEquals(saved.contentJson!!.toByteArray(Charsets.UTF_8).size.toLong(), info.contentBytes)
        assertTrue(info.cachedAt > 0L)

        assertTrue(store.removeCachedLesson("library-one"))
        assertFalse(store.removeCachedLesson("library-one"))
        assertNull(store.cachedLesson("library-one"))
        assertEquals(1, store.pendingProgress().size)
    }

    @Test
    fun clearLibraryRemovesOnlyCachedLessonsAndLeavesBookmarksAndProgress() {
        store.cacheLesson(lesson("cache-a", 1, """{"a":1}"""))
        store.cacheLesson(lesson("cache-b", 2, """{"b":2}"""))
        store.enqueueProgress("pending-a", 1, 10.0)
        store.setBookmarkAndSchedule(context, "https://example.test", "bookmark-a", true)

        assertEquals(2, store.clearCachedLessons())
        assertTrue(store.cachedLessonLibrary().isEmpty())
        assertEquals(1, store.pendingProgress().size)
        assertTrue(store.isBookmarked("bookmark-a"))
        assertEquals(1, store.pendingBookmarks().size)
    }

    private fun lesson(slug: String, revision: Int, content: String) =
        com.jia.academy.app.catalogue.LessonDetail(
            id = "lesson-id-$slug", slug = slug, title = slug, summary = null,
            difficulty = "PROFESSIONAL", contentRevision = revision,
            sourceType = "ADMIN_AUTHORED", contentJson = content
        )

    @Test
    fun academyQueueBindingAndStableEventIdentitySurviveStoreRecreation() {
        store.enqueueProgress("restart-academy-progress", 3, 42.0, """{"offset":420}""")
        store.bindQueueAppCode("JIA_ANDROID")
        val beforeRestart = store.pendingProgress().single()
        val eventIdBeforeRestart = ProgressBatchEventFactory.progress(beforeRestart).eventId

        store.close()
        store = OfflineLearningStore(context)

        val afterRestart = store.pendingProgress().single()
        assertEquals(eventIdBeforeRestart, ProgressBatchEventFactory.progress(afterRestart).eventId)
        assertThrows(IllegalStateException::class.java) {
            store.bindQueueAppCode("PIA_ANDROID")
        }
        assertEquals("restart-academy-progress", afterRestart.lessonSlug)
        assertEquals(1, store.pendingQueueSize())

        store.bindQueueAppCode("JIA_ANDROID")
        store.markProgressSynced(afterRestart)
        store.bindQueueAppCode("PIA_ANDROID")
        assertEquals(0, store.pendingQueueSize())
    }

}
