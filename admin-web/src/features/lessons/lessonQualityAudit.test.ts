import {describe,expect,it} from "vitest";
import {auditLessonQuality} from "./lessonQualityAudit";
describe("lesson quality audit",()=>{
 it("returns field-specific findings",()=>expect(auditLessonQuality({title:"Intro",estimatedMinutes:0,questionCount:-1})).toHaveLength(5));
 it("accepts complete content",()=>expect(auditLessonQuality({title:"Spring transactions deep dive",objectives:["Explain transaction boundaries"],estimatedMinutes:30,questionCount:8,tags:["spring"]})).toEqual([]));
 it("rejects duplicate objectives and tags without mutating input",()=>{
  const input={title:"Concurrency fundamentals",objectives:["Explain visibility"," explain VISIBILITY "],estimatedMinutes:20,questionCount:5,tags:["Java"," java "]};
  expect(auditLessonQuality(input)).toEqual([{field:"objectives",code:"duplicate"},{field:"tags",code:"duplicate"}]);
  expect(input.objectives).toHaveLength(2);
 });
 it("enforces title and assessment-count upper bounds",()=>{
  expect(auditLessonQuality({title:"x".repeat(121),objectives:["Explain the topic"],estimatedMinutes:20,questionCount:501,tags:["java"]}))
   .toEqual([{field:"title",code:"too_long"},{field:"questionCount",code:"invalid"}]);
 });
});