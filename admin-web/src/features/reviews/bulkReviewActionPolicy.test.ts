import {describe,expect,it} from "vitest";
import {validateBulkReviewAction} from "./bulkReviewActionPolicy";
const rows=[{taskId:"a",status:"PENDING"},{taskId:"b",status:"PENDING"},{taskId:"c",status:"APPROVED"}];
describe("bulk review action guard",()=>{
 it("allows explicit actions only for currently pending rows",()=>expect(validateBulkReviewAction(rows,["a","b"],"APPROVE")).toEqual({allowed:true,taskIds:["a","b"]}));
 it("rejects empty, stale and duplicate selections",()=>{
  expect(validateBulkReviewAction(rows,[],"REJECT")).toEqual({allowed:false,reason:"empty"});
  expect(validateBulkReviewAction(rows,["c"],"APPROVE")).toEqual({allowed:false,reason:"not_pending"});
  expect(validateBulkReviewAction(rows,["a","a"],"APPROVE")).toEqual({allowed:false,reason:"duplicate"});
 });
 it("rejects selections over the batch limit",()=>{const ids=Array.from({length:51},(_,i)=>"task-"+i);expect(validateBulkReviewAction([],ids,"APPROVE")).toEqual({allowed:false,reason:"too_many"});});
});