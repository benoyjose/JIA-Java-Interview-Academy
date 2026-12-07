import Foundation

public struct JIAReviewSignal:Sendable {
 public let id:String
 public let wrongAnswers:Int
 public let confidence:Int
 public let correctStreak:Int
 public let lastReviewedAt:Date?
 public init(id:String,wrongAnswers:Int,confidence:Int,correctStreak:Int,lastReviewedAt:Date?){
  self.id=id;self.wrongAnswers=wrongAnswers;self.confidence=confidence
  self.correctStreak=correctStreak;self.lastReviewedAt=lastReviewedAt
 }
}
public struct JIAReviewSlot:Sendable,Equatable {public let id:String;public let dueAt:Date;public let priority:Int}

public enum JIAReviewSchedulingPolicy {
 public static func due(_ signals:[JIAReviewSignal],now:Date,limit:Int=30)->[JIAReviewSlot] {
  guard (1...100).contains(limit) else{return []}
  let ordered=signals.filter{
   !$0.id.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty
    && $0.wrongAnswers>=0 && $0.correctStreak>=0 && (0...100).contains($0.confidence)
  }.compactMap{s in
   let days=s.wrongAnswers>0 || s.confidence<50 || s.correctStreak==0 ? 1:(s.confidence<75 || s.correctStreak==1 ? 2:min(30,4*(1+min(6,s.correctStreak-2))))
   guard let last=s.lastReviewedAt else{return nil}
   let due=last.addingTimeInterval(Double(days)*86400)
   guard due<=now else{return nil}
   return JIAReviewSlot(id:s.id,dueAt:due,priority:min(100,50+s.wrongAnswers*10+(100-s.confidence)/2))
  }.sorted{
   if $0.priority != $1.priority{return $0.priority>$1.priority}
   if $0.dueAt != $1.dueAt{return $0.dueAt<$1.dueAt}
   return $0.id<$1.id
  }
  var seen=Set<String>()
  return ordered.filter{seen.insert($0.id).inserted}.prefix(limit).map{$0}
 }
}