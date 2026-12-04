import { describe, expect, it } from "vitest";
import { evaluateEditorialReadiness } from "./editorialReadiness";

describe("editorial readiness", () => {
  it("identifies missing learning outcomes, explanation, practice and provenance", () => {
    const result = evaluateEditorialReadiness([{ type: "markdown", body: "Short." }]);
    expect(result.filter(item => !item.ready).map(item => item.id)).toEqual([
      "objectives", "explanation", "interview-answer", "practice", "attribution",
    ]);
  });

  it("accepts a complete, attributed interview lesson package", () => {
    const result = evaluateEditorialReadiness([
      { type: "markdown", editorialRole: "objectives", body: "Explain happens-before relationships and distinguish visibility from atomicity." },
      { type: "markdown", editorialRole: "explanation", body: "A sufficiently detailed explanation of the memory model, visibility, ordering and atomicity. ".repeat(3) },
      { type: "interviewAnswer", body: ["Use happens-before edges to prove thread visibility."] },
      { type: "markdown", editorialRole: "practice", body: "Diagnose a data race and repair it using a synchronization primitive." },
      { type: "resourceLink", url: "https://docs.oracle.com/javase/specs/jls/se17/html/jls-17.html", label: "Java Language Specification — Threads and Locks" },
    ]);
    expect(result.every(item => item.ready)).toBe(true);
  });

  it("rejects credential-bearing and local reference URLs", () => {
    for (const url of ["https://user:secret@example.com/docs", "https://localhost/docs", "https://preview.local/docs", "http://example.com"]) {
      const result = evaluateEditorialReadiness([{ type: "resourceLink", url, label: "Reference" }]);
      expect(result.find(item => item.id === "attribution")?.ready).toBe(false);
    }
  });
});
