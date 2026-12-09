import Foundation
/// Resume only when a persisted partial download matches the immutable manifest item.
public enum JIAOfflineDownloadResumePolicy {
 public struct Checkpoint:Equatable,Sendable {
  public let releaseVersion:Int
  public let slug:String
  public let expectedChecksum:String
  public let downloadedBytes:Int64
  public let totalBytes:Int64
  public init(releaseVersion:Int,slug:String,expectedChecksum:String,downloadedBytes:Int64,totalBytes:Int64){
   self.releaseVersion=releaseVersion;self.slug=slug;self.expectedChecksum=expectedChecksum
   self.downloadedBytes=downloadedBytes;self.totalBytes=totalBytes
  }
 }
 public enum Decision:Equatable,Sendable { case reuseComplete,resumePartial,restart,reject }
 public static func decide(checkpoint:Checkpoint?,releaseVersion:Int,slug:String,checksum:String,expectedBytes:Int64)->Decision {
  guard releaseVersion>0,!slug.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty,checksum.range(of:"^[0-9a-fA-F]{64}$",options:.regularExpression) != nil,expectedBytes>0 else{return .reject}
  guard let checkpoint else{return .restart}
  guard checkpoint.releaseVersion==releaseVersion,checkpoint.slug==slug,
   checkpoint.expectedChecksum.caseInsensitiveCompare(checksum) == .orderedSame,
   checkpoint.totalBytes==expectedBytes,checkpoint.downloadedBytes>=0,checkpoint.downloadedBytes<=expectedBytes else{return .restart}
  if checkpoint.downloadedBytes==expectedBytes{return .reuseComplete}
  return checkpoint.downloadedBytes>0 ? .resumePartial : .restart
 }
}