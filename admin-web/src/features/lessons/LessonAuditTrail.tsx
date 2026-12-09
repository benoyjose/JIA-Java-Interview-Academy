import { useEffect, useState } from "react";
import { api } from "../../api/client";
import type { LessonAuditEvent, PageResult } from "../../api/types";

const PAGE_SIZE = 10;
const emptyPage: PageResult<LessonAuditEvent> = {
  items: [], page: 0, size: PAGE_SIZE, totalItems: 0, totalPages: 0,
};

export function formatAuditMetadata(raw: string): string {
  try {
    const value: unknown = JSON.parse(raw);
    if (!value || typeof value !== "object" || Array.isArray(value)) return raw;
    return JSON.stringify(value, null, 2);
  } catch {
    return raw;
  }
}

export function LessonAuditTrail({ lessonId }: { lessonId: string }) {
  const [result, setResult] = useState(emptyPage);
  const [page, setPage] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    const controller = new AbortController();
    setLoading(true);
    api.lessonAuditTrail(lessonId, { page, size: PAGE_SIZE }, controller.signal)
      .then(data => { setResult(data); setError(""); })
      .catch(reason => {
        if (!controller.signal.aborted) {
          setError(reason instanceof Error ? reason.message : "Could not load the lesson audit trail.");
        }
      })
      .finally(() => { if (!controller.signal.aborted) setLoading(false); });
    return () => controller.abort();
  }, [lessonId, page]);

  return <section className="revision-history" aria-labelledby="lesson-audit-title">
    <div className="panel-heading">
      <div><h3 id="lesson-audit-title">Immutable audit trail</h3>
        <span className="muted small-copy">Server-recorded lesson actions · {result.totalItems} event(s)</span></div>
    </div>
    {error && <p className="form-error" role="alert">{error}</p>}
    {loading ? <p className="muted small-copy" role="status">Loading audit events…</p> :
      result.items.length === 0 ? <p className="muted small-copy">No audit events recorded for this lesson.</p> :
      <ol className="revision-list audit-event-list">
        {result.items.map(event => <li key={event.eventId}>
          <div>
            <strong>{event.action.replaceAll("_", " ")}</strong>
            <small>{new Date(event.occurredAt).toLocaleString()} · {event.actorName || "System"}</small>
            <small>Event {event.eventId} · {event.entityType} {event.entityId}</small>
            <details><summary>Event metadata</summary><pre>{formatAuditMetadata(event.metadataJson)}</pre></details>
          </div>
        </li>)}
      </ol>}
    {result.totalPages > 1 && <div className="page-controls">
      <button type="button" className="button button-secondary" disabled={loading || page === 0}
        onClick={() => setPage(value => Math.max(0, value - 1))}>Previous events</button>
      <span>Page {page + 1} of {result.totalPages}</span>
      <button type="button" className="button button-secondary" disabled={loading || page + 1 >= result.totalPages}
        onClick={() => setPage(value => Math.min(result.totalPages - 1, value + 1))}>Next events</button>
    </div>}
  </section>;
}
