import XCTest
@testable import JIAClient
final class JIAProgressSyncRetryPolicyTests:XCTestCase {
 func testRetriesTransientAndRateLimitedResponsesOnly(){
  XCTAssertTrue(JIAProgressSyncRetryPolicy.isRetryable(statusCode:408))
  XCTAssertTrue(JIAProgressSyncRetryPolicy.isRetryable(statusCode:429))
  XCTAssertTrue(JIAProgressSyncRetryPolicy.isRetryable(statusCode:503))
  XCTAssertFalse(JIAProgressSyncRetryPolicy.isRetryable(statusCode:400))
  XCTAssertFalse(JIAProgressSyncRetryPolicy.isRetryable(statusCode:401))
  XCTAssertFalse(JIAProgressSyncRetryPolicy.isRetryable(statusCode:404))
 }
 func testExponentialDelayIsBounded(){
  XCTAssertEqual(JIAProgressSyncRetryPolicy.delay(attempt:1),2)
  XCTAssertEqual(JIAProgressSyncRetryPolicy.delay(attempt:2),4)
  XCTAssertEqual(JIAProgressSyncRetryPolicy.delay(attempt:3),8)
  XCTAssertEqual(JIAProgressSyncRetryPolicy.delay(attempt:20),900)
 }
 func testJitterIsDeterministicAndCapped(){
  XCTAssertEqual(JIAProgressSyncRetryPolicy.delay(attempt:1,jitterFraction:0.5),3)
  XCTAssertEqual(JIAProgressSyncRetryPolicy.delay(attempt:20,jitterFraction:1),900)
  XCTAssertNil(JIAProgressSyncRetryPolicy.delay(attempt:0))
  XCTAssertNil(JIAProgressSyncRetryPolicy.delay(attempt:1,jitterFraction:2))
 }
 func testRetryStopsAfterMaximumAttempts(){
  XCTAssertTrue(JIAProgressSyncRetryPolicy.shouldRetry(attempt:7,statusCode:503))
  XCTAssertFalse(JIAProgressSyncRetryPolicy.shouldRetry(attempt:8,statusCode:503))
  XCTAssertFalse(JIAProgressSyncRetryPolicy.shouldRetry(attempt:2,statusCode:400))
 }
}