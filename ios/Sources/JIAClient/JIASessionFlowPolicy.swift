import Foundation
public enum JIASessionStage:String,Sendable {case review,learn,practice,reflect,complete}
public struct JIASessionProgress:Sendable {public let stage:JIASessionStage;public let completedQuestions:Int;public let targetQuestions:Int;public let reflectionSaved:Bool;public init(stage:JIASessionStage,completedQuestions:Int,targetQuestions:Int,reflectionSaved:Bool){self.stage=stage;self.completedQuestions=completedQuestions;self.targetQuestions=targetQuestions;self.reflectionSaved=reflectionSaved}}
public enum JIASessionFlowPolicy {
 public static func next(_ p:JIASessionProgress)->JIASessionStage {guard p.completedQuestions>=0 && p.targetQuestions>0 else{return p.stage};switch p.stage{case .review:return .learn;case .learn:return .practice;case .practice:return p.completedQuestions>=p.targetQuestions ? .reflect:.practice;case .reflect:return p.reflectionSaved ? .complete:.reflect;case .complete:return .complete}}
 public static func canExit(_ p:JIASessionProgress)->Bool {p.stage == .complete}
}