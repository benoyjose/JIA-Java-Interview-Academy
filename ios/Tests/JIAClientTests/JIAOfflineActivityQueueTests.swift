import Foundation
import XCTest
@testable import JIAClient

final class JIAOfflineActivityQueueTests: XCTestCase {
    private var fileURL: URL!
    private var queue: JIAOfflineActivityQueue!

    override func setUp() {
        super.setUp()
        fileURL = FileManager.default.temporaryDirectory
            .appendingPathComponent("jia-activity-\(UUID().uuidString).json")
        queue = JIAOfflineActivityQueue(fileURL: fileURL)
    }

    override func tearDown() {
        try? FileManager.default.removeItem(at: fileURL)
        super.tearDown()
    }


    func testCorruptQueueFileIsPreservedUntilExplicitReset() throws {
        let original = Data("{not-valid-json".utf8)
        try original.write(to: fileURL)

        let recovered = JIAOfflineActivityQueue(fileURL: fileURL)
        XCTAssertTrue(recovered.hasCorruptedStorage)
        XCTAssertFalse(recovered.enqueueBookmark(slug: "must-not-overwrite", bookmarked: true))
        XCTAssertEqual(try Data(contentsOf: fileURL), original)
        XCTAssertEqual(recovered.pendingCount, 0)
        XCTAssertTrue(recovered.hasCorruptedStorage)

        XCTAssertTrue(recovered.resetCorruptedStorage())
        XCTAssertFalse(recovered.hasCorruptedStorage)
        XCTAssertTrue(recovered.enqueueBookmark(slug: "after-explicit-reset", bookmarked: true))
        XCTAssertEqual(recovered.pendingBookmarks().first?.lessonSlug, "after-explicit-reset")
    }

    func testQueueOwnerBindingPersistsAndPreventsCrossAccountOrAcademySync() throws {
        let owner = "60000000-0000-0000-0000-000000000001"
        XCTAssertTrue(queue.bindOwner(userID: owner, appCode: "JIA_IOS"))
        XCTAssertTrue(queue.enqueueBookmark(slug: "owned-lesson", bookmarked: true))

        let reopened = JIAOfflineActivityQueue(fileURL: fileURL)
        XCTAssertTrue(reopened.bindOwner(userID: owner, appCode: "JIA_IOS"))
        XCTAssertFalse(reopened.bindOwner(userID: "60000000-0000-0000-0000-000000000002", appCode: "JIA_IOS"))
        XCTAssertFalse(reopened.bindOwner(userID: owner, appCode: "JIA_ANDROID"))
        XCTAssertEqual(reopened.pendingCount, 1)
    }

    func testQueueCanBindToAnotherLearnerAfterAllPendingEventsAreAcknowledged() {
        XCTAssertTrue(queue.bindOwner(userID: "60000000-0000-0000-0000-000000000001", appCode: "JIA_IOS"))
        XCTAssertTrue(queue.enqueueBookmark(slug: "owned-lesson", bookmarked: true))
        let snapshot = queue.pendingBookmarks().first!
        XCTAssertTrue(queue.acknowledge(snapshot))
        XCTAssertTrue(queue.bindOwner(userID: "60000000-0000-0000-0000-000000000002", appCode: "JIA_IOS"))
    }

    func testQueueCanRebindAcademyAppAfterAllPendingEventsAreAcknowledged() {
        XCTAssertTrue(queue.bindOwner(userID: "60000000-0000-0000-0000-000000000001", appCode: "JIA_IOS"))
        XCTAssertTrue(queue.enqueueBookmark(slug: "academy-switch", bookmarked: true))
        let pending = queue.pendingBookmarks().first!
        XCTAssertTrue(queue.acknowledge(pending))

        XCTAssertTrue(queue.bindOwner(userID: "60000000-0000-0000-0000-000000000001", appCode: "OTHER_IOS"))
        XCTAssertTrue(queue.enqueueBookmark(slug: "new-academy-lesson", bookmarked: false))
        XCTAssertEqual(queue.pendingBookmarks().first?.lessonSlug, "new-academy-lesson")
    }

    func testQueueOwnerBindingRejectsMalformedIdentity() {
        XCTAssertFalse(queue.bindOwner(userID: "not-a-uuid", appCode: "JIA_IOS"))
        XCTAssertFalse(queue.bindOwner(userID: "60000000-0000-0000-0000-000000000001", appCode: "../tenant"))
    }

    @MainActor
    func testSyncRunGateRejectsOverlappingRunsAndCanBeReacquired() {
        let gate = JIASyncRunGate()
        XCTAssertTrue(gate.begin())
        XCTAssertFalse(gate.begin())
        gate.end()
        XCTAssertTrue(gate.begin())
        gate.end()
    }

    func testQueueRejectsInvalidProgressAndBookmarkSnapshotsBeforePersistence() {
        XCTAssertFalse(queue.enqueueProgress(slug: "../escape", revision: 1, percent: 50, lastPosition: [:]))
        XCTAssertFalse(queue.enqueueProgress(slug: "valid-lesson", revision: 0, percent: 50, lastPosition: [:]))
        XCTAssertFalse(queue.enqueueProgress(slug: "valid-lesson", revision: 1, percent: .nan, lastPosition: [:]))
        XCTAssertFalse(queue.enqueueProgress(slug: "valid-lesson", revision: 1, percent: 101, lastPosition: [:]))
        XCTAssertFalse(queue.enqueueBookmark(slug: "../escape", bookmarked: true))
        XCTAssertEqual(queue.pendingCount, 0)
    }

    func testQueuePersistsAndMergesProgressMonotonically() {
        queue.enqueueProgress(slug: "lesson-1", revision: 4, percent: 40,
            lastPosition: ["block": .number(3)])
        let first = queue.pendingProgress().first!
        queue.enqueueProgress(slug: "lesson-1", revision: 4, percent: 80,
            lastPosition: ["block": .number(8)])
        queue.enqueueProgress(slug: "lesson-1", revision: 2, percent: 15,
            lastPosition: ["block": .number(1)])

        let reopened = JIAOfflineActivityQueue(fileURL: fileURL)
        let merged = reopened.pendingProgress().first
        XCTAssertEqual(merged?.contentRevision, 4)
        XCTAssertEqual(merged?.progressPercent, 80)
        XCTAssertEqual(merged?.lastPosition["block"], .number(8))
        XCTAssertGreaterThan(merged?.updatedAt ?? 0, first.updatedAt)
    }

    func testAcknowledgingOldProgressSnapshotPreservesNewerMutation() {
        queue.enqueueProgress(slug: "lesson-2", revision: 1, percent: 25,
            lastPosition: ["anchor": .string("first")])
        let sent = queue.pendingProgress().first!
        queue.enqueueProgress(slug: "lesson-2", revision: 1, percent: 70,
            lastPosition: ["anchor": .string("newer")])

        queue.acknowledge(sent)

        XCTAssertEqual(queue.pendingProgress().first?.progressPercent, 70)
        XCTAssertEqual(queue.pendingProgress().first?.lastPosition["anchor"], .string("newer"))
    }

    func testBookmarkQueueKeepsLastIntentAndSnapshotAcknowledgement() {
        queue.enqueueBookmark(slug: "lesson-3", bookmarked: true)
        let sent = queue.pendingBookmarks().first!
        queue.enqueueBookmark(slug: "lesson-3", bookmarked: false)

        queue.acknowledge(sent)

        XCTAssertEqual(queue.pendingBookmarks().first?.bookmarked, false)
    }

    func testQueueRejectsNewDistinctRecordsAtCapacityButAllowsCoalescing() {
        queue = JIAOfflineActivityQueue(fileURL: fileURL, maximumPendingItems: 100)
        for index in 0..<100 {
            XCTAssertTrue(queue.enqueueBookmark(slug: "lesson-\(index)", bookmarked: true))
        }
        XCTAssertFalse(queue.enqueueProgress(slug: "new-lesson", revision: 1, percent: 5, lastPosition: [:]))
        XCTAssertTrue(queue.enqueueBookmark(slug: "lesson-0", bookmarked: false))
        XCTAssertEqual(queue.pendingCount, 100)
        XCTAssertTrue(queue.isAtCapacity)
    }

    func testCapacityIsClampedToSupportedSafeRange() {
        let tiny = JIAOfflineActivityQueue(fileURL: fileURL, maximumPendingItems: 1)
        XCTAssertEqual(tiny.maximumPendingItems, 100)
        let huge = JIAOfflineActivityQueue(fileURL: fileURL, maximumPendingItems: 1_000_000)
        XCTAssertEqual(huge.maximumPendingItems, 100_000)
    }

    func testEventIdsRemainStableAcrossRestartAndChangeWithSnapshotMutation() throws {
        queue.enqueueProgress(slug: "lesson-batch", revision: 2, percent: 20, lastPosition: [:])
        let first = try XCTUnwrap(queue.pendingProgress().first)
        let firstId = try XCTUnwrap(first.eventId)

        let reopened = JIAOfflineActivityQueue(fileURL: fileURL)
        XCTAssertEqual(reopened.pendingProgress().first?.eventId, firstId)

        reopened.enqueueProgress(slug: "lesson-batch", revision: 2, percent: 40, lastPosition: [:])
        let updated = try XCTUnwrap(reopened.pendingProgress().first)
        XCTAssertNotEqual(updated.eventId, firstId)
        reopened.acknowledge(first)
        XCTAssertEqual(reopened.pendingProgress().first?.eventId, updated.eventId)
    }

    func testBatchReceiptParserRequiresExactAcceptedAndDuplicateReceiptSet() throws {
        let data = """
        {"atomicity":"ALL_OR_NOTHING","acceptedCount":1,"duplicateCount":1,"events":[
          {"eventId":"event-a","status":"ACCEPTED","occurredAt":"2026-12-03T10:00:00.000Z"},
          {"eventId":"event-b","status":"DUPLICATE","occurredAt":"2026-12-03T10:00:01Z"}
        ]}
        """.data(using: .utf8)!

        let acknowledged = try JIAProgressBatchReceiptParser.acknowledgedEventIds(
            from: data, expectedEventIds: ["event-a", "event-b"])
        XCTAssertEqual(acknowledged, Set(["event-a", "event-b"]))
    }

    func testBatchReceiptParserRejectsMissingOrUnknownAtomicity() {
        let missing = """
        {"acceptedCount":0,"duplicateCount":0,"events":[]}
        """.data(using: .utf8)!
        XCTAssertThrowsError(try JIAProgressBatchReceiptParser.acknowledgedEventIds(
            from: missing, expectedEventIds: ["event-a"]))

        let partial = """
        {"atomicity":"PARTIAL","acceptedCount":0,"duplicateCount":0,"events":[]}
        """.data(using: .utf8)!
        XCTAssertThrowsError(try JIAProgressBatchReceiptParser.acknowledgedEventIds(
            from: partial, expectedEventIds: ["event-a"]))
    }

    func testBatchReceiptParserRejectsCountsThatDoNotMatchPerEventStatuses() {
        let mismatched = """
        {"atomicity":"ALL_OR_NOTHING","acceptedCount":2,"duplicateCount":0,"events":[
          {"eventId":"event-a","status":"ACCEPTED","occurredAt":"2026-12-03T10:00:00Z"},
          {"eventId":"event-b","status":"DUPLICATE","occurredAt":"2026-12-03T10:00:01Z"}
        ]}
        """.data(using: .utf8)!
        XCTAssertThrowsError(try JIAProgressBatchReceiptParser.acknowledgedEventIds(
            from: mismatched, expectedEventIds: ["event-a", "event-b"]))
    }

    func testBatchReceiptParserRejectsPartialOrUnexpectedReceipts() {
        let partial = """
        {"atomicity":"ALL_OR_NOTHING","acceptedCount":1,"duplicateCount":0,"events":[
          {"eventId":"event-a","status":"ACCEPTED","occurredAt":"2026-12-03T10:00:00Z"}
        ]}
        """.data(using: .utf8)!
        XCTAssertThrowsError(try JIAProgressBatchReceiptParser.acknowledgedEventIds(
            from: partial, expectedEventIds: ["event-a", "event-b"]))

        let unexpected = """
        {"atomicity":"ALL_OR_NOTHING","acceptedCount":1,"duplicateCount":0,"events":[
          {"eventId":"other","status":"ACCEPTED","occurredAt":"2026-12-03T10:00:00Z"}
        ]}
        """.data(using: .utf8)!
        XCTAssertThrowsError(try JIAProgressBatchReceiptParser.acknowledgedEventIds(
            from: unexpected, expectedEventIds: ["event-a"]))
    }

    func testConcurrentQueueMutationsDoNotLoseDistinctEvents() {
        let concurrentQueue = queue!
        DispatchQueue.concurrentPerform(iterations: 200) { index in
            XCTAssertTrue(concurrentQueue.enqueueBookmark(slug: "concurrent-\(index)", bookmarked: index.isMultiple(of: 2)))
        }
        XCTAssertEqual(concurrentQueue.pendingCount, 200)
        XCTAssertEqual(concurrentQueue.pendingBookmarks().count, 200)
    }


    func testLegacyQueueWithoutEventIdsMigratesAndPersistsIdentityAcrossRestart() throws {
        let legacy = """
        {
          "progress": {
            "legacy-lesson": {
              "lessonSlug": "legacy-lesson",
              "contentRevision": 2,
              "progressPercent": 35,
              "lastPosition": {},
              "updatedAt": 123
            }
          },
          "bookmarks": {}
        }
        """.data(using: .utf8)!
        try legacy.write(to: fileURL)

        let migrated = JIAOfflineActivityQueue(fileURL: fileURL)
        let firstId = try XCTUnwrap(migrated.pendingProgress().first?.eventId)
        XCTAssertFalse(firstId.isEmpty)

        let reopened = JIAOfflineActivityQueue(fileURL: fileURL)
        XCTAssertEqual(reopened.pendingProgress().first?.eventId, firstId)
    }

    func testInFlightProgressAndBookmarkRemainDurableAcrossQueueRecreationUntilExactAck() throws {
        queue.enqueueProgress(slug: "restart-progress", revision: 2, percent: 48,
            lastPosition: ["offset": .number(480)])
        queue.enqueueBookmark(slug: "restart-bookmark", bookmarked: true)
        let sentProgress = try XCTUnwrap(queue.pendingProgress().first)
        let sentBookmark = try XCTUnwrap(queue.pendingBookmarks().first)

        // Simulate process termination after the request was sent but before its receipt
        // was persisted locally. Reopening the file must make the same event identities
        // available for an idempotent retry.
        let reopened = JIAOfflineActivityQueue(fileURL: fileURL)
        let recoveredProgress = try XCTUnwrap(reopened.pendingProgress().first)
        let recoveredBookmark = try XCTUnwrap(reopened.pendingBookmarks().first)
        XCTAssertEqual(recoveredProgress.eventId, sentProgress.eventId)
        XCTAssertEqual(recoveredBookmark.eventId, sentBookmark.eventId)
        XCTAssertEqual(recoveredProgress.progressPercent, 48)
        XCTAssertTrue(recoveredBookmark.bookmarked)

        // A stale/mismatched acknowledgement cannot discard a recovered queue row.
        let mismatched = JIAQueuedProgress(lessonSlug: recoveredProgress.lessonSlug,
            contentRevision: recoveredProgress.contentRevision,
            progressPercent: recoveredProgress.progressPercent,
            lastPosition: recoveredProgress.lastPosition,
            updatedAt: recoveredProgress.updatedAt, eventId: "different-event-id")
        XCTAssertFalse(reopened.acknowledge(mismatched))
        XCTAssertEqual(reopened.pendingProgress().first?.eventId, sentProgress.eventId)

        XCTAssertTrue(reopened.acknowledge(recoveredProgress))
        XCTAssertTrue(reopened.pendingProgress().isEmpty)
        XCTAssertEqual(reopened.pendingBookmarks().first?.eventId, sentBookmark.eventId)
        XCTAssertTrue(reopened.acknowledge(recoveredBookmark))
        XCTAssertEqual(reopened.pendingCount, 0)
    }

}
