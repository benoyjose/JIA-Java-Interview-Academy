import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, it } from "vitest";
import type { AcademyAnalyticsSummary } from "../../api/analytics";
import { MasteryRiskPanel, masterySignalCounts } from "./MasteryRiskPanel";

describe("masterySignalCounts", () => {
  it("uses server-derived assessed, mastered and review-due learner-topic counts", () => {
    const summary = {
      masteryAssessedTopics: 12,
      masteredTopics: 4,
      reviewDueTopics: 3,
    } as AcademyAnalyticsSummary;
    expect(masterySignalCounts(summary)).toEqual({ assessed: 12, mastered: 4, reviewDue: 3 });
  });

  it("exposes each metric as a named and described accessible group", () => {
    const summary = {
      masteryAssessedTopics: 12, masteredTopics: 4, reviewDueTopics: 3, masteryModelVersion: 2,
    } as AcademyAnalyticsSummary;
    const html = renderToStaticMarkup(<MasteryRiskPanel summary={summary} />);
    expect(html).toContain('role="group" aria-labelledby="assessed-topics-label" aria-describedby="assessed-topics-help"');
    expect(html).toContain('id="mastered-topics-label"');
    expect(html).toContain('id="review-due-topics-help"');
  });
});