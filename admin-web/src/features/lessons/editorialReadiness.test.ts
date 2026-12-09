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
      { type: "resourceLink", url: "https://docs.oracle.com/javase/specs/jls/se17/html/jls-17.html", label: "Java Language Specification — Threads and Locks", sourceTitle: "Java Language Specification, Chapter 17", accessedAt: "2026-12-07", licenseNotes: "Oracle specification; link to the official public specification, no copied text." },
    ]);
    expect(result.every(item => item.ready)).toBe(true);
  });

  it("requires at least one speakable interview answer point between 30 and 500 characters", () => {
    const tooShort = evaluateEditorialReadiness([{ type: "interviewAnswer", body: ["Too short."] }]);
    expect(tooShort.find(item => item.id === "interview-answer")?.ready).toBe(false);
    const tooLong = evaluateEditorialReadiness([{ type: "interviewAnswer", body: ["x".repeat(501)] }]);
    expect(tooLong.find(item => item.id === "interview-answer")?.ready).toBe(false);
    const valid = evaluateEditorialReadiness([{ type: "interviewAnswer", body: ["A concise answer with a clear claim, the core mechanism, and one practical trade-off."] }]);
    expect(valid.find(item => item.id === "interview-answer")?.ready).toBe(true);
  });

  it("requires source title, valid access date and rights notes for provenance", () => {
    const base = { type: "resourceLink", url: "https://example.org/reference", label: "Reference" };
    for (const extra of [
      { sourceTitle: "Reference", accessedAt: "2026-12-07" },
      { sourceTitle: "Reference", licenseNotes: "Public reference" },
      { sourceTitle: "Reference", accessedAt: "2026-02-30", licenseNotes: "Public reference" },
    ]) {
      const result = evaluateEditorialReadiness([{ ...base, ...extra }]);
      expect(result.find(item => item.id === "attribution")?.ready).toBe(false);
    }
  });

  it("rejects loopback, private, link-local and multicast IP references", () => {
    for (const url of [
      "https://127.0.0.1/reference", "https://10.1.2.3/reference",
      "https://172.16.0.1/reference", "https://192.168.1.2/reference",
      "https://169.254.10.20/reference", "https://224.0.0.1/reference",
      "https://[::1]/reference", "https://[fc00::1]/reference",
      "https://[fe80::1]/reference", "https://[::ffff:127.0.0.1]/reference",
    ]) {
      const result = evaluateEditorialReadiness([{ type: "resourceLink", url, label: "Reference",
        sourceTitle: "Reference", accessedAt: "2026-12-08", licenseNotes: "Public source link." }]);
      expect(result.find(item => item.id === "attribution")?.ready, url).toBe(false);
    }
  });

  it("rejects provenance metadata that exceeds the server publication limits", () => {
    const base = { type: "resourceLink", url: "https://example.org/reference", label: "Reference",
      sourceTitle: "Reference", accessedAt: "2026-12-08", licenseNotes: "Public source link." };
    for (const invalid of [
      { ...base, url: "https://example.org/" + "a".repeat(2050) },
      { ...base, label: "x".repeat(201) },
      { ...base, sourceTitle: "x".repeat(301) },
      { ...base, authorPublisher: "x".repeat(201) },
      { ...base, authorPublisher: "" },
      { ...base, licenseNotes: "x".repeat(1001) },
    ]) {
      const result = evaluateEditorialReadiness([invalid]);
      expect(result.find(item => item.id === "attribution")?.ready).toBe(false);
    }
  });

  it("rejects credential-bearing and local reference URLs", () => {
    for (const url of ["https://user:secret@example.com/docs", "https://localhost/docs", "https://preview.local/docs", "http://example.com"]) {
      const result = evaluateEditorialReadiness([{ type: "resourceLink", url, label: "Reference" }]);
      expect(result.find(item => item.id === "attribution")?.ready).toBe(false);
    }
  });
});
