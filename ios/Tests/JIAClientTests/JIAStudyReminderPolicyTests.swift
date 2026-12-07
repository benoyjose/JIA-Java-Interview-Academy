import XCTest
@testable import JIAClient

final class JIAStudyReminderPolicyTests: XCTestCase {
    func testDisabledPolicyDoesNotSchedule() {
        var calendar = Calendar(identifier: .gregorian); calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        let preferences = JIAStudyReminderPreferences(enabled: false, hour: 8, minute: 0)
        XCTAssertNil(JIAStudyReminderPolicy.nextDate(preferences: preferences, now: Date(), calendar: calendar))
    }
    func testReminderInsideDaytimeQuietWindowMovesToQuietEnd() {
        var calendar = Calendar(identifier: .gregorian); calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        let now = calendar.date(from: DateComponents(year: 2026, month: 11, day: 25, hour: 16))!
        let prefs = JIAStudyReminderPreferences(enabled: true, hour: 19, minute: 0, quietStartMinute: 18 * 60, quietEndMinute: 20 * 60)
        let next = JIAStudyReminderPolicy.nextDate(preferences: prefs, now: now, calendar: calendar)!
        XCTAssertEqual(calendar.component(.day, from: next), 25)
        XCTAssertEqual(calendar.component(.hour, from: next), 20)
        XCTAssertEqual(calendar.component(.minute, from: next), 0)
    }
    func testReminderInsideOvernightQuietWindowMovesToNextMorningBoundary() {
        var calendar = Calendar(identifier: .gregorian); calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        let now = calendar.date(from: DateComponents(year: 2026, month: 11, day: 25, hour: 6))!
        let prefs = JIAStudyReminderPreferences(enabled: true, hour: 7, minute: 0, quietStartMinute: 22 * 60, quietEndMinute: 8 * 60)
        let next = JIAStudyReminderPolicy.nextDate(preferences: prefs, now: now, calendar: calendar)!
        XCTAssertEqual(calendar.component(.day, from: next), 25)
        XCTAssertEqual(calendar.component(.hour, from: next), 8)
    }
    func testPastReminderMovesToTomorrowInConfiguredCalendar() {
        var calendar = Calendar(identifier: .gregorian); calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        let now = calendar.date(from: DateComponents(year: 2026, month: 11, day: 24, hour: 9))!
        let prefs = JIAStudyReminderPreferences(enabled: true, hour: 8, minute: 0)
        let next = JIAStudyReminderPolicy.nextDate(preferences: prefs, now: now, calendar: calendar)!
        XCTAssertEqual(calendar.component(.day, from: next), 25)
        XCTAssertEqual(calendar.component(.hour, from: next), 8)
    }
    func testTomorrowIsResolvedByCalendarAcrossSpringForwardDay() {
        var calendar = Calendar(identifier: .gregorian)
        calendar.timeZone = TimeZone(identifier: "Europe/Berlin")!
        let now = calendar.date(from: DateComponents(year: 2026, month: 3, day: 28, hour: 23, minute: 30))!
        let preferences = JIAStudyReminderPreferences(enabled: true, hour: 8, minute: 0)
        let next = JIAStudyReminderPolicy.nextDate(preferences: preferences, now: now, calendar: calendar)!
        XCTAssertEqual(calendar.component(.year, from: next), 2026)
        XCTAssertEqual(calendar.component(.month, from: next), 3)
        XCTAssertEqual(calendar.component(.day, from: next), 29)
        XCTAssertEqual(calendar.component(.hour, from: next), 8)
    }

    func testInvalidClockComponentsNeverSchedule() {
        var calendar = Calendar(identifier: .gregorian); calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        let now = calendar.date(from: DateComponents(year: 2026, month: 11, day: 25, hour: 9))!
        XCTAssertNil(JIAStudyReminderPolicy.nextDate(preferences: JIAStudyReminderPreferences(enabled: true, hour: 24, minute: 0), now: now, calendar: calendar))
        XCTAssertNil(JIAStudyReminderPolicy.nextDate(preferences: JIAStudyReminderPreferences(enabled: true, hour: 8, minute: 60), now: now, calendar: calendar))
    }
    func testIncompleteOrInvalidQuietWindowNeverSchedules() {
        var calendar = Calendar(identifier: .gregorian); calendar.timeZone = TimeZone(identifier: "Asia/Kolkata")!
        let now = calendar.date(from: DateComponents(year: 2026, month: 11, day: 25, hour: 9))!
        let invalid = [
            JIAStudyReminderPreferences(enabled: true, hour: 8, minute: 0, quietStartMinute: 22 * 60),
            JIAStudyReminderPreferences(enabled: true, hour: 8, minute: 0, quietStartMinute: 8 * 60, quietEndMinute: 8 * 60),
            JIAStudyReminderPreferences(enabled: true, hour: 8, minute: 0, quietStartMinute: 1500, quietEndMinute: 8 * 60)
        ]
        invalid.forEach { XCTAssertNil(JIAStudyReminderPolicy.nextDate(preferences: $0, now: now, calendar: calendar)) }
    }
}