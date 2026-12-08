import Foundation
import CryptoKit

public struct JIAContentRelease: Codable, Sendable, Equatable {
    public let version: Int
    public let createdAt: String
    public let items: [JIAContentReleaseItem]
}

public struct JIAContentReleaseItem: Codable, Sendable, Equatable, Identifiable {
    public let id: UUID
    public let slug: String
    public let title: String
    public let contentRevision: Int
    public let checksum: String
    public let byteSize: Int64?
}

public struct JIAReleasedLesson: Codable, Sendable, Equatable {
    public let slug: String
    public let contentRevision: Int
    public let contentJson: String
}

public struct JIAOfflineCachedLesson: Codable, Sendable, Equatable {
    public let slug: String
    public let contentRevision: Int
    public let contentJson: String
    public let checksum: String
}

public enum JIAOfflineContentError: Error, Equatable {
    case invalidReleaseVersion
    case releaseVersionRollback(current: Int, incoming: Int)
    case invalidSlug(String)
    case missingLesson(String)
    case revisionMismatch(String)
    case checksumMismatch(String)
    case corruptManifest
    case invalidByteSize(String)
    case releaseTooLarge
    case duplicateSlug(String)
    case cannotRemoveActiveRelease
}

/// A release is activated only after every lesson payload has passed its revision and checksum checks.
public final class JIAOfflineContentStore: @unchecked Sendable {
    public static let maximumItemBytes: Int64 = 5 * 1024 * 1024
    public static let maximumReleaseBytes: Int64 = 50 * 1024 * 1024
    public static let maximumManifestItems = 1_000
    private let root: URL
    private let fileManager: FileManager
    private let encoder = JSONEncoder()
    private let decoder = JSONDecoder()
    // The store is shared by reader and sync tasks; serialize filesystem read-modify-write cycles.
    private let lock = NSRecursiveLock()

    public init(root: URL? = nil, fileManager: FileManager = .default) {
        self.root = root ?? fileManager.urls(for: .applicationSupportDirectory, in: .userDomainMask)[0]
            .appendingPathComponent("JIAOfflineContent", isDirectory: true)
        self.fileManager = fileManager
    }

    /// Installed release versions, ordered oldest to newest for library-management UI.
    public var cachedReleaseVersions: [Int] {
        withLock { installedReleaseDirectories().map(\.version).sorted() }
    }

    /// Total on-disk bytes owned by the offline content store, including release metadata.
    public var storageUsageBytes: Int64 {
        withLock {
        guard let enumerator = fileManager.enumerator(at: root, includingPropertiesForKeys: [.isRegularFileKey, .fileSizeKey]) else { return 0 }
        var total: Int64 = 0
        while let url = enumerator.nextObject() as? URL {
            guard let values = try? url.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey]),
                  values.isRegularFile == true, let size = values.fileSize, size > 0 else { continue }
            let (next, overflow) = total.addingReportingOverflow(Int64(size))
            if overflow { return Int64.max }
            total = next
        }
        return total
        }
    }

    /// Disk usage for each installed release, excluding the active pointer and unrelated files.
    public var storageUsageByRelease: [Int: Int64] {
        withLock {
        var usage: [Int: Int64] = [:]
        for release in installedReleaseDirectories() {
            guard let enumerator = fileManager.enumerator(
                at: release.url,
                includingPropertiesForKeys: [.isRegularFileKey, .fileSizeKey]
            ) else { continue }
            var total: Int64 = 0
            while let url = enumerator.nextObject() as? URL {
                guard let values = try? url.resourceValues(forKeys: [.isRegularFileKey, .fileSizeKey]),
                      values.isRegularFile == true, let size = values.fileSize, size > 0 else { continue }
                let (next, overflow) = total.addingReportingOverflow(Int64(size))
                total = overflow ? Int64.max : next
                if overflow { break }
            }
            usage[release.version] = total
        }
        return usage
        }
    }

    public var activeReleaseVersion: Int? {
        withLock {
        guard let data = try? Data(contentsOf: root.appendingPathComponent("active-release.json")),
              let pointer = try? decoder.decode(ActiveRelease.self, from: data) else { return nil }
        return pointer.version
        }
    }

    public func activate(_ release: JIAContentRelease, lessons: [String: JIAReleasedLesson]) throws {
        try withLock {
        guard release.version > 0 else { throw JIAOfflineContentError.invalidReleaseVersion }
        if let currentVersion = activeReleaseVersion, release.version < currentVersion {
            throw JIAOfflineContentError.releaseVersionRollback(current: currentVersion, incoming: release.version)
        }
        guard release.items.count <= Self.maximumManifestItems else { throw JIAOfflineContentError.corruptManifest }
        try fileManager.createDirectory(at: root, withIntermediateDirectories: true)
        let staging = root.appendingPathComponent("staging-\(release.version)", isDirectory: true)
        let destination = root.appendingPathComponent("release-\(release.version)", isDirectory: true)
        try? fileManager.removeItem(at: staging)
        try fileManager.createDirectory(at: staging, withIntermediateDirectories: true)

        do {
            var seenSlugs = Set<String>()
            var totalBytes: Int64 = 0
            for item in release.items {
                guard isSafeSlug(item.slug) else { throw JIAOfflineContentError.invalidSlug(item.slug) }
                guard seenSlugs.insert(item.slug).inserted else { throw JIAOfflineContentError.duplicateSlug(item.slug) }
                guard let lesson = lessons[item.slug] else { throw JIAOfflineContentError.missingLesson(item.slug) }
                guard lesson.slug == item.slug, lesson.contentRevision == item.contentRevision else {
                    throw JIAOfflineContentError.revisionMismatch(item.slug)
                }
                let byteSize = Int64(lesson.contentJson.utf8.count)
                guard byteSize > 0, byteSize <= Self.maximumItemBytes,
                      item.byteSize.map({ $0 == byteSize }) ?? true else {
                    throw JIAOfflineContentError.invalidByteSize(item.slug)
                }
                let (nextTotal, overflow) = totalBytes.addingReportingOverflow(byteSize)
                guard !overflow, nextTotal <= Self.maximumReleaseBytes else {
                    throw JIAOfflineContentError.releaseTooLarge
                }
                totalBytes = nextTotal
                let checksum = Self.sha256(lesson.contentJson)
                guard checksum.caseInsensitiveCompare(item.checksum) == .orderedSame else {
                    throw JIAOfflineContentError.checksumMismatch(item.slug)
                }
                let cached = JIAOfflineCachedLesson(slug: lesson.slug, contentRevision: lesson.contentRevision,
                    contentJson: lesson.contentJson, checksum: checksum)
                let data = try encoder.encode(cached)
                try data.write(to: staging.appendingPathComponent(item.slug + ".json"), options: .atomic)
            }

            try encoder.encode(release).write(to: staging.appendingPathComponent("release.json"), options: .atomic)
            let backup = root.appendingPathComponent("backup-\(release.version)", isDirectory: true)
            try? fileManager.removeItem(at: backup)
            let hadDestination = fileManager.fileExists(atPath: destination.path)
            if hadDestination { try fileManager.moveItem(at: destination, to: backup) }
            do {
                try fileManager.moveItem(at: staging, to: destination)
                let pointer = try encoder.encode(ActiveRelease(version: release.version))
                try pointer.write(to: root.appendingPathComponent("active-release.json"), options: .atomic)
                try? fileManager.removeItem(at: backup)
                _ = pruneRetiredReleases(maximumPrevious: 1)
            } catch {
                try? fileManager.removeItem(at: destination)
                if hadDestination, fileManager.fileExists(atPath: backup.path) {
                    try? fileManager.moveItem(at: backup, to: destination)
                }
                throw error
            }
        } catch {
            try? fileManager.removeItem(at: staging)
            throw error
        }
        }
    }

    /// Retain the active release and a bounded number of rollback releases.
    /// Only release-version directories are considered; staging and backup folders are untouched.
    @discardableResult
    public func pruneRetiredReleases(maximumPrevious: Int = 1) -> [Int] {
        withLock {
        let installed = installedReleaseDirectories()
        let active = activeReleaseVersion
        let remove = JIAOfflineReleaseRetention.releasesToRemove(versions: installed.map(\.version),
            activeVersion: active, maximumPrevious: maximumPrevious)
        for release in installed where remove.contains(release.version) {
            try? fileManager.removeItem(at: release.url)
        }
        return remove.sorted()
        }
    }

    private func installedReleaseDirectories() -> [(version: Int, url: URL)] {
        guard let urls = try? fileManager.contentsOfDirectory(at: root, includingPropertiesForKeys: [.isDirectoryKey]) else {
            return []
        }
        return urls.compactMap { url -> (version: Int, url: URL)? in
            guard let values = try? url.resourceValues(forKeys: [.isDirectoryKey]),
                  values.isDirectory == true else { return nil }
            let name = url.lastPathComponent
            guard name.hasPrefix("release-"),
                  let version = Int(name.dropFirst("release-".count)),
                  version > 0 else { return nil }
            return (version, url)
        }
    }

    /// Removes one installed release without ever deleting the active release pointer target.
    public func removeCachedRelease(version: Int) throws {
        try withLock {
        guard version > 0 else { throw JIAOfflineContentError.invalidReleaseVersion }
        guard activeReleaseVersion != version else {
            throw JIAOfflineContentError.cannotRemoveActiveRelease
        }
        let directory = root.appendingPathComponent("release-\(version)", isDirectory: true)
        guard fileManager.fileExists(atPath: directory.path) else { return }
        guard installedReleaseDirectories().contains(where: { $0.version == version }) else {
            throw JIAOfflineContentError.invalidReleaseVersion
        }
        try fileManager.removeItem(at: directory)
        }
    }

    public func cachedLesson(slug: String) -> JIAOfflineCachedLesson? {
        withLock {
        guard isSafeSlug(slug), let version = activeReleaseVersion else { return nil }
        let url = root.appendingPathComponent("release-\(version)", isDirectory: true)
            .appendingPathComponent(slug + ".json")
        guard let data = try? Data(contentsOf: url),
              let lesson = try? decoder.decode(JIAOfflineCachedLesson.self, from: data),
              Self.sha256(lesson.contentJson).caseInsensitiveCompare(lesson.checksum) == .orderedSame else {
            return nil
        }
        return lesson
        }
    }

    /// Reuses a verified lesson from the active release when every manifest identity field matches.
    /// A mismatch returns nil so the sync service fetches and verifies the newer payload.
    public func reusableLesson(for item: JIAContentReleaseItem) -> JIAReleasedLesson? {
        guard let cached = cachedLesson(slug: item.slug),
              cached.slug == item.slug,
              cached.contentRevision == item.contentRevision,
              cached.checksum.caseInsensitiveCompare(item.checksum) == .orderedSame else {
            return nil
        }
        let byteSize = Int64(cached.contentJson.utf8.count)
        guard byteSize > 0, byteSize <= Self.maximumItemBytes,
              item.byteSize.map({ $0 == byteSize }) ?? true else {
            return nil
        }
        return JIAReleasedLesson(slug: cached.slug, contentRevision: cached.contentRevision,
                                 contentJson: cached.contentJson)
    }

    private func withLock<T>(_ operation: () throws -> T) rethrows -> T {
        lock.lock()
        defer { lock.unlock() }
        return try operation()
    }

    public static func sha256(_ content: String) -> String {
        SHA256.hash(data: Data(content.utf8)).map { String(format: "%02x", $0) }.joined()
    }

    public static func isSafeLessonSlug(_ slug: String) -> Bool {
        !slug.isEmpty && slug.range(of: "^[A-Za-z0-9_-]+$", options: .regularExpression) != nil
    }

    private func isSafeSlug(_ slug: String) -> Bool { Self.isSafeLessonSlug(slug) }

    private struct ActiveRelease: Codable { let version: Int }
}

@MainActor
public final class JIAOfflineSyncService {
    public private(set) var progress: Double = 0
    public private(set) var statusMessage: String?
    private let client: JIAAPIClient
    private let store: JIAOfflineContentStore
    private let requestData: @Sendable (String) async throws -> Data
    private let retrySleep: @Sendable (UInt64) async throws -> Void

    public init(client: JIAAPIClient, store: JIAOfflineContentStore) {
        self.client = client
        self.store = store
        self.requestData = { path in try await client.perform(path) }
        self.retrySleep = { nanoseconds in try await Task.sleep(nanoseconds: nanoseconds) }
    }

    init(client: JIAAPIClient, store: JIAOfflineContentStore,
         requestData: @escaping @Sendable (String) async throws -> Data,
         retrySleep: @escaping @Sendable (UInt64) async throws -> Void = { try await Task.sleep(nanoseconds: $0) }) {
        self.client = client
        self.store = store
        self.requestData = requestData
        self.retrySleep = retrySleep
    }

    private func performWithRetry(_ path: String) async throws -> Data {
        var attempt = 1
        while true {
            try Task.checkCancellation()
            do {
                return try await requestData(path)
            } catch {
                let statusCode: Int
                if let apiError = error as? JIAAPIError, case .httpStatus(let status) = apiError {
                    statusCode = status
                } else if error is URLError {
                    statusCode = 503
                } else {
                    throw error
                }
                guard JIAProgressSyncRetryPolicy.shouldRetry(attempt: attempt, statusCode: statusCode),
                      let seconds = JIAProgressSyncRetryPolicy.delay(
                        attempt: attempt, jitterFraction: Double.random(in: 0...0.2)) else {
                    throw error
                }
                try await retrySleep(UInt64(seconds * 1_000_000_000))
                attempt += 1
            }
        }
    }

    public func syncLatestRelease() async throws -> Bool {
        try Task.checkCancellation()
        let releaseData = try await performWithRetry("/api/v1/content/releases/latest")
        let release = try JSONDecoder().decode(JIAContentRelease.self, from: releaseData)
        guard release.version > 0, release.items.count <= JIAOfflineContentStore.maximumManifestItems else {
            throw JIAOfflineContentError.corruptManifest
        }
        guard Set(release.items.map(\.slug)).count == release.items.count else {
            throw JIAOfflineContentError.corruptManifest
        }
        if let active = store.activeReleaseVersion, active >= release.version {
            statusMessage = "Offline content is already current (release \(active))."
            progress = 1
            return false
        }
        var lessons: [String: JIAReleasedLesson] = [:]
        var totalBytes: Int64 = 0
        let total = max(release.items.count, 1)
        for (index, item) in release.items.enumerated() {
            try Task.checkCancellation()
            guard JIAOfflineContentStore.isSafeLessonSlug(item.slug) else {
                throw JIAOfflineContentError.invalidSlug(item.slug)
            }
            let lesson: JIAReleasedLesson
            if let reusable = store.reusableLesson(for: item) {
                lesson = reusable
            } else {
                let allowed = CharacterSet.alphanumerics.union(CharacterSet(charactersIn: "-_"))
                guard let encodedSlug = item.slug.addingPercentEncoding(withAllowedCharacters: allowed) else {
                    throw JIAOfflineContentError.invalidSlug(item.slug)
                }
                let path = "/api/v1/content/releases/\(release.version)/lessons/\(encodedSlug)"
                let lessonData = try await performWithRetry(path)
                lesson = try JSONDecoder().decode(JIAReleasedLesson.self, from: lessonData)
            }
            try Task.checkCancellation()
            let byteSize = Int64(lesson.contentJson.utf8.count)
            guard byteSize > 0, byteSize <= JIAOfflineContentStore.maximumItemBytes,
                  item.byteSize.map({ $0 == byteSize }) ?? true else {
                throw JIAOfflineContentError.invalidByteSize(item.slug)
            }
            let (nextTotal, overflow) = totalBytes.addingReportingOverflow(byteSize)
            guard !overflow, nextTotal <= JIAOfflineContentStore.maximumReleaseBytes else {
                throw JIAOfflineContentError.releaseTooLarge
            }
            totalBytes = nextTotal
            lessons[item.slug] = lesson
            progress = Double(index + 1) / Double(total)
        }
        try Task.checkCancellation()
        try store.activate(release, lessons: lessons)
        statusMessage = "Offline release \(release.version) is ready."
        return true
    }
}
