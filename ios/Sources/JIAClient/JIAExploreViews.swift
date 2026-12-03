import SwiftUI

public struct JIACategory: Codable, Sendable, Identifiable, Equatable {
    public let id: UUID
    public let slug: String
    public let name: String
    public let technologySlug: String?
}

public struct JIACategoryListView: View {
    let technology: JIATechnology
    let client: JIAAPIClient
    @ObservedObject var session: JIAAuthSession
    let offlineStore: JIAOfflineContentStore
    let offlineActivityQueue: JIAOfflineActivityQueue
    @State private var categories: [JIACategory] = []
    @State private var loading = true
    @State private var errorMessage: String?
    @State private var requestGeneration = JIARequestGeneration()

    public init(technology: JIATechnology, client: JIAAPIClient, session: JIAAuthSession, offlineStore: JIAOfflineContentStore, offlineActivityQueue: JIAOfflineActivityQueue) {
        self.technology = technology
        self.client = client
        self.session = session
        self.offlineStore = offlineStore
        self.offlineActivityQueue = offlineActivityQueue
    }

    public var body: some View {
        List {
            if loading { ProgressView("Loading categories") }
            if let errorMessage {
                VStack(alignment: .leading, spacing: 8) {
                    Text(errorMessage).foregroundStyle(.red)
                    Button("Retry") { Task { await load() } }
                }
            }
            ForEach(categories) { category in
                NavigationLink(category.name) {
                    JIALessonListView(category: category, client: client, session: session, offlineStore: offlineStore, offlineActivityQueue: offlineActivityQueue)
                }
            }
        }
        .navigationTitle(technology.name)
        .task { await load() }
        .refreshable { await load() }
        .onDisappear { requestGeneration.invalidate() }
    }

    private func load() async {
        let generation = requestGeneration.begin()
        loading = true
        defer {
            if requestGeneration.isCurrent(generation) { loading = false }
        }
        do {
            let response: [JIACategory] = try await client.request(
                "/api/v1/technologies/\(technology.slug)/categories")
            guard requestGeneration.isCurrent(generation) else { return }
            categories = response
            errorMessage = nil
        } catch {
            guard requestGeneration.isCurrent(generation) else { return }
            errorMessage = error.localizedDescription
        }
    }
}

public struct JIALessonListView: View {
    let category: JIACategory
    let client: JIAAPIClient
    @ObservedObject var session: JIAAuthSession
    let offlineStore: JIAOfflineContentStore
    let offlineActivityQueue: JIAOfflineActivityQueue
    @State private var lessons: [JIALessonSummary] = []
    @State private var loading = true
    @State private var errorMessage: String?
    @State private var requestGeneration = JIARequestGeneration()

    public init(category: JIACategory, client: JIAAPIClient, session: JIAAuthSession, offlineStore: JIAOfflineContentStore, offlineActivityQueue: JIAOfflineActivityQueue) {
        self.category = category
        self.client = client
        self.session = session
        self.offlineStore = offlineStore
        self.offlineActivityQueue = offlineActivityQueue
    }

    public var body: some View {
        List {
            if loading { ProgressView("Loading lessons") }
            if let errorMessage {
                VStack(alignment: .leading, spacing: 8) {
                    Text(errorMessage).foregroundStyle(.red)
                    Button("Retry") { Task { await load() } }
                }
            }
            ForEach(lessons) { lesson in
                NavigationLink {
                    JIALessonDetailView(lesson: lesson, client: client, session: session, offlineStore: offlineStore, offlineActivityQueue: offlineActivityQueue)
                } label: {
                    VStack(alignment: .leading, spacing: 4) {
                        Text(lesson.title).font(.headline)
                        Text(lesson.difficulty).font(.caption).foregroundStyle(.secondary)
                        if let summary = lesson.summary { Text(summary).font(.subheadline) }
                    }
                }
            }
        }
        .navigationTitle(category.name)
        .task { await load() }
        .refreshable { await load() }
    }

    private func load() async {
        let generation = requestGeneration.begin()
        loading = true
        defer {
            if requestGeneration.isCurrent(generation) { loading = false }
        }
        do {
            let response: [JIALessonSummary] = try await client.request(
                "/api/v1/categories/\(category.slug)/lessons")
            guard requestGeneration.isCurrent(generation) else { return }
            lessons = response
            errorMessage = nil
        } catch {
            guard requestGeneration.isCurrent(generation) else { return }
            errorMessage = error.localizedDescription
        }
    }
}

private struct JIAFullLesson: Decodable, Sendable {
    let contentJson: String?
    let contentRevision: Int?
}

public struct JIALessonDetailView: View {
    let lesson: JIALessonSummary
    let client: JIAAPIClient
    @ObservedObject var session: JIAAuthSession
    let offlineStore: JIAOfflineContentStore
    let offlineActivityQueue: JIAOfflineActivityQueue
    @State private var content: JIALessonContent?
    @State private var loading = true
    @State private var errorMessage: String?
    @State private var isBookmarked = false
    @State private var savedProgress = 0.0
    @State private var progressToSave = 0.0
    @State private var isOfflineContent = false

    public init(lesson: JIALessonSummary, client: JIAAPIClient, session: JIAAuthSession, offlineStore: JIAOfflineContentStore, offlineActivityQueue: JIAOfflineActivityQueue) {
        self.lesson = lesson
        self.client = client
        self.session = session
        self.offlineStore = offlineStore
        self.offlineActivityQueue = offlineActivityQueue
    }

    public var body: some View {
        Group {
            if loading { ProgressView("Loading lesson") }
            else if let content {
                VStack(alignment: .leading, spacing: 8) {
                    if isOfflineContent { Label("Offline saved content", systemImage: "wifi.slash").font(.caption).foregroundStyle(.secondary) }
                    JIALessonReaderView(content: content)
                }
            }
            else if let errorMessage { ContentUnavailableView("Unable to load lesson", systemImage: "exclamationmark.triangle", description: Text(errorMessage)) }
            else { ContentUnavailableView("Lesson content unavailable", systemImage: "doc.text") }
        }
        .navigationTitle(lesson.title)
        .task { await load(); await loadLearnerState() }
        .toolbar {
            if session.canUseLearnerFeatures {
                ToolbarItem(placement: .automatic) {
                    Button { Task { await toggleBookmark() } } label: {
                        Label(isBookmarked ? "Remove bookmark" : "Bookmark lesson",
                              systemImage: isBookmarked ? "bookmark.fill" : "bookmark")
                    }
                }
            }
        }
        .safeAreaInset(edge: .bottom) {
            if session.isSignedIn {
                HStack {
                    Text("Progress")
                    Slider(value: $progressToSave, in: 0...100, step: 5)
                    Text("\(Int(progressToSave))%")
                    Button("Save") { Task { await saveProgress() } }
                }.padding().background(.regularMaterial)
            }
        }
    }

    private func loadLearnerState() async {
        await session.ensureAccessToken()
        if let token = session.accessToken {
            do {
                let progress: [JIALessonProgress] = try await client.request(
                    "/api/v1/me/lesson-progress", token: token)
                if let item = progress.first(where: { $0.lessonSlug == lesson.slug }) {
                    savedProgress = item.progressPercent
                    progressToSave = item.progressPercent
                }
                let bookmarks: [JIABookmark] = try await client.request(
                    "/api/v1/me/bookmarks", token: token)
                isBookmarked = bookmarks.contains { $0.lessonSlug == lesson.slug }
            } catch {
                errorMessage = error.localizedDescription
            }
        }
        // Local queued state is authoritative until its exact snapshot is acknowledged.
        if let queued = offlineActivityQueue.pendingProgress().first(where: { $0.lessonSlug == lesson.slug }) {
            savedProgress = queued.progressPercent
            progressToSave = queued.progressPercent
        }
        if let queued = offlineActivityQueue.pendingBookmarks().first(where: { $0.lessonSlug == lesson.slug }) {
            isBookmarked = queued.bookmarked
        }
    }

    private func saveProgress() async {
        guard session.canUseLearnerFeatures else { errorMessage = "Sign in once to enable offline progress."; return }
        guard offlineActivityQueue.enqueueProgress(slug: lesson.slug, revision: lesson.contentRevision,
            percent: progressToSave, lastPosition: ["source": .string("ios-reader-slider")]) else {
            errorMessage = "Offline activity queue is full. Sync pending activity before saving more progress; queued data has been preserved."
            return
        }
        savedProgress = progressToSave
        await session.ensureAccessToken()
        guard let token = session.accessToken else {
            errorMessage = "Progress saved locally; it will sync after reconnecting."
            return
        }
        let sync = JIAOfflineActivitySyncService(client: client, queue: offlineActivityQueue)
        let report = await sync.syncPending(token: token)
        errorMessage = report.failures == 0
            ? "Progress saved and synced."
            : "Progress saved on this device; sync will retry when connected."
    }

    private func toggleBookmark() async {
        guard session.canUseLearnerFeatures else { errorMessage = "Sign in once to enable offline bookmarks."; return }
        let desired = !isBookmarked
        guard offlineActivityQueue.enqueueBookmark(slug: lesson.slug, bookmarked: desired) else {
            errorMessage = "Offline activity queue is full. Sync pending activity before changing more bookmarks; queued data has been preserved."
            return
        }
        isBookmarked = desired
        await session.ensureAccessToken()
        guard let token = session.accessToken else {
            errorMessage = "Bookmark saved locally; it will sync after reconnecting."
            return
        }
        let sync = JIAOfflineActivitySyncService(client: client, queue: offlineActivityQueue)
        let report = await sync.syncPending(token: token)
        errorMessage = report.failures == 0
            ? "Bookmark synced."
            : "Bookmark saved on this device; sync will retry when connected."
    }

    private struct ProgressUpdate: Encodable {
        let contentRevision: Int
        let progressPercent: Double
        let lastPosition: [String: JIAJSONValue]
    }

    private func load() async {
        loading = true
        defer { loading = false }
        do {
            let response: JIAFullLesson = try await client.request("/api/v1/lessons/\(lesson.slug)")
            guard let raw = response.contentJson, let data = raw.data(using: .utf8) else {
                throw JIAAPIError.invalidResponse
            }
            content = try JSONDecoder().decode(JIALessonContent.self, from: data)
            isOfflineContent = false
            errorMessage = nil
        } catch {
            if let cached = offlineStore.cachedLesson(slug: lesson.slug),
               let data = cached.contentJson.data(using: .utf8),
               let decoded = try? JSONDecoder().decode(JIALessonContent.self, from: data) {
                content = decoded
                isOfflineContent = true
                errorMessage = nil
            } else {
                errorMessage = error.localizedDescription
            }
        }
    }
}
