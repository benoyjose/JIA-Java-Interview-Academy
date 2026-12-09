import XCTest
@testable import JIAClient
final class JIAOfflineDownloadResumePolicyTests:XCTestCase {
 private let checkpoint=JIAOfflineDownloadResumePolicy.Checkpoint(releaseVersion:8,slug:"java-memory",expectedChecksum:"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",downloadedBytes:40,totalBytes:100)
 func testResumesOnlyMatchingPartialReleaseItem(){
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:checkpoint,releaseVersion:8,slug:"java-memory",checksum:"AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",expectedBytes:100),.resumePartial)
 }
 func testReusesCompleteAndRestartsEmptyCheckpoint(){
  let complete=JIAOfflineDownloadResumePolicy.Checkpoint(releaseVersion:8,slug:"java-memory",expectedChecksum:"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",downloadedBytes:100,totalBytes:100)
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:complete,releaseVersion:8,slug:"java-memory",checksum:"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",expectedBytes:100),.reuseComplete)
  let empty=JIAOfflineDownloadResumePolicy.Checkpoint(releaseVersion:8,slug:"java-memory",expectedChecksum:"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",downloadedBytes:0,totalBytes:100)
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:empty,releaseVersion:8,slug:"java-memory",checksum:"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",expectedBytes:100),.restart)
 }
 func testMismatchedManifestIdentityForcesRestart(){
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:checkpoint,releaseVersion:9,slug:"java-memory",checksum:"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",expectedBytes:100),.restart)
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:checkpoint,releaseVersion:8,slug:"java-memory",checksum:"bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",expectedBytes:100),.restart)
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:checkpoint,releaseVersion:8,slug:"java-memory",checksum:"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",expectedBytes:101),.restart)
 }
 func testMalformedChecksumIsRejectedBeforeResume(){
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:checkpoint,releaseVersion:8,slug:"java-memory",checksum:"ab12",expectedBytes:100),.reject)
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:checkpoint,releaseVersion:8,slug:"java-memory",checksum:String(repeating:"g",count:64),expectedBytes:100),.reject)
 }
 func testInvalidManifestIdentityIsRejected(){
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:nil,releaseVersion:0,slug:"java-memory",checksum:"aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",expectedBytes:100),.reject)
 }
}