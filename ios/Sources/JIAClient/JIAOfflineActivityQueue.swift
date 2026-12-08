import Foundation
import CryptoKit

public struct JIAQueuedProgress: Codable, Sendable, Equatable, Identifiable {
    public let lessonSlug: String
    public let contentRevision: Int
    public let progressPercent: Double
    public let lastPosition: [String: JIAJSONValue]
    public let updatedAt: Int64
    /// Persisted idempotency key for the exact queued snapshot.
    public var eventId: String? = nil
    public var id: String { lessonSlug }
}

public struct JIAQueuedBookmark: Codable, Sendable, Equatable, Identifiable {
    public let lessonSlug: String
    public let bookmarked: Bool
    public let updatedAt: Int64
    /// Persisted idempotency key for the exact queued snapshot.
    public var eventId: String? = nil
    public var id: String { lessonSlug }
}

/// File-backed, atomic queue. Entries are coalesced by lesson and acknowledged only if
/// the server accepted the exact snapshot that was sent.
public final class JIAOfflineActivityQueue: @unchecked Sendable {
    private let fileURL: URL
    private let encoder = JSONEncoder()
    private let decoder = JSONDecoder()
    // The queue is shared by sync and UI tasks; serialize read-modify-write cycles so
    // concurrent enqueue/acknowledge calls cannot overwrite each other's snapshots.
    private let lock = NSRecursiveLock()
    // Never replace unreadable persisted queue data with an empty state implicitly.
    private var storageCorrupted = false
    public let maximumPendingItems: Int

    public init(fileURL: URL? = nil, maximumPendingItems: Int = 2_000) {
        self.maximumPendingItems = min(max(maximumPendingItems, 100), 100_000)
        self.fileURL = fileURL ?? FileManager.default.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("JIAOfflineActivityQueue.json")
    }

    /// Bind queued events to the authenticated learner and registered academy app.
    /// A different account/app cannot flush another identity's offline activity.
    @discardableResult
    public func bindOwner(userID: String, appCode: String) -> Bool {
        withLock {
            let normalizedUser = userID.trimmingCharacters(in: .whitespacesAndNewlines).lowercased()
            let normalizedApp = appCode.trimmingCharacters(in: .whitespacesAndNewlines)
            guard UUID(uuidString: normalizedUser) != nil,
                  normalizedApp.range(of: "^[A-Z][A-Z0-9_]{2,39}$", options: .regularExpression) != nil else {
                return false
            }
            var state = load()
            let userHash = SHA256.hash(data: Data(normalizedUser.utf8)).map { String(format: "%02x", $0) }.joined()
            let appHash = SHA256.hash(data: Data(normalizedApp.utf8)).map { String(format: "%02x", $0) }.joined()
            let pending = state.progress.count + state.bookmarks.count
            if pending == 0 {
                state.ownerHash = userHash
                state.appCodeHash = appHash
                return save(state)
            }
            if state.ownerHash == nil && state.appCodeHash == nil {
                state.ownerHash = userHash
                state.appCodeHash = appHash
                return save(state)
            }
            return state.ownerHash == userHash && state.appCodeHash == appHash
        }
    }

    /// Pending coalesced records across progress and bookmark queues.
    public var hasCorruptedStorage: Bool { withLock { _ = load(); return storageCorrupted } }

    /// Explicitly discards an unreadable queue file after the learner chooses to reset local activity.
    @discardableResult
    public func resetCorruptedStorage() -> Bool {
        withLock {
            guard storageCorrupted else { return true }
            do {
                if FileManager.default.fileExists(atPath: fileURL.path) {
                    try FileManager.default.removeItem(at: fileURL)
                }
                storageCorrupted = false
                return true
            } catch {
                return false
            }
        }
    }

    public var pendingCount: Int { withLock { let state = load(); return state.progress.count + state.bookmarks.count } }
    public var isAtCapacity: Bool { withLock { let state = load(); return state.progress.count + state.bookmarks.count >= maximumPendingItems } }

    @discardableResult
    public func enqueueProgress(slug: String, revision: Int, percent: Double,
                               lastPosition: [String: JIAJSONValue]) -> Bool {
        guard JIAOfflineContentStore.isSafeLessonSlug(slug), revision > 0, percent.isFinite, (0...100).contains(percent) else {
            return false
        }
        return withLock {
        var state = load()
        let current = state.progress[slug]
        guard current != nil || state.progress.count + state.bookmarks.count < maximumPendingItems else { return false }
        let isNewerRevision = current.map { revision >= $0.contentRevision } ?? true
        state.progress[slug] = JIAQueuedProgress(
            lessonSlug: slug,
            contentRevision: max(revision, current?.contentRevision ?? revision),
            progressPercent: max(percent, current?.progressPercent ?? percent),
            lastPosition: isNewerRevision ? lastPosition : (current?.lastPosition ?? lastPosition),
            updatedAt: max(now(), (current?.updatedAt ?? 0) + 1),
            eventId: UUID().uuidString.lowercased()
        )
        return save(state)
        }
    }

    @discardableResult
    public func enqueueBookmark(slug: String, bookmarked: Bool) -> Bool {
        guard JIAOfflineContentStore.isSafeLessonSlug(slug) else { return false }
        return withLock {
        var state = load()
        let current = state.bookmarks[slug]
        guard current != nil || state.progress.count + state.bookmarks.count < maximumPendingItems else { return false }
        state.bookmarks[slug] = JIAQueuedBookmark(lessonSlug: slug, bookmarked: bookmarked,
            updatedAt: max(now(), (current?.updatedAt ?? 0) + 1),
            eventId: UUID().uuidString.lowercased())
        return save(state)
        }
    }

    public func pendingProgress() -> [JIAQueuedProgress] {
        withLock { load().progress.values.sorted { $0.lessonSlug < $1.lessonSlug } }
    }

    public func pendingBookmarks() -> [JIAQueuedBookmark] {
        withLock { load().bookmarks.values.sorted { $0.lessonSlug < $1.lessonSlug } }
    }

    /// Returns true only when the exact snapshot matched and its removal was durably saved.
    @discardableResult
    public func acknowledge(_ snapshot: JIAQueuedProgress) -> Bool {
        withLock {
            var state = load()
            guard state.progress[snapshot.lessonSlug]?.updatedAt == snapshot.updatedAt,
                  state.progress[snapshot.lessonSlug]?.eventId == snapshot.eventId else { return false }
            state.progress.removeValue(forKey: snapshot.lessonSlug)
            return save(state)
        }
    }

    /// Returns true only when the exact snapshot matched and its removal was durably saved.
    @discardableResult
    public func acknowledge(_ snapshot: JIAQueuedBookmark) -> Bool {
        withLock {
            var state = load()
            guard state.bookmarks[snapshot.lessonSlug]?.updatedAt == snapshot.updatedAt,
                  state.bookmarks[snapshot.lessonSlug]?.eventId == snapshot.eventId else { return false }
            state.bookmarks.removeValue(forKey: snapshot.lessonSlug)
            return save(state)
        }
    }

    private func withLock<T>(_ operation: () -> T) -> T {
        lock.lock()
        defer { lock.unlock() }
        return operation()
    }

    private func now() -> Int64 { Int64(Date().timeIntervalSince1970 * 1000) }

    private func load() -> QueueState {
        guard FileManager.default.fileExists(atPath: fileURL.path) else { return QueueState() }
        guard let data = try? Data(contentsOf: fileURL) else {
            storageCorrupted = true
            return QueueState()
        }
        guard var state = try? decoder.decode(QueueState.self, from: data) else {
            storageCorrupted = true
            return QueueState()
        }
        // One-time migration for queue files written before stable event IDs existed.
        // Persist generated IDs immediately so a process restart cannot change a retry body.
        var migrated = false
        for (slug, item) in Array(state.progress) where item.eventId == nil {
            state.progress[slug] = JIAQueuedProgress(
                lessonSlug: item.lessonSlug, contentRevision: item.contentRevision,
                progressPercent: item.progressPercent, lastPosition: item.lastPosition,
                updatedAt: item.updatedAt, eventId: UUID().uuidString.lowercased())
            migrated = true
        }
        for (slug, item) in Array(state.bookmarks) where item.eventId == nil {
            state.bookmarks[slug] = JIAQueuedBookmark(
                lessonSlug: item.lessonSlug, bookmarked: item.bookmarked,
                updatedAt: item.updatedAt, eventId: UUID().uuidString.lowercased())
            migrated = true
        }
        if migrated { _ = save(state) }
        return state
    }

    private func save(_ state: QueueState) -> Bool {
        // Keep the original bytes intact until an explicit reset acknowledges data loss.
        guard !storageCorrupted else { return false }
        do {
            try FileManager.default.createDirectory(at: fileURL.deletingLastPathComponent(),
                                                   withIntermediateDirectories: true)
            let data = try encoder.encode(state)
            try data.write(to: fileURL, options: .atomic)
            return true
        } catch { return false }
    }

    private struct QueueState: Codable {
        var progress: [String: JIAQueuedProgress] = [:]
        var bookmarks: [String: JIAQueuedBookmark] = [:]
        var ownerHash: String?
        var appCodeHash: String?
    }
}

public enum JIAProgressBatchReceiptParser {
    public enum ReceiptError: Error, Equatable {
        case invalidEnvelope
        case incompleteReceipts
        case unexpectedEvent
        case invalidStatus
        case invalidTimestamp
    }

    /// Accepts only a complete, exact receipt set. Partial or malformed responses must
    /// leave every submitted local snapshot queued for a safe retry.
    public static func acknowledgedEventIds(from data: Data, expectedEventIds: [String]) throws -> Set<String> {
        guard !expectedEventIds.isEmpty, expectedEventIds.count <= 100,
              Set(expectedEventIds).count == expectedEventIds.count,
              let root = try? JSONSerialization.jsonObject(with: data) as? [String: Any],
              root["atomicity"] as? String == "ALL_OR_NOTHING",
              let acceptedCount = root["acceptedCount"] as? Int,
              let duplicateCount = root["duplicateCount"] as? Int,
              let events = root["events"] as? [[String: Any]],
              acceptedCount >= 0, duplicateCount >= 0,
              acceptedCount + duplicateCount == events.count,
              events.count == expectedEventIds.count else {
            throw ReceiptError.invalidEnvelope
        }

        let expected = Set(expectedEventIds)
        var acknowledged = Set<String>()
        var acceptedSeen = 0
        var duplicateSeen = 0
        let fractional = ISO8601DateFormatter()
        fractional.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        let standard = ISO8601DateFormatter()
        standard.formatOptions = [.withInternetDateTime]

        for event in events {
            guard let eventId = event["eventId"] as? String, expected.contains(eventId),
                  acknowledged.insert(eventId).inserted else {
                throw ReceiptError.unexpectedEvent
            }
            guard let status = event["status"] as? String else {
                throw ReceiptError.invalidStatus
            }
            if status == "ACCEPTED" { acceptedSeen += 1 }
            else if status == "DUPLICATE" { duplicateSeen += 1 }
            else { throw ReceiptError.invalidStatus }
            guard let timestamp = event["occurredAt"] as? String,
                  fractional.date(from: timestamp) != nil || standard.date(from: timestamp) != nil else {
                throw ReceiptError.invalidTimestamp
            }
        }
        guard acknowledged == expected else { throw ReceiptError.incompleteReceipts }
        guard acceptedSeen == acceptedCount, duplicateSeen == duplicateCount else {
            throw ReceiptError.invalidEnvelope
        }
        return acknowledged
    }
}

@MainActor
final class JIASyncRunGate {
    private var active = false

    func begin() -> Bool {
        guard !active else { return false }
        active = true
        return true
    }

    func end() { active = false }
}

@MainActor
public final class JIAOfflineActivitySyncService {
    private let client: JIAAPIClient
    private let queue: JIAOfflineActivityQueue
    // Main-actor isolation does not prevent re-entry while an async request is suspended.
    private let syncGate = JIASyncRunGate()

    public init(client: JIAAPIClient, queue: JIAOfflineActivityQueue) {
        self.client = client
        self.queue = queue
    }

    public func syncPending(token: String) async -> (progress: Int, bookmarks: Int, failures: Int) {
        let progress = queue.pendingProgress()
        let bookmarks = queue.pendingBookmarks()
        // Report deferred work as pending rather than returning a false successful sync.
        guard syncGate.begin() else { return (0, 0, progress.count + bookmarks.count) }
        defer { syncGate.end() }
        let events = progress.compactMap(Self.progressEvent) + bookmarks.compactMap(Self.bookmarkEvent)
        guard !events.isEmpty else { return (0, 0, 0) }

        var progressCount = 0
        var bookmarkCount = 0
        var failures = 0
        for batch in stride(from: 0, to: events.count, by: 100).map({ Array(events[$0..<min($0 + 100, events.count)]) }) {
            let body: Data
            do {
                body = try JSONEncoder().encode(BatchRequest(events: batch))
            } catch {
                failures += batch.count
                continue
            }

            var attempt = 1
            while true {
                do {
                    let response = try await client.perform("/api/v1/me/progress-events/batch",
                        token: token, method: "POST", body: body)
                    let eventIds = batch.map(\.eventId)
                    let acknowledged = try JIAProgressBatchReceiptParser.acknowledgedEventIds(
                        from: response, expectedEventIds: eventIds)
                    // Parse and validate the complete receipt set before acknowledging any row.
                    for event in batch where acknowledged.contains(event.eventId) {
                        if let snapshot = event.progressSnapshot {
                            if queue.acknowledge(snapshot) { progressCount += 1 }
                            else { failures += 1 }
                        }
                        if let snapshot = event.bookmarkSnapshot {
                            if queue.acknowledge(snapshot) { bookmarkCount += 1 }
                            else { failures += 1 }
                        }
                    }
                    break
                } catch {
                    if Task.isCancelled {
                        failures += batch.count
                        break
                    }
                    let statusCode: Int
                    if case JIAAPIError.httpStatus(let status) = error {
                        statusCode = status
                    } else if error is URLError {
                        statusCode = 503
                    } else {
                        failures += batch.count
                        break
                    }
                    guard JIAProgressSyncRetryPolicy.shouldRetry(attempt: attempt, statusCode: statusCode),
                          let delay = JIAProgressSyncRetryPolicy.delay(attempt: attempt, jitterFraction: 0.2) else {
                        failures += batch.count
                        break
                    }
                    do {
                        try await Task.sleep(nanoseconds: UInt64(delay * 1_000_000_000))
                    } catch {
                        failures += batch.count
                        break
                    }
                    attempt += 1
                }
            }
        }
        return (progressCount, bookmarkCount, failures)
    }

    private static func progressEvent(_ item: JIAQueuedProgress) -> BatchEvent? {
        guard let eventId = item.eventId else { return nil }
        let payload: [String: JIAJSONValue] = [
            "contentRevision": .number(Double(item.contentRevision)),
            "progressPercent": .number(item.progressPercent),
            "lastPosition": .object(item.lastPosition)
        ]
        let type = item.progressPercent >= 100 ? "LESSON_COMPLETED" : "LESSON_STARTED"
        return BatchEvent(eventId: eventId, eventType: type,
            occurredAt: timestamp(item.updatedAt), lessonSlug: item.lessonSlug,
            payload: payload, progressSnapshot: item, bookmarkSnapshot: nil)
    }

    private static func bookmarkEvent(_ item: JIAQueuedBookmark) -> BatchEvent? {
        guard let eventId = item.eventId else { return nil }
        return BatchEvent(eventId: eventId, eventType: "BOOKMARK_CHANGED",
            occurredAt: timestamp(item.updatedAt), lessonSlug: item.lessonSlug,
            payload: ["bookmarked": .bool(item.bookmarked)],
            progressSnapshot: nil, bookmarkSnapshot: item)
    }

    private static func timestamp(_ milliseconds: Int64) -> String {
        let formatter = ISO8601DateFormatter()
        formatter.formatOptions = [.withInternetDateTime, .withFractionalSeconds]
        return formatter.string(from: Date(timeIntervalSince1970: Double(milliseconds) / 1_000))
    }

    private struct BatchRequest: Encodable {
        let events: [BatchEvent]
    }

    private struct BatchEvent: Encodable {
        let eventId: String
        let eventType: String
        let occurredAt: String
        let lessonSlug: String
        let payload: [String: JIAJSONValue]
        let progressSnapshot: JIAQueuedProgress?
        let bookmarkSnapshot: JIAQueuedBookmark?

        enum CodingKeys: String, CodingKey {
            case eventId, eventType, occurredAt, lessonSlug, payload
        }
    }
}
