import { describe, expect, it } from "vitest";
import { getCurriculumLearningLevels, getCurriculumSequence, getCurriculumSequenceRows, validateCurriculumDependencies } from "./curriculumDependencies";
describe("curriculum dependency validation", () => {
 it("finds dangling references and cycles", () => {
  const issues=validateCurriculumDependencies({a:["b","missing"],b:["a"]});
  expect(issues.some(x=>x.reason==="missing")).toBe(true);
  expect(issues.some(x=>x.reason==="cycle")).toBe(true);
 });
 it("accepts an acyclic graph", () => { expect(validateCurriculumDependencies({a:[],b:["a"]})).toEqual([]); });
 it("reports duplicate prerequisite edges", () => { expect(validateCurriculumDependencies({lesson:["pre","pre"]})).toContainEqual({lessonId:"lesson",dependencyId:"pre",reason:"duplicate"}); });
});

describe("deterministic curriculum sequencing", () => {
 it("places prerequisites before dependent lessons", () => {
  expect(getCurriculumSequence({ interview: ["java", "spring"], spring: ["java"], java: [] }))
   .toEqual(["java", "spring", "interview"]);
 });
 it("produces the same sequence regardless of graph insertion order", () => {
  const first = getCurriculumSequence({ c: ["a"], b: [], a: [] });
  const second = getCurriculumSequence({ a: [], b: [], c: ["a"] });
  expect(first).toEqual(second);
 });
 it("returns null for invalid graphs rather than publishing a partial order", () => {
  expect(getCurriculumSequence({ a: ["b"], b: ["a"] })).toBeNull();
  expect(getCurriculumSequence({ a: ["missing"] })).toBeNull();
 });
});


describe("parallel curriculum learning levels", () => {
 it("groups independent lessons and delays dependents until prerequisites are complete", () => {
  expect(getCurriculumLearningLevels({ systemDesign: ["java", "spring"], spring: ["java"], java: [], sql: [] }))
   .toEqual([["java", "sql"], ["spring"], ["systemDesign"]]);
 });
 it("returns null for invalid prerequisite graphs", () => {
  expect(getCurriculumLearningLevels({ a: ["b"], b: ["a"] })).toBeNull();
  expect(getCurriculumLearningLevels({ a: ["missing"] })).toBeNull();
 });
});


describe("curriculum sequence export rows", () => {
 it("returns stable rows with prerequisite metadata and one-based positions", () => {
  expect(getCurriculumSequenceRows({ spring: ["java"], java: [], systemDesign: ["spring"] }))
   .toEqual([
    { position: 1, level: 1, lessonId: "java", prerequisites: [] },
    { position: 2, level: 2, lessonId: "spring", prerequisites: ["java"] },
    { position: 3, level: 3, lessonId: "systemDesign", prerequisites: ["spring"] }
   ]);
 });
 it("refuses to export an invalid dependency graph", () => {
  expect(getCurriculumSequenceRows({ java: ["spring"], spring: ["java"] })).toBeNull();
 });
});
