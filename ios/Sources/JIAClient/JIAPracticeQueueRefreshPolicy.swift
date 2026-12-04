import Foundation
public struct JIAQueueRefreshState:Sendable {public let lastSuccess:Date?;public let pendingEvents:Int;public let consecutiveFailures:Int;public init(lastSuccess:Date?,pendingEvents:Int,consecutiveFailures:Int){self.lastSuccess=lastSuccess;self.pendingEvents=pendingEvents;self.consecutiveFailures=consecutiveFailures}}
public struct JIAQueueRefreshDecision:Sendable,Equatable {public let shouldSync:Bool;public let delaySeconds:TimeInterval;public let reason:String}
public enum JIAPracticeQueueRefreshPolicy {
 public static func decide(_ state:JIAQueueRefreshState,now:Date)->JIAQueueRefreshDecision {
  guard state.pendingEvents>0 else{return .init(shouldSync:false,delaySeconds:0,reason:"EMPTY")}
  guard let last=state.lastSuccess else{return .init(shouldSync:true,delaySeconds:0,reason:"NEVER_SYNCED")}
  let exponent=min(8,max(0,state.consecutiveFailures));let delay=min(3600.0,15.0*pow(2.0,Double(exponent)));let remaining=last.addingTimeInterval(delay).timeIntervalSince(now)
  return .init(shouldSync:remaining<=0,delaySeconds:max(0,remaining),reason:remaining>0 ? "BACKOFF":"RETRY_DUE")
 }
}