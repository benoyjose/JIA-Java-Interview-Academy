import Foundation
public struct JIAAttemptJournalEntry: Sendable, Equatable, Identifiable {
 public let eventID:String; public let learnerID:String; public let questionID:String; public let occurredAt:Date; public let answer:String; public let isCorrect:Bool
 public var id:String { eventID }
 public init(eventID:String,learnerID:String,questionID:String,occurredAt:Date,answer:String,isCorrect:Bool){self.eventID=eventID;self.learnerID=learnerID;self.questionID=questionID;self.occurredAt=occurredAt;self.answer=answer;self.isCorrect=isCorrect}
}
public struct JIAAttemptJournalMerge: Sendable {
 public let accepted:[JIAAttemptJournalEntry]; public let duplicates:[String]; public let rejected:[String]
 public static func merge(local:[JIAAttemptJournalEntry],remote:[JIAAttemptJournalEntry],learnerID:String)->JIAAttemptJournalMerge {
  guard !learnerID.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty else{return .init(accepted:[],duplicates:[],rejected:(local+remote).map(\.eventID))}
  var seen=Set<String>(),accepted=[JIAAttemptJournalEntry](),duplicates=[String](),rejected=[String]()
  for e in (local+remote).sorted(by:{$0.occurredAt<$1.occurredAt}) {
   if e.learnerID != learnerID || e.eventID.isEmpty || e.questionID.isEmpty { rejected.append(e.eventID) }
   else if !seen.insert(e.eventID).inserted { duplicates.append(e.eventID) }
   else { accepted.append(e) }
  }
  return .init(accepted:accepted,duplicates:duplicates,rejected:rejected)
 }
}