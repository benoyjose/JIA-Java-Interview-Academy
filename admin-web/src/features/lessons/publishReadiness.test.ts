import { describe, expect, it } from "vitest";
import { evaluatePublishReadiness } from "./publishReadiness";
describe("publish readiness preflight", () => {
  it("rejects invalid JSON, empty lessons, and malformed code blocks", () => {
    expect(evaluatePublishReadiness("{")[0]?.path).toBe("$");
    expect(evaluatePublishReadiness(JSON.stringify({ schemaVersion: 1, blocks: [] }))).toHaveLength(1);
    expect(evaluatePublishReadiness(JSON.stringify({ schemaVersion: 1, blocks: [{ type: "code", source: "" }] }))).toContainEqual(expect.objectContaining({ message: "Code blocks require both a language and source." }));
  });
  it("rejects empty structured text, interview answers and list blocks", () => {
    const issues = evaluatePublishReadiness(JSON.stringify({ schemaVersion: 1, blocks: [
      { type: "markdown", body: "  " }, { type: "interviewAnswer", body: [] }, { type: "list", items: [""] },
    ] }));
    expect(issues.map(issue => issue.path)).toEqual(["blocks[0].body", "blocks[1].body", "blocks[2].items"]);
  });
  it("requires complete diagram source and descriptive HTTPS resource links", () => {
    const issues = evaluatePublishReadiness(JSON.stringify({ schemaVersion: 1, blocks: [
      { type: "diagram", source: " " },
      { type: "resourceLink", url: "http://example.com", label: "" },
    ] }));
    expect(issues.map(issue => issue.path)).toEqual(["blocks[0].source", "blocks[1].label", "blocks[1].url"]);
  });
  it("allows valid authored content and complete reference blocks", () => {
    expect(evaluatePublishReadiness(JSON.stringify({ schemaVersion: 1, blocks: [
      { type: "markdown", body: "Ready" },
      { type: "diagram", source: "flowchart TD; A-->B" },
      { type: "resourceLink", url: "https://example.com/docs", label: "Official documentation" },
    ] }))).toEqual([]);
  });
});
