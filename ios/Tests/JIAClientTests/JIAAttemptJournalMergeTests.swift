import XCTest
@testable import JIAClient
final class JIAAttemptJournalMergeTests:XCTestCase {
 func testMergeDeduplicatesReplay(){let e=JIAAttemptJournalEntry(eventID:"e1",learnerID:"u1",questionID:"q1",occurredAt:Date(timeIntervalSince1970:1),answer:"a",isCorrect:true);let r=JIAAttemptJournalMerge.merge(local:[e],remote:[e],learnerID:"u1");XCTAssertEqual(r.accepted.count,1);XCTAssertEqual(r.duplicates,["e1"])}
 func testCrossLearnerEventsAreRejected(){let e=JIAAttemptJournalEntry(eventID:"e1",learnerID:"u2",questionID:"q1",occurredAt:Date(),answer:"a",isCorrect:false);XCTAssertEqual(JIAAttemptJournalMerge.merge(local:[],remote:[e],learnerID:"u1").rejected,["e1"])}
 func testBlankLearnerCannotMerge(){XCTAssertEqual(JIAAttemptJournalMerge.merge(local:[],remote:[],learnerID:" ").accepted.count,0)}
}