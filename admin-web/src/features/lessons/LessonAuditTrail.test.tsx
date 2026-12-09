import { renderToStaticMarkup } from "react-dom/server";
import { describe, expect, it } from "vitest";
import { LessonAuditTrail, formatAuditMetadata } from "./LessonAuditTrail";

describe("lesson audit trail", () => {
  it("renders a clearly labelled immutable audit history panel", () => {
    const html = renderToStaticMarkup(<LessonAuditTrail lessonId="lesson-1" />);
    expect(html).toContain('aria-labelledby="lesson-audit-title"');
    expect(html).toContain("Immutable audit trail");
    expect(html).toContain("Loading audit events");
  });

  it("pretty-prints valid JSON metadata and safely preserves malformed payloads", () => {
    expect(formatAuditMetadata('{"revisionId":"r-1"}')).toContain('"revisionId": "r-1"');
    expect(formatAuditMetadata("legacy metadata")).toBe("legacy metadata");
  });
});
