import { describe, expect, it } from "vitest";
import { createLessonBlock, enableEditorialChecklist, moveLessonBlock, parseLessonBlocks, serializeLessonBlocks, updateEditorialChecklist } from "./LessonContentWorkbench";

describe("lesson content workbench model", () => {
  it("round-trips structured blocks without dropping advanced fields", () => {
    const raw = JSON.stringify({ schemaVersion: 1, blocks: [
      { type: "code", title: "Streams", language: "java", source: "stream()", reviewerNote: "preserve me" },
      { type: "futureBlock", arbitrary: { enabled: true } },
    ]});
    expect(serializeLessonBlocks(parseLessonBlocks(raw), raw)).toBe(JSON.stringify(JSON.parse(raw), null, 2));
  });

  it("rejects unsupported document shapes instead of replacing content", () => {
    expect(() => parseLessonBlocks('[]')).toThrow("Document must be a JSON object");
    expect(() => parseLessonBlocks('{"schemaVersion":3,"blocks":[]}')).toThrow("schemaVersion 1 or 2");
    expect(() => parseLessonBlocks('{"schemaVersion":1,"blocks":[null]}')).toThrow("Every block");
  });


  it("preserves schema-v2 checklist metadata when blocks are edited", () => {
    const raw = JSON.stringify({
      schemaVersion: 2,
      editorialChecklist: { version: 1, checks: { learningObjectives: true, speakableAnswer: false } },
      blocks: [{ type: "markdown", body: "Existing content" }],
    });
    const serialized = serializeLessonBlocks(parseLessonBlocks(raw), raw);
    expect(JSON.parse(serialized)).toMatchObject({
      schemaVersion: 2,
      editorialChecklist: { version: 1, checks: { learningObjectives: true, speakableAnswer: false } },
    });
  });

  it("enables schema v2 with incomplete attestations and updates individual checks", () => {
    const raw = JSON.stringify({ schemaVersion: 1, blocks: [{ type: "markdown", body: "Lesson" }] });
    const enabled = enableEditorialChecklist(raw);
    expect(JSON.parse(enabled)).toMatchObject({
      schemaVersion: 2,
      editorialChecklist: { version: 1, checks: { learningObjectives: false, referencesReviewed: false } },
    });
    const updated = updateEditorialChecklist(enabled, "learningObjectives", true);
    expect(JSON.parse(updated).editorialChecklist.checks.learningObjectives).toBe(true);
    expect(JSON.parse(updated).editorialChecklist.checks.speakableAnswer).toBe(false);
    expect(parseLessonBlocks(updated)).toHaveLength(1);
  });

  it("reorders blocks without mutating the editor source and guards boundary moves", () => {
    const blocks = [{ type: "overview" }, { type: "code" }, { type: "tradeoffs" }];
    const moved = moveLessonBlock(blocks, 1, -1);
    expect(moved.map(block => block.type)).toEqual(["code", "overview", "tradeoffs"]);
    expect(blocks.map(block => block.type)).toEqual(["overview", "code", "tradeoffs"]);
    expect(moveLessonBlock(blocks, 0, -1)).toBe(blocks);
    expect(moveLessonBlock(blocks, 2, 1)).toBe(blocks);
    expect(moveLessonBlock(blocks, 1, 0)).toEqual(blocks);
  });

  it("creates complete editable templates for each supported block type", () => {
    for (const type of ["markdown","callout","code","list","interviewAnswer","diagram","resourceLink"]) {
      expect(createLessonBlock(type).type).toBe(type);
    }
    expect(createLessonBlock("resourceLink").label).toBe("");
    expect(createLessonBlock("objectives")).toMatchObject({ type: "markdown", editorialRole: "objectives" });
    expect(createLessonBlock("exercise")).toMatchObject({ type: "markdown", editorialRole: "practice" });
    expect(() => createLessonBlock("unknown")).toThrow("Unsupported block");
  });
});
