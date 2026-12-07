import type { AcademyAnalyticsSummary } from "../../api/analytics";

type Props = { summary: AcademyAnalyticsSummary };
export function masterySignalCounts(summary: AcademyAnalyticsSummary) {
  return {
    assessed: summary.masteryAssessedTopics,
    mastered: summary.masteredTopics,
    reviewDue: summary.reviewDueTopics,
  };
}
export function MasteryRiskPanel({ summary }: Props) {
  const counts = masterySignalCounts(summary);
  return <section className="panel mastery-risk-panel" aria-labelledby="mastery-risk-title">
    <div className="panel-heading"><div><h2 id="mastery-risk-title">Learner mastery</h2>
      <p className="muted small-copy">Server-derived learner-topic counts using mastery model v{summary.masteryModelVersion}.</p></div></div>
    <div className="stat-grid">
      <div className="stat-card" role="group" aria-labelledby="assessed-topics-label" aria-describedby="assessed-topics-help">
        <span id="assessed-topics-label">Assessed topics</span><strong>{counts.assessed.toLocaleString()}</strong>
        <small id="assessed-topics-help">Learner-topic pairs with objective evidence</small>
      </div>
      <div className="stat-card" role="group" aria-labelledby="mastered-topics-label" aria-describedby="mastered-topics-help">
        <span id="mastered-topics-label">Mastered</span><strong>{counts.mastered.toLocaleString()}</strong>
        <small id="mastered-topics-help">Currently in MASTERED band</small>
      </div>
      <div className="stat-card" role="group" aria-labelledby="review-due-topics-label" aria-describedby="review-due-topics-help">
        <span id="review-due-topics-label">Review due</span><strong>{counts.reviewDue.toLocaleString()}</strong>
        <small id="review-due-topics-help">Evidence due for reinforcement</small>
      </div>
    </div>
    {counts.assessed === 0 && <p className="muted">No objective assessment evidence is available yet. Lesson views and completion alone do not establish mastery.</p>}
  </section>;
}