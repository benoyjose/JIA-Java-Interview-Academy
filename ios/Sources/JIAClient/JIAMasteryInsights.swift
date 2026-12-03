import Foundation
import SwiftUI

public struct JIAMasteryTopic: Codable, Sendable, Identifiable, Equatable {
 public let topicSlug:String
 public let topicName:String
 public let answers:Int
 public let correct:Int
 public let completedLessons:Int
 public let masteryScore:Int
 public let masteryBand:String
 public let reviewDue:Bool
 public var id:String { topicSlug }
 public var accuracy:Int { answers > 0 ? Int((100.0 * Double(correct) / Double(answers)).rounded()) : 0 }
 public var band:String {
  switch masteryBand {
  case "REVIEW_DUE": return "Review due"
  case "MASTERED": return "Mastered"
  case "PRACTICING": return "Practicing"
  case "DEVELOPING": return "Developing"
  default: return answers > 0 ? "Developing" : "Not assessed"
  }
 }

 public init(topicSlug:String, topicName:String, answers:Int, correct:Int, completedLessons:Int,
             masteryScore:Int? = nil, masteryBand:String? = nil, reviewDue:Bool = false) {
  self.topicSlug=topicSlug
  self.topicName=topicName
  self.answers=answers
  self.correct=correct
  self.completedLessons=completedLessons
  self.masteryScore=masteryScore ?? (answers > 0 ? Int((75.0 * Double(correct) / Double(answers)).rounded()) : 0)
  self.masteryBand=masteryBand ?? (answers > 0 ? (self.masteryScore >= 85 ? "MASTERED" : (self.masteryScore >= 60 ? "PRACTICING" : "DEVELOPING")) : "NOT_ASSESSED")
  self.reviewDue=reviewDue
 }
}
public struct JIAMasteryResponse: Codable, Sendable, Equatable {
 public let modelVersion:Int
 public let topics:[JIAMasteryTopic]
}
public struct JIAMasteryInsightsView: View {
 public let topics:[JIAMasteryTopic]
 public init(topics:[JIAMasteryTopic]) { self.topics=topics }
 public var body:some View {
  List {
   Section("Skill mastery") {
    Text("Based on submitted objective answers. Lesson views alone do not establish mastery.")
     .font(.footnote).foregroundStyle(.secondary)
    if topics.isEmpty { ContentUnavailableView("No mastery evidence yet",systemImage:"chart.bar",description:Text("Complete a quiz to begin.")) }
    ForEach(topics.sorted{$0.masteryScore < $1.masteryScore}) { topic in
     VStack(alignment:.leading,spacing:6) {
      HStack { Text(topic.topicName).font(.headline); Spacer(); Text(topic.band).font(.caption) }
      ProgressView(value:Double(topic.masteryScore),total:100)
      Text("\(topic.masteryScore)% mastery · \(topic.correct)/\(topic.answers) correct · \(topic.completedLessons) lessons")
       .font(.caption).foregroundStyle(.secondary)
      if topic.reviewDue { Label("Review recommended",systemImage:"calendar.badge.clock").font(.caption).foregroundStyle(.secondary) }
     }.padding(.vertical,4)
    }
   }
  }.navigationTitle("Mastery")
 }
}
