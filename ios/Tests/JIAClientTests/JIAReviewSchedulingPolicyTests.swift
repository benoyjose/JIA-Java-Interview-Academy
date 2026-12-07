import XCTest
@testable import JIAClient

final class JIAReviewSchedulingPolicyTests:XCTestCase {
 func testWrongAnswerGetsOneDayInterval(){
  let now=Date(timeIntervalSince1970:100000)
  let s=JIAReviewSignal(id:"q1",wrongAnswers:1,confidence:90,correctStreak:4,lastReviewedAt:now.addingTimeInterval(-86400))
  XCTAssertEqual(JIAReviewSchedulingPolicy.due([s],now:now).first?.id,"q1")
 }
 func testFutureReviewIsNotDue(){
  let now=Date()
  let s=JIAReviewSignal(id:"q1",wrongAnswers:0,confidence:95,correctStreak:5,lastReviewedAt:now)
  XCTAssertTrue(JIAReviewSchedulingPolicy.due([s],now:now).isEmpty)
 }
 func testLimitIsBounded(){XCTAssertTrue(JIAReviewSchedulingPolicy.due([],now:Date(),limit:0).isEmpty)}
 func testInvalidConfidenceIsExcludedAndDuplicateQuestionIsScheduledOnce(){
  let now=Date(timeIntervalSince1970:100000)
  let older=JIAReviewSignal(id:"q1",wrongAnswers:0,confidence:90,correctStreak:4,lastReviewedAt:now.addingTimeInterval(-30*86400))
  let urgent=JIAReviewSignal(id:"q1",wrongAnswers:2,confidence:30,correctStreak:0,lastReviewedAt:now.addingTimeInterval(-86400))
  let invalid=JIAReviewSignal(id:"bad",wrongAnswers:0,confidence:101,correctStreak:5,lastReviewedAt:now.addingTimeInterval(-60*86400))
  let result=JIAReviewSchedulingPolicy.due([older,urgent,invalid],now:now)
  XCTAssertEqual(result.map{$0.id},["q1"])
  XCTAssertEqual(result.first?.priority,100)
 }
}