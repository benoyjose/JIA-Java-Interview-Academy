import Foundation
import XCTest
@testable import JIAClient

private final class OfflineRequestCounter: @unchecked Sendable {
    private let lock = NSLock()
    private var counts: [String: Int] = [:]
    func next(_ key: String) -> Int {
        lock.lock()
        defer { lock.unlock() }
        counts[key, default: 0] += 1
        return counts[key, default: 0]
    }
    func value(_ key: String) -> Int {
        lock.lock()
        defer { lock.unlock() }
        return counts[key, default: 0]
    }
}

final class JIAOfflineContentStoreTests: XCTestCase {
    private var root: URL!
    private var store: JIAOfflineContentStore!

    override func setUp() {
        super.setUp()
        root = FileManager.default.temporaryDirectory
            .appendingPathComponent("jia-offline-tests-\(UUID().uuidString)", isDirectory: true)
        store = JIAOfflineContentStore(root: root)
    }

    override func tearDown() {
        try? FileManager.default.removeItem(at: root)
        super.tearDown()
    }

    @MainActor
    func testTransientManifestAndLessonFailuresRetryBeforeReleaseActivation() async throws {
        let json = #"{"schemaVersion":1,"blocks":[{"type":"text","text":"retry"}]}"#
        let lesson = JIAReleasedLesson(slug: "retry-lesson", contentRevision: 2, contentJson: json)
        let release = manifest(version: 4, slug: lesson.slug, revision: 2, content: json)
        let counter = OfflineRequestCounter()
        let client = JIAAPIClient(baseURL: URL(string: "https://academy.example.test")!)
        let service = JIAOfflineSyncService(client: client, store: store, requestData: { path in
            if path == "/api/v1/content/releases/latest" {
                if counter.next("manifest") == 1 { throw JIAAPIError.httpStatus(503) }
                return try JSONEncoder().encode(release)
            }
            if counter.next("lesson") == 1 { throw JIAAPIError.httpStatus(429) }
            return try JSONEncoder().encode(lesson)
        }, retrySleep: { _ in })

        let didSync = try await service.syncLatestRelease()
        XCTAssertTrue(didSync)
        XCTAssertEqual(counter.value("manifest"), 2)
        XCTAssertEqual(counter.value("lesson"), 2)
        XCTAssertEqual(store.activeReleaseVersion, 4)
        XCTAssertEqual(store.cachedLesson(slug: lesson.slug)?.contentJson, json)
    }

    func testVerifiedReleaseActivatesAndCanBeReadOffline() throws {
        let json = #"{"schemaVersion":1,"blocks":[{"type":"text","text":"offline"}]}"#
        let lesson = JIAReleasedLesson(slug: "java-memory", contentRevision: 3, contentJson: json)
        let release = manifest(version: 1, slug: lesson.slug, revision: 3, content: json)

        try store.activate(release, lessons: [lesson.slug: lesson])

        XCTAssertEqual(store.activeReleaseVersion, 1)
        XCTAssertEqual(store.cachedLesson(slug: lesson.slug)?.contentJson, json)
        XCTAssertEqual(store.cachedLesson(slug: lesson.slug)?.contentRevision, 3)
    }

    func testReusableLessonRequiresMatchingRevisionChecksumAndManifestSize() throws {
        let content = #"{"blocks":["cached"]}"#
        let lesson = JIAReleasedLesson(slug: "cached-lesson", contentRevision: 4, contentJson: content)
        try store.activate(manifest(version: 3, slug: lesson.slug, revision: 4, content: content),
                           lessons: [lesson.slug: lesson])
        let matching = JIAContentReleaseItem(id: UUID(), slug: lesson.slug, title: "Cached",
            contentRevision: 4, checksum: JIAOfflineContentStore.sha256(content),
            byteSize: Int64(content.utf8.count))
        let wrongRevision = JIAContentReleaseItem(id: UUID(), slug: lesson.slug, title: "Cached",
            contentRevision: 5, checksum: matching.checksum, byteSize: matching.byteSize)
        let wrongChecksum = JIAContentReleaseItem(id: UUID(), slug: lesson.slug, title: "Cached",
            contentRevision: 4, checksum: String(repeating: "0", count: 64), byteSize: matching.byteSize)
        let wrongSize = JIAContentReleaseItem(id: UUID(), slug: lesson.slug, title: "Cached",
            contentRevision: 4, checksum: matching.checksum, byteSize: matching.byteSize! + 1)

        XCTAssertEqual(store.reusableLesson(for: matching), lesson)
        XCTAssertNil(store.reusableLesson(for: wrongRevision))
        XCTAssertNil(store.reusableLesson(for: wrongChecksum))
        XCTAssertNil(store.reusableLesson(for: wrongSize))
    }

    func testLibraryMetricsReportInstalledVersionsAndStorageUsage() throws {
        let content = #"{"blocks":["library"]}"#
        let lesson = JIAReleasedLesson(slug: "library-lesson", contentRevision: 1, contentJson: content)
        try store.activate(manifest(version: 7, slug: lesson.slug, revision: 1, content: content),
                           lessons: [lesson.slug: lesson])

        XCTAssertEqual(store.cachedReleaseVersions, [7])
        XCTAssertGreaterThan(store.storageUsageBytes, 0)

        let next = JIAReleasedLesson(slug: lesson.slug, contentRevision: 2, contentJson: content)
        try store.activate(manifest(version: 8, slug: next.slug, revision: 2, content: content),
                           lessons: [next.slug: next])
        XCTAssertEqual(store.cachedReleaseVersions, [7, 8])
        XCTAssertGreaterThan(store.storageUsageBytes, 0)
    }

    func testStorageUsageIsReportedPerInstalledRelease() throws {
        let content = #"{\"blocks\":[\"usage\"]}"#
        for version in 1...2 {
            let lesson = JIAReleasedLesson(slug: "usage-lesson", contentRevision: version, contentJson: content)
            try store.activate(manifest(version: version, slug: lesson.slug, revision: version, content: content),
                               lessons: [lesson.slug: lesson])
        }

        let usage = store.storageUsageByRelease
        XCTAssertEqual(Set(usage.keys), Set([1, 2]))
        XCTAssertTrue(usage.values.allSatisfy { $0 > 0 })
    }

    func testChecksumFailureDoesNotSwitchActiveRelease() throws {
        let v1Json = #"{"blocks":["stable"]}"#
        let v1 = JIAReleasedLesson(slug: "stable-lesson", contentRevision: 1, contentJson: v1Json)
        try store.activate(manifest(version: 1, slug: v1.slug, revision: 1, content: v1Json),
                           lessons: [v1.slug: v1])

        let v2Json = #"{"blocks":["tampered"]}"#
        let v2 = JIAReleasedLesson(slug: v1.slug, contentRevision: 2, contentJson: v2Json)
        let badItem = JIAContentReleaseItem(id: UUID(), slug: v1.slug, title: v1.slug,
            contentRevision: 2, checksum: JIAOfflineContentStore.sha256("different payload"),
            byteSize: Int64(v2Json.utf8.count))
        let badManifest = JIAContentRelease(version: 2, createdAt: "now", items: [badItem])

        XCTAssertThrowsError(try store.activate(badManifest, lessons: [v1.slug: v2])) { error in
            XCTAssertEqual(error as? JIAOfflineContentError, .checksumMismatch(v1.slug))
        }
        XCTAssertEqual(store.activeReleaseVersion, 1)
        XCTAssertEqual(store.cachedLesson(slug: v1.slug)?.contentJson, v1Json)
    }

    func testDeclaredByteSizeMustMatchVerifiedLessonPayload() throws {
        let content = #"{"schemaVersion":1,"blocks":[{"type":"text","text":"size"}]}"#
        let lesson = JIAReleasedLesson(slug: "size-check", contentRevision: 1, contentJson: content)
        let item = JIAContentReleaseItem(id: UUID(), slug: lesson.slug, title: lesson.slug,
            contentRevision: 1, checksum: JIAOfflineContentStore.sha256(content),
            byteSize: Int64(content.utf8.count + 1))
        let release = JIAContentRelease(version: 1, createdAt: "now", items: [item])

        XCTAssertThrowsError(try store.activate(release, lessons: [lesson.slug: lesson])) { error in
            XCTAssertEqual(error as? JIAOfflineContentError, .invalidByteSize(lesson.slug))
        }
        XCTAssertNil(store.activeReleaseVersion)
    }

    func testMissingPayloadOrRevisionMismatchLeavesPreviousReleaseActive() throws {
        let content = #"{"blocks":["known-good"]}"#
        let item = JIAReleasedLesson(slug: "lesson-x", contentRevision: 1, contentJson: content)
        try store.activate(manifest(version: 1, slug: item.slug, revision: 1, content: content),
                           lessons: [item.slug: item])

        let next = manifest(version: 2, slug: item.slug, revision: 2, content: content)
        XCTAssertThrowsError(try store.activate(next, lessons: [:]))
        XCTAssertEqual(store.activeReleaseVersion, 1)
        XCTAssertEqual(store.cachedLesson(slug: item.slug)?.contentRevision, 1)
    }

    func testReleaseRejectsUnsafeSlugsAndInvalidRevision() throws {
        let content = #"{"ok":true}"#
        let unsafe = JIAContentReleaseItem(id: UUID(), slug: "../escape", title: "Unsafe",
            contentRevision: 1, checksum: JIAOfflineContentStore.sha256(content), byteSize: Int64(content.utf8.count))
        let release = JIAContentRelease(version: 1, createdAt: "now", items: [unsafe])
        let lesson = JIAReleasedLesson(slug: unsafe.slug, contentRevision: 1, contentJson: content)

        XCTAssertThrowsError(try store.activate(release, lessons: [unsafe.slug: lesson])) { error in
            XCTAssertEqual(error as? JIAOfflineContentError, .invalidSlug(unsafe.slug))
        }
        XCTAssertNil(store.activeReleaseVersion)
    }

    func testRetentionKeepsActiveAndNearestRollbackAndRemovesUnneededVersions() {
        XCTAssertEqual(
            JIAOfflineReleaseRetention.releasesToKeep(versions: [1, 2, 3, 4, 5], activeVersion: 4, maximumPrevious: 1),
            Set([4, 3])
        )
        XCTAssertEqual(
            JIAOfflineReleaseRetention.releasesToRemove(versions: [1, 2, 3, 4, 5], activeVersion: 4, maximumPrevious: 1),
            Set([1, 2, 5])
        )
    }

    func testActivationPrunesOldReleaseFoldersButPreservesRollbackRelease() throws {
        let content = #"{"blocks":["content"]}"#
        for version in 1...3 {
            let lesson = JIAReleasedLesson(slug: "release-lesson", contentRevision: version, contentJson: content)
            try store.activate(manifest(version: version, slug: lesson.slug, revision: version, content: content),
                               lessons: [lesson.slug: lesson])
        }
        let releaseFolders = try FileManager.default.contentsOfDirectory(at: root, includingPropertiesForKeys: nil)
            .filter { $0.lastPathComponent.hasPrefix("release-") }
            .map { $0.lastPathComponent }.sorted()
        XCTAssertEqual(releaseFolders, ["release-2", "release-3"])
        XCTAssertEqual(store.activeReleaseVersion, 3)
    }

    func testReleaseInventoryIgnoresFilesAndInvalidDirectoryNames() throws {
        let content = #"{\"blocks\":[\"inventory\"]}"#
        let lesson = JIAReleasedLesson(slug: "inventory-lesson", contentRevision: 7, contentJson: content)
        try store.activate(manifest(version: 7, slug: lesson.slug, revision: 7, content: content),
                           lessons: [lesson.slug: lesson])

        try Data("not a release directory".utf8).write(to: root.appendingPathComponent("release-999"))
        try FileManager.default.createDirectory(at: root.appendingPathComponent("release-0", isDirectory: true),
                                                withIntermediateDirectories: true)
        try FileManager.default.createDirectory(at: root.appendingPathComponent("release-invalid", isDirectory: true),
                                                withIntermediateDirectories: true)

        XCTAssertEqual(store.cachedReleaseVersions, [7])
        XCTAssertEqual(store.pruneRetiredReleases(maximumPrevious: 0), [])
        XCTAssertTrue(FileManager.default.fileExists(atPath: root.appendingPathComponent("release-999").path))
    }

    func testManifestRejectsDuplicateLessonSlugsBeforeActivatingRelease() throws {
        let content = #"{"blocks":["duplicate"]}"#
        let lesson = JIAReleasedLesson(slug: "duplicate-lesson", contentRevision: 1, contentJson: content)
        let first = JIAContentReleaseItem(id: UUID(), slug: lesson.slug, title: lesson.slug,
            contentRevision: 1, checksum: JIAOfflineContentStore.sha256(content),
            byteSize: Int64(content.utf8.count))
        let duplicate = JIAContentReleaseItem(id: UUID(), slug: lesson.slug, title: "Duplicate entry",
            contentRevision: 1, checksum: JIAOfflineContentStore.sha256(content),
            byteSize: Int64(content.utf8.count))
        let release = JIAContentRelease(version: 9, createdAt: "now", items: [first, duplicate])

        XCTAssertThrowsError(try store.activate(release, lessons: [lesson.slug: lesson])) { error in
            XCTAssertEqual(error as? JIAOfflineContentError, .duplicateSlug(lesson.slug))
        }
        XCTAssertNil(store.activeReleaseVersion)
        XCTAssertFalse(FileManager.default.fileExists(atPath: root.appendingPathComponent("staging-9").path))
    }

    func testPruningPreservesStagingBackupAndUnrelatedDirectories() throws {
        let content = #"{"blocks":["retention"]}"#
        for version in 1...3 {
            let lesson = JIAReleasedLesson(slug: "retention-lesson", contentRevision: version, contentJson: content)
            try store.activate(manifest(version: version, slug: lesson.slug, revision: version, content: content),
                               lessons: [lesson.slug: lesson])
        }

        let staging = root.appendingPathComponent("staging", isDirectory: true)
        let backup = root.appendingPathComponent("backup", isDirectory: true)
        let unrelated = root.appendingPathComponent("notes", isDirectory: true)
        for directory in [staging, backup, unrelated] {
            try FileManager.default.createDirectory(at: directory, withIntermediateDirectories: true)
        }

        XCTAssertEqual(store.pruneRetiredReleases(maximumPrevious: 0), [2])
        XCTAssertTrue(FileManager.default.fileExists(atPath: root.appendingPathComponent("release-3").path))
        XCTAssertTrue(FileManager.default.fileExists(atPath: staging.path))
        XCTAssertTrue(FileManager.default.fileExists(atPath: backup.path))
        XCTAssertTrue(FileManager.default.fileExists(atPath: unrelated.path))
    }

    func testCannotRemoveActiveReleaseButCanRemoveInactiveRollbackRelease() throws {
        let content = #"{"blocks":["removal"]}"#
        for version in 1...2 {
            let lesson = JIAReleasedLesson(slug: "removal-lesson", contentRevision: version, contentJson: content)
            try store.activate(manifest(version: version, slug: lesson.slug, revision: version, content: content),
                               lessons: [lesson.slug: lesson])
        }

        XCTAssertThrowsError(try store.removeCachedRelease(version: 2)) { error in
            XCTAssertEqual(error as? JIAOfflineContentError, .cannotRemoveActiveRelease)
        }
        try store.removeCachedRelease(version: 1)
        XCTAssertEqual(store.cachedReleaseVersions, [2])
        XCTAssertEqual(store.activeReleaseVersion, 2)
    }

    func testActivationRejectsOlderReleaseWithoutChangingActiveContent() throws {
        let oldContent = #"{\"revision\":\"old\"}"#
        let currentContent = #"{\"revision\":\"current\"}"#
        let oldLesson = JIAReleasedLesson(slug: "rollback-lesson", contentRevision: 1, contentJson: oldContent)
        let currentLesson = JIAReleasedLesson(slug: "rollback-lesson", contentRevision: 2, contentJson: currentContent)
        try store.activate(manifest(version: 4, slug: oldLesson.slug, revision: 1, content: oldContent),
                           lessons: [oldLesson.slug: oldLesson])
        try store.activate(manifest(version: 6, slug: currentLesson.slug, revision: 2, content: currentContent),
                           lessons: [currentLesson.slug: currentLesson])

        XCTAssertThrowsError(try store.activate(
            manifest(version: 5, slug: oldLesson.slug, revision: 1, content: oldContent),
            lessons: [oldLesson.slug: oldLesson]
        )) { error in
            XCTAssertEqual(error as? JIAOfflineContentError,
                           .releaseVersionRollback(current: 6, incoming: 5))
        }

        XCTAssertEqual(store.activeReleaseVersion, 6)
        XCTAssertEqual(store.cachedLesson(slug: "rollback-lesson")?.contentRevision, 2)
        XCTAssertEqual(store.cachedLesson(slug: "rollback-lesson")?.contentJson, currentContent)
    }

    private func manifest(version: Int, slug: String, revision: Int, content: String) -> JIAContentRelease {
        JIAContentRelease(version: version, createdAt: "2026-11-22T00:00:00Z", items: [
            JIAContentReleaseItem(id: UUID(), slug: slug, title: slug, contentRevision: revision,
                checksum: JIAOfflineContentStore.sha256(content), byteSize: Int64(content.utf8.count))
        ])
    }

    func testConcurrentReleaseReadsAndPruningRemainConsistent() throws {
        let content = #"{"blocks":["concurrent"]}"#
        let lesson = JIAReleasedLesson(slug: "concurrent-lesson", contentRevision: 1, contentJson: content)
        try store.activate(manifest(version: 1, slug: lesson.slug, revision: 1, content: content),
                           lessons: [lesson.slug: lesson])

        let concurrentStore = store!
        DispatchQueue.concurrentPerform(iterations: 100) { _ in
            _ = concurrentStore.cachedLesson(slug: "concurrent-lesson")
            _ = concurrentStore.cachedReleaseVersions
            _ = concurrentStore.storageUsageBytes
            _ = concurrentStore.storageUsageByRelease
            _ = concurrentStore.pruneRetiredReleases(maximumPrevious: 1)
        }
        XCTAssertEqual(concurrentStore.activeReleaseVersion, 1)
        XCTAssertEqual(concurrentStore.cachedLesson(slug: "concurrent-lesson")?.contentJson, content)
    }


}
