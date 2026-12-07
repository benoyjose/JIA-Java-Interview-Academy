package com.jia.academy.app.learning
import org.junit.Assert.assertEquals
import org.junit.Test
class OfflineDownloadResumePolicyTest {
 private val checkpoint=OfflineDownloadResumePolicy.Checkpoint(8,"java-memory","ab12",40,100)
 @Test fun resumesOnlyMatchingPartialReleaseItem(){
  assertEquals(OfflineDownloadResumePolicy.Decision.RESUME_PARTIAL,OfflineDownloadResumePolicy.decide(checkpoint,8,"java-memory","AB12",100))
 }
 @Test fun reusesCompleteAndRestartsEmptyCheckpoint(){
  assertEquals(OfflineDownloadResumePolicy.Decision.REUSE_COMPLETE,OfflineDownloadResumePolicy.decide(checkpoint.copy(downloadedBytes=100),8,"java-memory","ab12",100))
  assertEquals(OfflineDownloadResumePolicy.Decision.RESTART,OfflineDownloadResumePolicy.decide(checkpoint.copy(downloadedBytes=0),8,"java-memory","ab12",100))
 }
 @Test fun mismatchedManifestIdentityForcesRestart(){
  assertEquals(OfflineDownloadResumePolicy.Decision.RESTART,OfflineDownloadResumePolicy.decide(checkpoint,9,"java-memory","ab12",100))
  assertEquals(OfflineDownloadResumePolicy.Decision.RESTART,OfflineDownloadResumePolicy.decide(checkpoint,8,"java-memory","different",100))
  assertEquals(OfflineDownloadResumePolicy.Decision.RESTART,OfflineDownloadResumePolicy.decide(checkpoint,8,"java-memory","ab12",101))
 }
 @Test fun invalidManifestIdentityIsRejected(){
  assertEquals(OfflineDownloadResumePolicy.Decision.REJECT,OfflineDownloadResumePolicy.decide(null,0,"java-memory","ab12",100))
 }
}