import Foundation
/// Retry classification and bounded backoff for durable learner progress uploads.
public enum JIAProgressSyncRetryPolicy {
 public static let maximumAttempts=8
 public static let baseDelay:TimeInterval=2
 public static let maximumDelay:TimeInterval=15*60
 public static func isRetryable(statusCode:Int)->Bool {
  statusCode==408 || statusCode==425 || statusCode==429 || (500...599).contains(statusCode)
 }
 public static func shouldRetry(attempt:Int,statusCode:Int)->Bool {
  (1..<maximumAttempts).contains(attempt) && isRetryable(statusCode:statusCode)
 }
 public static func delay(attempt:Int,jitterFraction:Double=0)->TimeInterval? {
  guard attempt>=1,jitterFraction.isFinite,(0...1).contains(jitterFraction) else{return nil}
  let exponent=min(attempt-1,20)
  return min(maximumDelay,baseDelay*pow(2,Double(exponent))*(1+jitterFraction))
 }
}