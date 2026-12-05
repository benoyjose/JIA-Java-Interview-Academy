import XCTest
@testable import JIAClient
final class JIASessionFlowPolicyTests:XCTestCase {
 func testPracticeWaitsForTarget(){XCTAssertEqual(JIASessionFlowPolicy.next(.init(stage:.practice,completedQuestions:2,targetQuestions:5,reflectionSaved:false)),.practice)}
 func testReflectionMustBePersisted(){XCTAssertEqual(JIASessionFlowPolicy.next(.init(stage:.reflect,completedQuestions:5,targetQuestions:5,reflectionSaved:false)),.reflect);XCTAssertEqual(JIASessionFlowPolicy.next(.init(stage:.reflect,completedQuestions:5,targetQuestions:5,reflectionSaved:true)),.complete)}
 func testOnlyCompleteSessionCanExit(){XCTAssertFalse(JIASessionFlowPolicy.canExit(.init(stage:.practice,completedQuestions:5,targetQuestions:5,reflectionSaved:false)))}
}