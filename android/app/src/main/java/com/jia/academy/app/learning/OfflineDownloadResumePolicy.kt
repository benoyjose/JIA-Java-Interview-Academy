package com.jia.academy.app.learning
/** Resume only when a checkpoint belongs to the exact immutable release item. */
internal object OfflineDownloadResumePolicy {
 data class Checkpoint(val releaseVersion:Long,val slug:String,val expectedChecksum:String,val downloadedBytes:Long,val totalBytes:Long)
 enum class Decision { REUSE_COMPLETE, RESUME_PARTIAL, RESTART, REJECT }
 fun decide(checkpoint:Checkpoint?,releaseVersion:Long,slug:String,checksum:String,expectedBytes:Long):Decision {
  if(releaseVersion<=0||slug.isBlank()||!checksum.matches(Regex("(?i)[a-f0-9]{64}"))||expectedBytes<=0)return Decision.REJECT
  if(checkpoint==null)return Decision.RESTART
  if(checkpoint.releaseVersion!=releaseVersion||checkpoint.slug!=slug||!checkpoint.expectedChecksum.equals(checksum,true)||checkpoint.totalBytes!=expectedBytes||checkpoint.downloadedBytes<0||checkpoint.downloadedBytes>expectedBytes)return Decision.RESTART
  return if(checkpoint.downloadedBytes==expectedBytes)Decision.REUSE_COMPLETE else if(checkpoint.downloadedBytes>0)Decision.RESUME_PARTIAL else Decision.RESTART
 }
}