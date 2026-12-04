import XCTest
@testable import JIAClient
final class JIAMasteryRiskPolicyTests:XCTestCase {
 func testWeakStaleTopicRanksFirst(){let now=Date(timeIntervalSince1970:1_000_000);let rows=[JIAMasteryEvidence(slug:"strong",attempts:10,correct:9,confidence:90,lastActivity:now),JIAMasteryEvidence(slug:"weak",attempts:10,correct:2,confidence:20,lastActivity:nil)];let r=JIAMasteryRiskPolicy.assess(rows,now:now);XCTAssertEqual(r.first?.slug,"weak");XCTAssertEqual(r.first?.risk,"CRITICAL");XCTAssertTrue(r.first?.stale ?? false)}
 func testUnattemptedTopicIsNotMastered(){XCTAssertEqual(JIAMasteryRiskPolicy.assess([.init(slug:"x",attempts:0,correct:0,confidence:100,lastActivity:nil)],now:Date()).first?.masteryPercent,0)}
 func testInvalidEvidenceIsExcluded(){XCTAssertTrue(JIAMasteryRiskPolicy.assess([.init(slug:"x",attempts:2,correct:3,confidence:50,lastActivity:nil)],now:Date()).isEmpty)}
}