import { describe, expect, it } from "vitest";
import { createLessonBlock, moveLessonBlock, parseLessonBlocks, serializeLessonBlocks } from "./LessonContentWorkbench";

describe("lesson content workbench model", () => {
  it("round-trips structured blocks without dropping advanced fields", () => {
    const raw = JSON.stringify({ schemaVersion: 1, blocks: [
      { type: "code", title: "Streams", language: "java", source: "stream()", reviewerNote: "preserve me" },
      { type: "futureBlock", arbitrary: { enabled: true } },
    ]});
    expect(serializeLessonBlocks(parseLessonBlocks(raw))).toBe(JSON.stringify(JSON.parse(raw), null, 2));
  });

  it("rejects unsupported document shapes instead of replacing content", () => {
    expect(() => parseLessonBlocks('[]')).toThrow("Document must be a JSON object");
    expect(() => parseLessonBlocks('{"schemaVersion":2,"blocks":[]}')).toThrow("schemaVersion 1");
    expect(() => parseLessonBlocks('{"schemaVersion":1,"blocks":[null]}')).toThrow("Every block");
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
    for (const type of ["markdown","objectives","exercise","callout","code","list","interviewAnswer","diagram","resourceLink"]) {
      expect(createLessonBlock(type).type).toBe(type);
    }
    expect(createLessonBlock("resourceLink").label).toBe("");
    expect(createLessonBlock("objectives")).toMatchObject({ type: "markdown", editorialRole: "objectives" });
    expect(createLessonBlock("exercise")).toMatchObject({ type: "markdown", editorialRole: "practice" });
    expect(() => createLessonBlock("unknown")).toThrow("Unsupported block");
  });
});
