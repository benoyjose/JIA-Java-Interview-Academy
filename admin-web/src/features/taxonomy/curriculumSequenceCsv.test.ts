import { describe, expect, it } from "vitest";
import { serializeCurriculumSequenceCsv } from "./curriculumSequenceCsv";

describe("curriculum sequence CSV export", () => {
  it("writes stable headers, positions, levels and prerequisite lists", () => {
    expect(serializeCurriculumSequenceCsv([
      { position: 1, level: 1, lessonId: "java", prerequisites: [] },
      { position: 2, level: 2, lessonId: "spring", prerequisites: ["core", "java"] },
    ])).toBe(
      "position,level,lessonId,prerequisites\r\n" +
      "1,1,java,\r\n" +
      "2,2,spring,core;java\r\n",
    );
  });

  it("escapes commas, quotes and line breaks in lesson identifiers", () => {
    expect(serializeCurriculumSequenceCsv([
      { position: 1, level: 1, lessonId: 'lesson, "advanced"\npart', prerequisites: [] },
    ])).toBe(
      "position,level,lessonId,prerequisites\r\n" +
      '1,1,"lesson, ""advanced""\npart",\r\n',
    );
  });
});
