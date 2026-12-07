import XCTest
@testable import JIAClient
final class JIAOfflineDownloadResumePolicyTests:XCTestCase {
 private let checkpoint=JIAOfflineDownloadResumePolicy.Checkpoint(releaseVersion:8,slug:"java-memory",expectedChecksum:"ab12",downloadedBytes:40,totalBytes:100)
 func testResumesOnlyMatchingPartialReleaseItem(){
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:checkpoint,releaseVersion:8,slug:"java-memory",checksum:"AB12",expectedBytes:100),.resumePartial)
 }
 func testReusesCompleteAndRestartsEmptyCheckpoint(){
  let complete=JIAOfflineDownloadResumePolicy.Checkpoint(releaseVersion:8,slug:"java-memory",expectedChecksum:"ab12",downloadedBytes:100,totalBytes:100)
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:complete,releaseVersion:8,slug:"java-memory",checksum:"ab12",expectedBytes:100),.reuseComplete)
  let empty=JIAOfflineDownloadResumePolicy.Checkpoint(releaseVersion:8,slug:"java-memory",expectedChecksum:"ab12",downloadedBytes:0,totalBytes:100)
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:empty,releaseVersion:8,slug:"java-memory",checksum:"ab12",expectedBytes:100),.restart)
 }
 func testMismatchedManifestIdentityForcesRestart(){
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:checkpoint,releaseVersion:9,slug:"java-memory",checksum:"ab12",expectedBytes:100),.restart)
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:checkpoint,releaseVersion:8,slug:"java-memory",checksum:"different",expectedBytes:100),.restart)
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:checkpoint,releaseVersion:8,slug:"java-memory",checksum:"ab12",expectedBytes:101),.restart)
 }
 func testInvalidManifestIdentityIsRejected(){
  XCTAssertEqual(JIAOfflineDownloadResumePolicy.decide(checkpoint:nil,releaseVersion:0,slug:"java-memory",checksum:"ab12",expectedBytes:100),.reject)
 }
}