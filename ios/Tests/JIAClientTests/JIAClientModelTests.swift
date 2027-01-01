import XCTest
@testable import JIAClient

final class JIAClientModelTests: XCTestCase {

    func testRegisteredIOSIdentityAddsAllThreeRegistryHeaders() throws {
        let identity = try XCTUnwrap(JIAAcademyAppIdentity(
            appCode: "JIA_IOS",
            applicationId: "com.example.jia"
        ))
        var request = URLRequest(url: URL(string: "https://api.example.test")!)
        identity.apply(to: &request)

        XCTAssertEqual(request.value(forHTTPHeaderField: "X-Academy-App"), "JIA_IOS")
        XCTAssertEqual(request.value(forHTTPHeaderField: "X-Academy-Platform"), "IOS")
        XCTAssertEqual(request.value(forHTTPHeaderField: "X-Academy-Application-Id"), "com.example.jia")
        XCTAssertNil(request.value(forHTTPHeaderField: "X-Academy-Id"))
    }

    func testAPIClientAppliesRegisteredAcademyIdentityToEveryRequest() throws {
        let identity = try XCTUnwrap(JIAAcademyAppIdentity(
            appCode: "JIA_IOS",
            applicationId: "com.example.jia"
        ))
        let client = JIAAPIClient(
            baseURL: URL(string: "https://api.example.test")!,
            appIdentity: identity
        )
        let request = try client.makeRequest(
            "/api/v1/me/progress-events/batch",
            token: "access-token",
            method: "POST",
            body: Data("{}".utf8)
        )

        XCTAssertEqual(request.value(forHTTPHeaderField: "X-Academy-App"), "JIA_IOS")
        XCTAssertEqual(request.value(forHTTPHeaderField: "X-Academy-Platform"), "IOS")
        XCTAssertEqual(request.value(forHTTPHeaderField: "X-Academy-Application-Id"), "com.example.jia")
        XCTAssertEqual(request.httpMethod, "POST")
    }

    func testAPIClientDoesNotInventAcademyIdentityWhenBundleIsUnregistered() throws {
        let client = JIAAPIClient(
            baseURL: URL(string: "https://api.example.test")!,
            appIdentity: nil
        )
        let request = try client.makeRequest("/api/v1/technologies")
        XCTAssertNil(request.value(forHTTPHeaderField: "X-Academy-App"))
        XCTAssertNil(request.value(forHTTPHeaderField: "X-Academy-Platform"))
        XCTAssertNil(request.value(forHTTPHeaderField: "X-Academy-Application-Id"))
    }

    func testInvalidIOSRegistryIdentityIsNotConstructed() {
        XCTAssertNil(JIAAcademyAppIdentity(appCode: "../tenant", applicationId: "com.example.jia"))
        XCTAssertNil(JIAAcademyAppIdentity(appCode: "JIA_IOS", applicationId: ""))
        XCTAssertNil(JIAAcademyAppIdentity(appCode: "JIA_IOS", applicationId: String(repeating: "x", count: 256)))
    }



    func testAuthTokenResponseDecodesSharedBackendIdentity() throws {
        let json = """
        {
          "accessToken":"short-lived-access",
          "refreshToken":"rotating-refresh",
          "tokenType":"Bearer",
          "expiresAt":"2026-11-22T14:00:00Z",
          "user":{
            "id":"60000000-0000-0000-0000-000000000001",
            "name":"JIA Learner",
            "email":"learner@example.test",
            "roles":["LEARNER"]
          }
        }
        """.data(using: .utf8)!
        let token = try JSONDecoder().decode(JIATokenResponse.self, from: json)
        XCTAssertEqual(token.tokenType, "Bearer")
        XCTAssertEqual(token.refreshToken, "rotating-refresh")
        XCTAssertEqual(token.user.email, "learner@example.test")
        XCTAssertEqual(token.user.roles, ["LEARNER"])
    }


    func testQuizQuestionAndSelfReviewResultDecodeSharedAssessmentContract() throws {
        let questionJSON = """
        {
          "position":1,
          "questionType":"CODING",
          "prompt":{"text":"Implement a safe retry","code":{"language":"java","source":"return retry();"}},
          "options":[],
          "hint":"Consider idempotency"
        }
        """.data(using: .utf8)!
        let question = try JSONDecoder().decode(JIAQuizQuestion.self, from: questionJSON)
        XCTAssertTrue(question.requiresTextResponse)
        XCTAssertEqual(question.prompt.code?.language, "java")

        let resultJSON = """
        {
          "attemptId":"70000000-0000-0000-0000-000000000001",
          "questionCount":1,
          "correctCount":0,
          "gradedQuestionCount":0,
          "selfReviewQuestionCount":1,
          "scorePercent":0,
          "timedOut":false,
          "answers":[{"position":1,"isCorrect":null,"requiresSelfReview":true,"explanation":"Review against rubric"}]
        }
        """.data(using: .utf8)!
        let result = try JSONDecoder().decode(JIAQuizResultResponse.self, from: resultJSON)
        XCTAssertEqual(result.selfReviewQuestionCount, 1)
        XCTAssertNil(result.answers.first?.isCorrect)
        XCTAssertTrue(result.answers.first?.requiresSelfReview == true)
    }

    func testQuizHistoryMapsBackendIdField() throws {
        let json = """
        {"id":"70000000-0000-0000-0000-000000000002","difficulty":"EXPERT","mode":"TIMED_MOCK","questionCount":20,"correctCount":15,"scorePercent":75.0,"status":"SUBMITTED"}
        """.data(using: .utf8)!
        let history = try JSONDecoder().decode(JIAQuizHistoryItem.self, from: json)
        XCTAssertEqual(history.mode, .timedMock)
        XCTAssertEqual(history.questionCount, 20)
    }


    func testResumableAttemptDecodesSavedSingleAndMultiSelectResponses() throws {
        let json = """
        {
          "attemptId":"70000000-0000-0000-0000-000000000003",
          "difficulty":"PROFESSIONAL",
          "mode":"PRACTICE",
          "questionCount":2,
          "deadlineAt":null,
          "durationLimitSeconds":null,
          "questions":[],
          "savedAnswers":[
            {"position":1,"response":{"value":"A"},"timeSpentMs":900},
            {"position":2,"response":{"values":["B","C"]},"timeSpentMs":1200}
          ]
        }
        """.data(using: .utf8)!
        let attempt = try JSONDecoder().decode(JIAQuizAttemptResponse.self, from: json)
        XCTAssertEqual(attempt.savedAnswers?.first?.response.value, "A")
        XCTAssertEqual(attempt.savedAnswers?.last?.response.values, ["B", "C"])
        XCTAssertEqual(attempt.savedAnswers?.last?.timeSpentMs, 1200)
    }


    func testLessonProgressDecodesNumericAndStringLastPosition() throws {
        let json = """
        {
          "lessonSlug":"streams",
          "contentRevision":4,
          "status":"IN_PROGRESS",
          "progressPercent":65.0,
          "lastPosition":{"blockIndex":7,"codeAnchor":"parallel-reduction"},
          "updatedAt":"2026-11-22T13:00:00Z"
        }
        """.data(using: .utf8)!
        let progress = try JSONDecoder().decode(JIALessonProgress.self, from: json)
        XCTAssertEqual(progress.contentRevision, 4)
        XCTAssertEqual(progress.progressPercent, 65.0)
        XCTAssertEqual(progress.lastPosition?["blockIndex"], .number(7))
        XCTAssertEqual(progress.lastPosition?["codeAnchor"], .string("parallel-reduction"))
    }

    func testTechnologyDecodesSharedCatalogueContract() throws {
        let json = """
        {"id":"10000000-0000-0000-0000-000000000001","slug":"core-java","name":"Core Java","description":"Java fundamentals","sortOrder":1}
        """.data(using: .utf8)!
        let technology = try JSONDecoder().decode(JIATechnology.self, from: json)
        XCTAssertEqual(technology.slug, "core-java")
        XCTAssertEqual(technology.sortOrder, 1)
    }
    func testTechnologyAllowsOmittedAndNullOptionalDescription() throws {
        let omitted = """
        {"id":"10000000-0000-0000-0000-000000000001","slug":"core-java","name":"Core Java","sortOrder":1}
        """.data(using: .utf8)!
        let nullValue = """
        {"id":"10000000-0000-0000-0000-000000000001","slug":"core-java","name":"Core Java","description":null,"sortOrder":1}
        """.data(using: .utf8)!
        XCTAssertNil(try JSONDecoder().decode(JIATechnology.self, from: omitted).description)
        XCTAssertNil(try JSONDecoder().decode(JIATechnology.self, from: nullValue).description)
    }
    func testTechnologyRejectsMissingRequiredSortOrder() {
        let malformed = """
        {"id":"10000000-0000-0000-0000-000000000001","slug":"core-java","name":"Core Java"}
        """.data(using: .utf8)!
        XCTAssertThrowsError(try JSONDecoder().decode(JIATechnology.self, from: malformed))
    }
    func testAPIErrorPreservesHTTPStatus() {
        XCTAssertEqual(JIAAPIError.httpStatus(401), JIAAPIError.httpStatus(401))
    }
    func testLessonSummaryDecodesMissingOptionalSummary() throws {
        let json = """
        {"id":"10000000-0000-0000-0000-000000000002","slug":"streams","title":"Streams","difficulty":"BEGINNER","contentRevision":1}
        """.data(using: .utf8)!
        let lesson = try JSONDecoder().decode(JIALessonSummary.self, from: json)
        XCTAssertNil(lesson.summary)
        XCTAssertEqual(lesson.contentRevision, 1)
    }
    func testStructuredLessonDecodesKnownBlocksAndRetainsUnknownTypes() throws {
        let json = """
        {"schemaVersion":1,"blocks":[
          {"type":"interview_answer","title":"Short answer","text":"Use streams"},
          {"type":"code","language":"java","code":"items.stream()"},
          {"type":"future_widget","payload":{"x":1}}
        ]}
        """.data(using: .utf8)!
        let content = try JSONDecoder().decode(JIALessonContent.self, from: json)
        XCTAssertEqual(content.schemaVersion, 1)
        XCTAssertEqual(content.blocks.count, 3)
        XCTAssertEqual(content.blocks[0].text, "Use streams")
        XCTAssertEqual(content.blocks[1].language, "java")
        XCTAssertFalse(content.blocks[2].isSupported)
    }

    func testStructuredLessonAcceptsSchemaVersion2AndRejectsUnsupported() throws {
        let v2 = #"{"schemaVersion":2,"editorialChecklist":{"checks":{}},"blocks":[]}"#.data(using: .utf8)!
        XCTAssertEqual(try JSONDecoder().decode(JIALessonContent.self, from: v2).schemaVersion, 2)
        let v3 = #"{"schemaVersion":3,"blocks":[]}"#.data(using: .utf8)!
        XCTAssertThrowsError(try JSONDecoder().decode(JIALessonContent.self, from: v3))
    }

    func testStructuredLessonRejectsMissingRequiredFieldsAndMalformedBlocks() {
        let missingVersion = #"{"blocks":[]}"#.data(using: .utf8)!
        let missingType = #"{"schemaVersion":1,"blocks":[{"title":"missing type"}]}"#.data(using: .utf8)!
        XCTAssertThrowsError(try JSONDecoder().decode(JIALessonContent.self, from: missingVersion))
        XCTAssertThrowsError(try JSONDecoder().decode(JIALessonContent.self, from: missingType))
    }

    func testCategoryAndLessonListModelsDecodeCatalogueResponses() throws {
        let categoryJSON = """
        {"id":"20000000-0000-0000-0000-000000000001","slug":"streams","name":"Streams"}
        """.data(using: .utf8)!
        let category = try JSONDecoder().decode(JIACategory.self, from: categoryJSON)
        XCTAssertEqual(category.slug, "streams")
        XCTAssertNil(category.technologySlug)

        let lessonJSON = """
        {"id":"30000000-0000-0000-0000-000000000001","slug":"stream-map","title":"Stream map","difficulty":"BEGINNER","contentRevision":1}
        """.data(using: .utf8)!
        XCTAssertEqual(try JSONDecoder().decode(JIALessonSummary.self, from: lessonJSON).slug, "stream-map")
    }
}
