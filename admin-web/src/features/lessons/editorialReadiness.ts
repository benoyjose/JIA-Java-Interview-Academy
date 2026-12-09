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

const isPublicIpv4 = (host: string): boolean => {
  const parts = host.split(".").map(Number);
  if (parts.length !== 4 || parts.some(part => !Number.isInteger(part) || part < 0 || part > 255)) return false;
  const [a, b] = parts;
  return !(a === 0 || a === 10 || a === 127 || (a === 169 && b === 254)
    || (a === 172 && b >= 16 && b <= 31) || (a === 192 && b === 168) || a >= 224);
};

const isPublicHttpsReference = (value: string): boolean => {
  try {
    const url = new URL(value);
    if (url.protocol !== "https:" || !url.hostname || url.username || url.password) return false;
    const host = url.hostname.toLowerCase().replace(/^\[|\]$/g, "");
    if (host === "localhost" || host.endsWith(".localhost") || host.endsWith(".local")) return false;
    if (host.includes(":")) {
      const normalized = host.split("%")[0];
      if (normalized === "::" || normalized === "::1" || normalized.startsWith("::ffff:")
        || normalized.startsWith("fc") || normalized.startsWith("fd") || normalized.startsWith("fe8")
        || normalized.startsWith("fe9") || normalized.startsWith("fea")
        || normalized.startsWith("feb") || normalized.startsWith("ff")) return false;
      const mapped = normalized.match(/::ffff:(\d{1,3}(?:\.\d{1,3}){3})$/);
      return mapped ? isPublicIpv4(mapped[1]) : true;
    }
    if (/^\d{1,3}(?:\.\d{1,3}){3}$/.test(host)) return isPublicIpv4(host);
    return true;
  } catch { return false; }
};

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
  const interviewAnswer = blocks.some(block => {
    if (block.type !== "interviewAnswer" || !Array.isArray(block.body)) return false;
    return block.body.some(point => {
      const answer = text(point);
      return answer.length >= 30 && answer.length <= 500;
    });
  });
  const practice = blocks.some(block =>
    (["exercise", "practice", "codingExercise", "designExercise"].includes(String(block.type))
      || (block.type === "markdown" && block.editorialRole === "practice")) && hasBody(block));
  const attribution = blocks.some(block => {
    if (block.type !== "resourceLink" || !text(block.label) || text(block.label).length > 200
      || !text(block.sourceTitle) || text(block.sourceTitle).length > 300
      || !text(block.licenseNotes) || text(block.licenseNotes).length > 1000
      || text(block.url).length > 2048
      || (block.authorPublisher !== undefined
        && (!text(block.authorPublisher) || text(block.authorPublisher).length > 200))
      || !/^\d{4}-\d{2}-\d{2}$/.test(text(block.accessedAt))) return false;
    const accessed = new Date(text(block.accessedAt) + "T00:00:00Z");
    if (!Number.isFinite(accessed.getTime()) || accessed.toISOString().slice(0, 10) !== text(block.accessedAt)) return false;
    return isPublicHttpsReference(text(block.url));
  });
  return [
    { id: "objectives", label: "Measurable learning objectives", ready: objectives,
      detail: objectives ? "Objectives are present." : "Add an objectives block with measurable outcomes." },
    { id: "explanation", label: "Substantive explanation", ready: explanation,
      detail: explanation ? "A substantive explanation block is present." : "Add a detailed explanation (at least 120 characters)." },
    { id: "interview-answer", label: "Speakable interview answer", ready: interviewAnswer,
      detail: interviewAnswer ? "A speakable answer point (30–500 characters) is present." : "Add at least one speakable answer point between 30 and 500 characters." },
    { id: "practice", label: "Hands-on practice", ready: practice,
      detail: practice ? "A practice task is present." : "Add an exercise, coding task or design exercise." },
    { id: "attribution", label: "Attributed reference", ready: attribution,
      detail: attribution ? "Reference title, access date and rights/permission notes are recorded." : "Add a labelled HTTPS reference, source title, valid access date and license/permission notes." },
  ];
}
