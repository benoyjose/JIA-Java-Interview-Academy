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

  it("neutralizes spreadsheet formulas in lesson identifiers and prerequisite values", () => {
    expect(serializeCurriculumSequenceCsv([
      { position: 1, level: 1, lessonId: "=HYPERLINK(\"https://evil.test\",\"open\")", prerequisites: ["+SUM(1,2)", "@cmd"] },
      { position: 2, level: 1, lessonId: "  -2+3", prerequisites: ["\\t=1+1"] },
    ])).toContain("'=HYPERLINK");
    const csv = serializeCurriculumSequenceCsv([
      { position: 1, level: 1, lessonId: "=1+1", prerequisites: ["+2+2", "@SUM(A1:A2)"] },
    ]);
    expect(csv).toContain("','=1+1");
    expect(csv).toContain("'+2+2;@SUM(A1:A2)");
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
