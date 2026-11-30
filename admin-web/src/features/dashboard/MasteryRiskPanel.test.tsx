import { describe, expect, it } from "vitest";
import type { AcademyAnalyticsSummary } from "../../api/analytics";
import { masterySignalCounts } from "./MasteryRiskPanel";

describe("masterySignalCounts", () => {
  it("uses server-derived assessed, mastered and review-due learner-topic counts", () => {
    const summary = {
      masteryAssessedTopics: 12,
      masteredTopics: 4,
      reviewDueTopics: 3,
    } as AcademyAnalyticsSummary;
    expect(masterySignalCounts(summary)).toEqual({
      assessed: 12,
      mastered: 4,
      reviewDue: 3,
    });
  });
});
