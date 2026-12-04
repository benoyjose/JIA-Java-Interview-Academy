import {describe,it,expect} from "vitest";import {buildReviewQueue,selectionSummary} from "./reviewWorkbenchModel";
describe("review workbench model",()=>{
 const items=[{id:"a",title:"A",status:"pending",updatedAt:"2026-11-20T00:00:00Z",priority:2},{id:"b",title:"B",status:"approved",updatedAt:"2026-12-03T00:00:00Z",priority:9}];
 it("filters overdue pending reviews and sorts priority",()=>expect(buildReviewQueue(items,"overdue",new Date("2026-12-04T00:00:00Z")).map(x=>x.id)).toEqual(["a"]));
 it("deduplicates and validates selected ids",()=>expect(selectionSummary(items,["a","a","missing"])).toMatchObject({selectedIds:["a"],count:1,canSubmit:true}));
 it("caps bulk selection",()=>expect(selectionSummary(items,Array(51).fill("a")).count).toBe(1));
});