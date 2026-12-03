import XCTest
@testable import JIAClient

final class JIARequestGenerationTests: XCTestCase {
    func testStartingANewRequestInvalidatesThePreviousToken() {
        var gate = JIARequestGeneration()
        let first = gate.begin()
        let second = gate.begin()

        XCTAssertFalse(gate.isCurrent(first))
        XCTAssertTrue(gate.isCurrent(second))
    }

    func testInvalidatingRequestsRejectsOutstandingToken() {
        var gate = JIARequestGeneration()
        let token = gate.begin()

        gate.invalidate()

        XCTAssertFalse(gate.isCurrent(token))
    }

    func testNewRequestAfterViewInvalidationBecomesCurrent() {
        var gate = JIARequestGeneration()
        let abandoned = gate.begin()
        gate.invalidate()
        let reopened = gate.begin()

        XCTAssertFalse(gate.isCurrent(abandoned))
        XCTAssertTrue(gate.isCurrent(reopened))
    }

    func testGenerationCanBeUsedAcrossSuccessfulRefreshes() {
        var gate = JIARequestGeneration()
        let first = gate.begin()
        XCTAssertTrue(gate.isCurrent(first))

        let refresh = gate.begin()
        XCTAssertFalse(gate.isCurrent(first))
        XCTAssertTrue(gate.isCurrent(refresh))
    }
}
