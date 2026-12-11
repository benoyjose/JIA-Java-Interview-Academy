import { useMemo, useState } from "react";
import "./lesson-content-workbench.css";
import { evaluateEditorialReadiness } from "./editorialReadiness";

export type LessonBlockRecord = Record<string, unknown> & { type: string; title?: string };

export const editorialChecklistLabels = {
  learningObjectives: "Learning objectives are measurable",
  speakableAnswer: "Concise, speakable interview answer is present",
  deepExplanation: "Deep explanation is complete",
  codeVersionVerified: "Code and technology versions are verified",
  tradeoffs: "Trade-offs are explained",
  pitfalls: "Pitfalls and failure modes are covered",
  practice: "Practice or assessment is included",
  referencesReviewed: "References and attribution are reviewed",
} as const;

export type EditorialChecklistKey = keyof typeof editorialChecklistLabels;

const emptyEditorialChecks = (): Record<EditorialChecklistKey, boolean> => ({
  learningObjectives: false,
  speakableAnswer: false,
  deepExplanation: false,
  codeVersionVerified: false,
  tradeoffs: false,
  pitfalls: false,
  practice: false,
  referencesReviewed: false,
});

const templates: Record<string, LessonBlockRecord> = {
  markdown: { type: "markdown", editorialRole: "explanation", title: "Explanation", body: "" },
  objectives: { type: "markdown", editorialRole: "objectives", title: "Learning objectives", body: "" },
  exercise: { type: "markdown", editorialRole: "practice", title: "Hands-on exercise", body: "" },
  callout: { type: "callout", title: "Key point", body: "" },
  code: { type: "code", title: "Example", language: "java", source: "" },
  list: { type: "list", title: "Checklist", items: [""] },
  interviewAnswer: { type: "interviewAnswer", title: "Interview answer", body: [""], expandedExplanation: "" },
  diagram: { type: "diagram", title: "Architecture", source: "" },
  resourceLink: { type: "resourceLink", title: "Further reading", url: "https://", label: "", sourceTitle: "", authorPublisher: "", accessedAt: "", licenseNotes: "" },
};

export function parseLessonBlocks(raw: string): LessonBlockRecord[] {
  const document: unknown = JSON.parse(raw);
  if (!document || typeof document !== "object" || Array.isArray(document)) throw new Error("Document must be a JSON object.");
  const value = document as { schemaVersion?: unknown; blocks?: unknown };
  if (![1, 2].includes(Number(value.schemaVersion)) || !Array.isArray(value.blocks)) {
    throw new Error("Expected schemaVersion 1 or 2 and a blocks array.");
  }
  if (!value.blocks.every(block => block && typeof block === "object" && !Array.isArray(block) && typeof (block as {type?: unknown}).type === "string")) {
    throw new Error("Every block must be an object with a type.");
  }
  return value.blocks as LessonBlockRecord[];
}

/** Return a reordered copy; invalid moves leave the original array untouched. */
export function moveLessonBlock(blocks: LessonBlockRecord[], index: number, delta: number): LessonBlockRecord[] {
  const target = index + delta;
  if (!Number.isInteger(index) || !Number.isInteger(delta) ||
      index < 0 || index >= blocks.length || target < 0 || target >= blocks.length) return blocks;
  const reordered = [...blocks];
  [reordered[index], reordered[target]] = [reordered[target], reordered[index]];
  return reordered;
}

export function serializeLessonBlocks(blocks: LessonBlockRecord[], sourceRaw?: string): string {
  if (sourceRaw) {
    const source: unknown = JSON.parse(sourceRaw);
    if (source && typeof source === "object" && !Array.isArray(source)
        && (source as { schemaVersion?: unknown }).schemaVersion === 2) {
      return JSON.stringify({ ...(source as Record<string, unknown>), blocks }, null, 2);
    }
  }
  return JSON.stringify({ schemaVersion: 1, blocks }, null, 2);
}

export function enableEditorialChecklist(raw: string): string {
  const document = JSON.parse(raw) as Record<string, unknown>;
  document.schemaVersion = 2;
  document.editorialChecklist = { version: 1, checks: emptyEditorialChecks() };
  return JSON.stringify(document, null, 2);
}

export function updateEditorialChecklist(raw: string, key: EditorialChecklistKey, checked: boolean): string {
  const document = JSON.parse(raw) as Record<string, unknown>;
  const current = document.editorialChecklist && typeof document.editorialChecklist === "object"
    ? document.editorialChecklist as Record<string, unknown> : {};
  const currentChecks = current.checks && typeof current.checks === "object"
    ? current.checks as Record<string, unknown> : {};
  document.schemaVersion = 2;
  document.editorialChecklist = {
    version: 1,
    checks: { ...emptyEditorialChecks(), ...currentChecks, [key]: checked },
  };
  return JSON.stringify(document, null, 2);
}

export function createLessonBlock(type: string): LessonBlockRecord {
  const template = templates[type];
  if (!template) throw new Error("Unsupported block type.");
  return structuredClone(template);
}

/** Structured block editor with a raw JSON escape hatch for advanced and future block types. */
export function LessonContentWorkbench({ value, onChange }: { value: string; onChange: (value: string) => void }) {
  const [rawMode, setRawMode] = useState(false);
  const [selectedType, setSelectedType] = useState("markdown");
  const parsed = useMemo(() => {
    try { return { blocks: parseLessonBlocks(value), error: "" }; }
    catch (error) { return { blocks: [] as LessonBlockRecord[], error: error instanceof Error ? error.message : "Invalid document" }; }
  }, [value]);
  const editorialReadiness = useMemo(() => evaluateEditorialReadiness(parsed.blocks), [parsed.blocks]);
  const editorialChecks = useMemo(() => {
    try {
      const document = JSON.parse(value) as { schemaVersion?: number; editorialChecklist?: { checks?: Record<string, unknown> } };
      return document.schemaVersion === 2 ? { ...emptyEditorialChecks(), ...document.editorialChecklist?.checks } : null;
    } catch { return null; }
  }, [value]);

  function changeBlock(index: number, patch: Partial<LessonBlockRecord>) {
    const blocks = parseLessonBlocks(value).map((block, i) => i === index ? { ...block, ...patch } : block);
    onChange(serializeLessonBlocks(blocks, value));
  }
  function addBlock() {
    const blocks = parseLessonBlocks(value);
    if (blocks.length >= 250) return;
    blocks.push(createLessonBlock(selectedType));
    onChange(serializeLessonBlocks(blocks, value));
  }
  function removeBlock(index: number) {
    onChange(serializeLessonBlocks(parseLessonBlocks(value).filter((_, i) => i !== index), value));
  }
  function moveBlock(index: number, delta: number) {
    const blocks = moveLessonBlock(parseLessonBlocks(value), index, delta);
    onChange(serializeLessonBlocks(blocks, value));
  }

  if (rawMode) return <div className="content-workbench">
    <div className="workbench-toolbar"><strong>Advanced JSON editor</strong><button type="button" className="text-button" onClick={() => setRawMode(false)}>Use block editor</button></div>
    <textarea aria-label="Raw lesson JSON" className="code-input" rows={16} spellCheck={false} value={value} onChange={event => onChange(event.target.value)} />
    {parsed.error && <p className="form-error" role="alert">{parsed.error}</p>}
  </div>;

  return <div className="content-workbench">
    <div className="workbench-toolbar"><span><strong>Lesson blocks</strong> <small>{parsed.blocks.length}/250</small></span>
      <button type="button" className="text-button" onClick={() => setRawMode(true)}>Edit raw JSON</button></div>
    <section className="editorial-readiness" aria-label="Versioned editorial checklist">
      <h3>Publication checklist · schema v2</h3>
      {editorialChecks === null ? <>
        <p className="muted small-copy">Schema v1 remains available for existing content. Enable schema v2 to record the required editorial attestations on this revision.</p>
        <button type="button" className="button button-secondary" onClick={() => onChange(enableEditorialChecklist(value))}>Enable versioned checklist</button>
      </> : <>
        <p className="muted small-copy">All attestations must be checked before the server accepts this schema-v2 lesson. Reviewer approval is still required separately.</p>
        <ul>
          {(Object.keys(editorialChecklistLabels) as EditorialChecklistKey[]).map(key => <li key={key}>
            <label><input type="checkbox" checked={Boolean(editorialChecks[key])}
              onChange={event => onChange(updateEditorialChecklist(value, key, event.target.checked))} />
              {editorialChecklistLabels[key]}</label>
          </li>)}
        </ul>
        <p className="muted small-copy">{Object.values(editorialChecks).filter(Boolean).length}/8 attestations complete</p>
      </>}
    </section>
    <section className="editorial-readiness" aria-label="Editorial readiness">
      <h3>Editorial readiness</h3>
      <ul>
        {editorialReadiness.map(item => <li key={item.id}>
          <span aria-label={item.ready ? "Complete" : "Needs work"}>{item.ready ? "✓" : "○"}</span>
          <span><strong>{item.label}</strong> — {item.detail}</span>
        </li>)}
      </ul>
      <p className="muted small-copy">This is an authoring aid only. Server-side validation, reviewer approval and revision-bound publication gates remain authoritative.</p>
    </section>
    {parsed.error ? <div className="notice error" role="alert">{parsed.error} <button type="button" className="text-button" onClick={() => setRawMode(true)}>Repair JSON</button></div> :
      parsed.blocks.length === 0 ? <p className="muted small-copy">Start with a text explanation, code sample or interview answer.</p> :
      parsed.blocks.map((block, index) => <article className="workbench-block" key={index}>
        <div className="workbench-block-heading"><strong>{index + 1}. {block.type}</strong><div>
          <button type="button" className="text-button" aria-label={`Move block ${index + 1} up`} disabled={index === 0} onClick={() => moveBlock(index, -1)}>↑</button>
          <button type="button" className="text-button" aria-label={`Move block ${index + 1} down`} disabled={index === parsed.blocks.length - 1} onClick={() => moveBlock(index, 1)}>↓</button>
          <button type="button" className="text-button" aria-label={`Delete block ${index + 1}`} onClick={() => removeBlock(index)}>Remove</button>
        </div></div>
        <label>Block title<input maxLength={200} value={String(block.title ?? "")} onChange={event => changeBlock(index, { title: event.target.value })} /></label>
        {["markdown","section","overview","objectives","prerequisites","explanation","tradeoffs","commonMistakes","troubleshooting","followUps","callout","exercise","practice","codingExercise","designExercise"].includes(block.type) &&
          <label>Body<textarea rows={4} value={String(block.body ?? "")} onChange={event => changeBlock(index, { body: event.target.value })} /></label>}
        {block.type === "markdown" && <label>Editorial purpose<select aria-label="Editorial purpose" value={String(block.editorialRole ?? "explanation")} onChange={event => changeBlock(index, { editorialRole: event.target.value })}>
          <option value="explanation">Explanation</option><option value="objectives">Learning objectives</option><option value="practice">Hands-on practice</option>
        </select></label>}
        {block.type === "code" && <><label>Language<input value={String(block.language ?? "")} onChange={event => changeBlock(index, { language: event.target.value })} /></label><label>Code<textarea className="code-input" rows={8} spellCheck={false} value={String(block.source ?? "")} onChange={event => changeBlock(index, { source: event.target.value })} /></label></>}
        {block.type === "list" && <label>List items (one per line)<textarea rows={5} value={Array.isArray(block.items) ? block.items.map(String).join("\n") : ""} onChange={event => changeBlock(index, { items: event.target.value.split("\n") })} /></label>}
        {block.type === "interviewAnswer" && <><label>Answer points (one per line)<textarea rows={5} value={Array.isArray(block.body) ? block.body.map(String).join("\n") : Array.isArray(block.points) ? block.points.map(String).join("\n") : ""} onChange={event => changeBlock(index, { body: event.target.value.split("\n") })} /></label><label>Expanded explanation<textarea rows={3} value={String(block.expandedExplanation ?? "")} onChange={event => changeBlock(index, { expandedExplanation: event.target.value })} /></label></>}
        {["diagram","resourceLink","image","video"].includes(block.type) && <label>Source / URL<input value={String(block.source ?? block.url ?? "")} onChange={event => changeBlock(index, block.type === "diagram" ? { source: event.target.value } : { url: event.target.value })} /></label>}
        {block.type === "resourceLink" && <>
          <label>Descriptive reference label<input maxLength={200} value={String(block.label ?? "")} onChange={event => changeBlock(index, { label: event.target.value })} /></label>
          <label>Source title<input maxLength={300} value={String(block.sourceTitle ?? "")} onChange={event => changeBlock(index, { sourceTitle: event.target.value })} /></label>
          <label>Author / publisher (when known)<input maxLength={200} value={String(block.authorPublisher ?? "")} onChange={event => changeBlock(index, { authorPublisher: event.target.value })} /></label>
          <label>Accessed on<input type="date" value={String(block.accessedAt ?? "")} onChange={event => changeBlock(index, { accessedAt: event.target.value })} /></label>
          <label>License / permission notes<textarea rows={2} maxLength={1000} value={String(block.licenseNotes ?? "")} onChange={event => changeBlock(index, { licenseNotes: event.target.value })} /></label>
        </>}
        {!Object.hasOwn(templates, block.type) && <p className="muted small-copy">This advanced block is preserved without transformation. Use raw JSON to edit its schema.</p>}
      </article>)}
    <div className="workbench-add"><select aria-label="New block type" value={selectedType} onChange={event => setSelectedType(event.target.value)}>{Object.keys(templates).map(type => <option key={type} value={type}>{type}</option>)}</select>
      <button type="button" className="button button-secondary" disabled={parsed.error !== "" || parsed.blocks.length >= 250} onClick={addBlock}>＋ Add block</button></div>
  </div>;
}
