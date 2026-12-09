package com.jia.academy.app.learning
import org.junit.Assert.assertEquals
import org.junit.Test
class OfflineDownloadResumePolicyTest {
 private val checkpoint=OfflineDownloadResumePolicy.Checkpoint(8,"java-memory","aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",40,100)
 @Test fun resumesOnlyMatchingPartialReleaseItem(){
  assertEquals(OfflineDownloadResumePolicy.Decision.RESUME_PARTIAL,OfflineDownloadResumePolicy.decide(checkpoint,8,"java-memory","AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",100))
 }
 @Test fun reusesCompleteAndRestartsEmptyCheckpoint(){
  assertEquals(OfflineDownloadResumePolicy.Decision.REUSE_COMPLETE,OfflineDownloadResumePolicy.decide(checkpoint.copy(downloadedBytes=100),8,"java-memory","aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",100))
  assertEquals(OfflineDownloadResumePolicy.Decision.RESTART,OfflineDownloadResumePolicy.decide(checkpoint.copy(downloadedBytes=0),8,"java-memory","aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",100))
 }
 @Test fun mismatchedManifestIdentityForcesRestart(){
  assertEquals(OfflineDownloadResumePolicy.Decision.RESTART,OfflineDownloadResumePolicy.decide(checkpoint,9,"java-memory","aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",100))
  assertEquals(OfflineDownloadResumePolicy.Decision.RESTART,OfflineDownloadResumePolicy.decide(checkpoint,8,"java-memory","bbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbbb",100))
  assertEquals(OfflineDownloadResumePolicy.Decision.RESTART,OfflineDownloadResumePolicy.decide(checkpoint,8,"java-memory","aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",101))
 }
 @Test fun malformedChecksumIsRejectedBeforeResume(){
  assertEquals(OfflineDownloadResumePolicy.Decision.REJECT,OfflineDownloadResumePolicy.decide(checkpoint,8,"java-memory","ab12",100))
  assertEquals(OfflineDownloadResumePolicy.Decision.REJECT,OfflineDownloadResumePolicy.decide(checkpoint,8,"java-memory","g".repeat(64),100))
 }
 @Test fun invalidManifestIdentityIsRejected(){
  assertEquals(OfflineDownloadResumePolicy.Decision.REJECT,OfflineDownloadResumePolicy.decide(null,0,"java-memory","aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",100))
 }
}