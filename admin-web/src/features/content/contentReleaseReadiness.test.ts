import {describe,it,expect} from "vitest";
import {canPublishLesson,evaluateReleaseReadiness} from "./contentReleaseReadiness";
describe("content release readiness",()=>{
 const ready={title:"Java concurrency",body:"A detailed lesson ".repeat(30),learningObjectives:["Explain visibility and ordering"],references:["https://docs.oracle.com/javase/specs/jls/se17/html/jls-17.html"],reviewStatus:"approved",revision:4};
 it("allows a reviewed revision with complete editorial evidence",()=>expect(canPublishLesson(ready)).toBe(true));
 it("blocks publishing when approval is stale or missing",()=>expect(canPublishLesson({...ready,reviewStatus:"draft"})).toBe(false));
 it("rejects unsafe reference URLs",()=>expect(evaluateReleaseReadiness({...ready,references:["http://example.com"]}).find(x=>x.id==="references")?.passed).toBe(false));
})