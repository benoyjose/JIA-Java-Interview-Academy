import {describe,it,expect} from "vitest";
import {eligibleBulkPublishItems, publishApprovedLessons} from "./BulkContentPublishing";
import type {DraftLesson} from "./BulkContentPublishing";
describe("eligibleBulkPublishItems",()=>{
 it("only includes approved lessons",()=>{
  const items:DraftLesson[]=[{id:"d",title:"Draft",status:"DRAFT",version:1},{id:"r",title:"Review",status:"IN_REVIEW",version:2},{id:"a",title:"Approved",status:"APPROVED",version:3},{id:"p",title:"Published",status:"PUBLISHED",version:4}];
  expect(eligibleBulkPublishItems(items).map(item=>item.id)).toEqual(["a"]);
 });
 it("excludes duplicate identities and invalid revisions from bulk publishing",()=>{
  const items:DraftLesson[]=[
   {id:"same",title:"First",status:"APPROVED",version:1},
   {id:"same",title:"Duplicate",status:"APPROVED",version:2},
   {id:"zero",title:"Invalid revision",status:"APPROVED",version:0},
   {id:"",title:"Missing identity",status:"APPROVED",version:1},
   {id:"valid",title:"Valid",status:"APPROVED",version:3},
  ];
  expect(eligibleBulkPublishItems(items).map(item=>item.id)).toEqual(["same","valid"]);
 });
 it("caps each run at one hundred items",()=>{
  const items=Array.from({length:125},(_,i):DraftLesson=>({id:String(i),title:"lesson",status:"APPROVED",version:1}));
  expect(eligibleBulkPublishItems(items)).toHaveLength(100);
 });

 it("publishes in bounded parallel batches and isolates individual failures",async()=>{
  const items=Array.from({length:9},(_,i):DraftLesson=>({id:String(i),title:"lesson",status:"APPROVED",version:i+1}));
  let active=0;let maximum=0;
  const outcome=await publishApprovedLessons(items,async(id,version)=>{
   expect(version).toBe(Number(id)+1);
   active++;maximum=Math.max(maximum,active);
   await new Promise(resolve=>setTimeout(resolve,2));
   active--;
   if(id==="3"||id==="7")throw new Error("stale revision");
  },3);
  expect(maximum).toBeLessThanOrEqual(3);
  expect(outcome.published).toEqual(["0","1","2","4","5","6","8"]);
  expect(outcome.failed).toEqual([{id:"3",message:"stale revision"},{id:"7",message:"stale revision"}]);
 });
 it("clamps unsafe concurrency values to a safe single worker",async()=>{
  const items=Array.from({length:2},(_,i):DraftLesson=>({id:String(i),title:"lesson",status:"APPROVED",version:1}));
  let active=0;let maximum=0;
  await publishApprovedLessons(items,async()=>{active++;maximum=Math.max(maximum,active);active--;},0);
  expect(maximum).toBe(1);
 });

});