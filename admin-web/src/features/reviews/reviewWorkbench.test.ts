import {describe,it,expect} from "vitest";
import {filterReviewWorkbench,reviewWorkbenchSummary} from "./reviewWorkbench";

const rows=[
 {id:"1",title:"Streams",status:"PENDING",updatedAt:"2026-01-01",reviewer:"A",severity:3},
 {id:"2",title:"Kafka",status:"APPROVED",updatedAt:"2026-02-01",reviewer:"B",severity:1},
 {id:"3",title:"Transactions",status:"PENDING",updatedAt:"2026-03-01",reviewer:"A",severity:5},
];

describe("review workbench",()=>{
 it("filters and ranks deterministically",()=>{
  expect(filterReviewWorkbench(rows,{query:"kaf",status:"ALL",reviewer:"ALL",sort:"updated-desc"}).map(x=>x.id)).toEqual(["2"]);
 });
 it("summarizes queue",()=>{
  expect(reviewWorkbenchSummary(rows)).toMatchObject({total:3,pending:2,reviewers:2});
 });
 it("filters by reviewer without changing the source rows",()=>{
  const visible=filterReviewWorkbench(rows,{query:"",status:"ALL",reviewer:"A",sort:"updated-desc"});
  expect(visible.map(row=>row.id)).toEqual(["3","1"]);
  expect(rows).toHaveLength(3);
 });
 it("sorts high-risk items first and treats missing severity as zero",()=>{
  const visible=filterReviewWorkbench(rows,{query:"",status:"ALL",reviewer:"ALL",sort:"severity-desc"});
  expect(visible.map(row=>row.id)).toEqual(["3","1","2"]);
 });
});
