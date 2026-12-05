import XCTest
@testable import JIAClient
final class JIAPracticeQueueRefreshPolicyTests:XCTestCase {
 func testNeverSyncedQueueRunsImmediately(){let d=JIAPracticeQueueRefreshPolicy.decide(.init(lastSuccess:nil,pendingEvents:1,consecutiveFailures:0),now:Date());XCTAssertTrue(d.shouldSync);XCTAssertEqual(d.reason,"NEVER_SYNCED")}
 func testFailureBackoffDefersRetry(){let now=Date(timeIntervalSince1970:1000);let d=JIAPracticeQueueRefreshPolicy.decide(.init(lastSuccess:now,pendingEvents:1,consecutiveFailures:2),now:now.addingTimeInterval(20));XCTAssertFalse(d.shouldSync);XCTAssertEqual(d.reason,"BACKOFF")}
 func testEmptyQueueDoesNotWakeWorker(){let d=JIAPracticeQueueRefreshPolicy.decide(.init(lastSuccess:nil,pendingEvents:0,consecutiveFailures:0),now:Date());XCTAssertFalse(d.shouldSync)}
}