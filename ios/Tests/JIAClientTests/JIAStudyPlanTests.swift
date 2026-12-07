import XCTest
@testable import JIAClient
final class JIAStudyPlanTests: XCTestCase {
    func testBudgetClampAndTaskTruncation() {
        XCTAssertEqual(JIAStudyPlanBudget.clamp(0), 10)
        XCTAssertEqual(JIAStudyPlanBudget.clamp(500), 180)
        let tasks = [
            JIAStudyPlanTask(kind: "TOPIC", title: "Concurrency", lessonSlug: nil, topicSlug: "threads", minutes: 15, reason: "Weak"),
            JIAStudyPlanTask(kind: "LESSON", title: "Streams", lessonSlug: "streams", topicSlug: nil, minutes: 20, reason: "Resume")
        ]
        let plan = JIAStudyPlanBudget.allocate(tasks, minutes: 20)
        XCTAssertEqual(plan.map(\.minutes), [15, 5])
        XCTAssertEqual(plan.reduce(0) { $0 + $1.minutes }, 20)
    }
    func testEmptyPlanIsStable() {
        XCTAssertTrue(JIAStudyPlanBudget.allocate([], minutes: 30).isEmpty)
    }

    func testStudyPlanTaskDecodesAndPreservesReasonDueDateAndUnlockTargets() throws {
        let json = """
        {"kind":"UNLOCK_PREREQUISITE","title":"Complete Java basics","lessonSlug":"java-basics",
         "topicSlug":"java","minutes":15,"reason":"Required before streams",
         "dueAt":"2026-12-08T09:00:00Z","reasonCode":"PREREQUISITE_REQUIRED",
         "unlocksLessonSlugs":["streams","collections"],"offlineAvailable":false}
        """.data(using: .utf8)!
        let task = try JSONDecoder().decode(JIAStudyPlanTask.self, from: json)
        let allocated = JIAStudyPlanBudget.allocate([task], minutes: 10)[0]
        XCTAssertEqual(allocated.reasonCode, "PREREQUISITE_REQUIRED")
        XCTAssertEqual(allocated.dueAt, "2026-12-08T09:00:00Z")
        XCTAssertEqual(allocated.unlocksLessonSlugs, ["streams", "collections"])
        XCTAssertEqual(allocated.offlineAvailable, false)
        XCTAssertEqual(allocated.minutes, 10)
    }

    func testLegacyStudyPlanTaskDecodesWithoutOptionalRecommendationMetadata() throws {
        let json = """
        {"kind":"PRACTICE_TOPIC","title":"Concurrency","topicSlug":"concurrency",
         "minutes":10,"reason":"Weak topic"}
        """.data(using: .utf8)!
        let task = try JSONDecoder().decode(JIAStudyPlanTask.self, from: json)
        XCTAssertNil(task.reasonCode)
        XCTAssertNil(task.dueAt)
        XCTAssertNil(task.unlocksLessonSlugs)
    }
}
