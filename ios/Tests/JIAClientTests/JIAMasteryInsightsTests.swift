import XCTest
@testable import JIAClient
final class JIAMasteryInsightsTests:XCTestCase {
 func testUnassessedTopicIsNotMastered(){let t=JIAMasteryTopic(topicSlug:"jvm",topicName:"JVM",answers:0,correct:0,completedLessons:2);XCTAssertEqual(t.band,"Not assessed");XCTAssertEqual(t.accuracy,0)}
 func testAccuracyAndBands(){let t=JIAMasteryTopic(topicSlug:"java",topicName:"Java",answers:20,correct:18,completedLessons:4,masteryScore:89,masteryBand:"MASTERED");XCTAssertEqual(t.accuracy,90);XCTAssertEqual(t.band,"Mastered")}
 func testServerReviewDueBandAndFlagArePreserved(){let t=JIAMasteryTopic(topicSlug:"jvm",topicName:"JVM",answers:20,correct:19,completedLessons:8,masteryScore:72,masteryBand:"REVIEW_DUE",reviewDue:true);XCTAssertEqual(t.band,"Review due");XCTAssertTrue(t.reviewDue)}
}
