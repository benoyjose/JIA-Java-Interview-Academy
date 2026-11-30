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
      <article className="stat-card"><span>Assessed topics</span><strong>{counts.assessed.toLocaleString()}</strong><small>Learner-topic pairs with objective evidence</small></article>
      <article className="stat-card"><span>Mastered</span><strong>{counts.mastered.toLocaleString()}</strong><small>Currently in MASTERED band</small></article>
      <article className="stat-card"><span>Review due</span><strong>{counts.reviewDue.toLocaleString()}</strong><small>Evidence due for reinforcement</small></article>
    </div>
    {counts.assessed === 0 && <p className="muted">No objective assessment evidence is available yet. Lesson views and completion alone do not establish mastery.</p>}
  </section>;
}
