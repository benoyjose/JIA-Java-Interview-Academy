import Foundation
public struct JIAMasteryEvidence:Sendable {public let slug:String;public let attempts:Int;public let correct:Int;public let confidence:Int;public let lastActivity:Date?;public init(slug:String,attempts:Int,correct:Int,confidence:Int,lastActivity:Date?){self.slug=slug;self.attempts=attempts;self.correct=correct;self.confidence=confidence;self.lastActivity=lastActivity}}
public struct JIAMasteryRisk:Sendable,Equatable {public let slug:String;public let masteryPercent:Int;public let risk:String;public let stale:Bool}
public enum JIAMasteryRiskPolicy {
 public static func assess(_ rows:[JIAMasteryEvidence],now:Date,staleAfterDays:Int=14)->[JIAMasteryRisk] {
  guard staleAfterDays>0 else{return []}
  return rows.filter{$0.attempts>=0 && $0.correct>=0 && $0.correct<=$0.attempts && !$0.slug.isEmpty}.map{e in
   let accuracy=e.attempts==0 ? 0:Double(e.correct)/Double(e.attempts)*100;let confidence=Double(min(100,max(0,e.confidence)));let score=e.attempts==0 ? 0:Int((accuracy*0.7+confidence*0.3).rounded());let stale=e.lastActivity.map{now.timeIntervalSince($0)>Double(staleAfterDays)*86400} ?? true
   return .init(slug:e.slug,masteryPercent:score,risk:score<40 ? "CRITICAL":(score<65 ? "WATCH":"HEALTHY"),stale:stale)
  }.sorted{let rank:[String:Int]=["CRITICAL":0,"WATCH":1,"HEALTHY":2];if rank[$0.risk] != rank[$1.risk]{return rank[$0.risk,default:3]<rank[$1.risk,default:3]};if $0.masteryPercent != $1.masteryPercent{return $0.masteryPercent<$1.masteryPercent};return $0.slug<$1.slug}
 }
}