export type EditorialBlock = Record<string, unknown> & { type?: unknown };
export type EditorialCriterion = {
  id: "objectives" | "explanation" | "interview-answer" | "practice" | "attribution";
  label: string;
  ready: boolean;
  detail: string;
};

const text = (value: unknown): string => typeof value === "string" ? value.trim() : "";
const hasBody = (block: EditorialBlock): boolean =>
  text(block.body).length > 0
    || (Array.isArray(block.body) && block.body.some(item => text(item).length > 0))
    || (Array.isArray(block.items) && block.items.some(item => text(item).length > 0));

/**
 * Editorial preflight for authors. This is a review aid, not publication approval:
 * server-side revision-bound review and publish authorization remain authoritative.
 */
export function evaluateEditorialReadiness(blocks: EditorialBlock[]): EditorialCriterion[] {
  const objectives = blocks.some(block =>
    (["objectives", "learningObjectives"].includes(String(block.type))
      || (block.type === "markdown" && block.editorialRole === "objectives")) && hasBody(block));
  const explanation = blocks.some(block =>
    ["markdown", "section", "explanation", "overview"].includes(String(block.type))
      && !["objectives", "practice"].includes(String(block.editorialRole))
      && text(block.body).length >= 120);
  const interviewAnswer = blocks.some(block =>
    block.type === "interviewAnswer" && hasBody(block));
  const practice = blocks.some(block =>
    (["exercise", "practice", "codingExercise", "designExercise"].includes(String(block.type))
      || (block.type === "markdown" && block.editorialRole === "practice")) && hasBody(block));
  const attribution = blocks.some(block => {
    if (block.type !== "resourceLink" || !text(block.label)) return false;
    try {
      const url = new URL(text(block.url));
      return url.protocol === "https:" && !!url.hostname && !url.username && !url.password
        && url.hostname !== "localhost" && !url.hostname.endsWith(".localhost")
        && !url.hostname.endsWith(".local");
    } catch { return false; }
  });
  return [
    { id: "objectives", label: "Measurable learning objectives", ready: objectives,
      detail: objectives ? "Objectives are present." : "Add an objectives block with measurable outcomes." },
    { id: "explanation", label: "Substantive explanation", ready: explanation,
      detail: explanation ? "A substantive explanation block is present." : "Add a detailed explanation (at least 120 characters)." },
    { id: "interview-answer", label: "Speakable interview answer", ready: interviewAnswer,
      detail: interviewAnswer ? "An interview-answer block is present." : "Add a concise interview-answer block." },
    { id: "practice", label: "Hands-on practice", ready: practice,
      detail: practice ? "A practice task is present." : "Add an exercise, coding task or design exercise." },
    { id: "attribution", label: "Attributed reference", ready: attribution,
      detail: attribution ? "A labelled public HTTPS reference is present." : "Add a descriptive HTTPS reference and verify its provenance." },
  ];
}
