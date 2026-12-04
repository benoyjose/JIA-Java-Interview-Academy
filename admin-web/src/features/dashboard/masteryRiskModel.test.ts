import {describe,it,expect} from "vitest";import {assessMasteryRisk} from "./masteryRiskModel";
describe("mastery risk model",()=>{
 it("ranks low mastery and stale learners first",()=>{const rows=[{learnerId:"a",topic:"Java",attempts:10,correct:2,confidence:20,lastActiveAt:"2026-10-01T00:00:00Z"},{learnerId:"b",topic:"Java",attempts:10,correct:9,confidence:90,lastActiveAt:"2026-12-03T00:00:00Z"}];const r=assessMasteryRisk(rows,new Date("2026-12-04T00:00:00Z"));expect(r[0].risk).toBe("critical");expect(r[0].stale).toBe(true)});
 it("excludes malformed identity and dates",()=>expect(assessMasteryRisk([{learnerId:"",topic:"x",attempts:1,correct:1,confidence:50,lastActiveAt:"bad"}],new Date()).length).toBe(0));
 it("validates staleness window",()=>expect(()=>assessMasteryRisk([],new Date(),0)).toThrow());
});