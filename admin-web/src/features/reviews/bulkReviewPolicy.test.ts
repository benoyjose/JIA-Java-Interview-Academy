import {describe,it,expect} from "vitest";import {validateBulkReview} from "./bulkReviewPolicy";
describe("bulk review policy",()=>{
 it("allows only pending items assigned to the reviewer",()=>{const r=validateBulkReview([{id:"1",status:"pending",revision:2,assignedReviewer:"r1"},{id:"2",status:"pending",revision:1,assignedReviewer:"r2"}],[{id:"1",action:"approve"},{id:"2",action:"approve"}],"r1");expect(r.map(x=>x.allowed)).toEqual([true,false])});
 it("requires a reason for rejection",()=>expect(validateBulkReview([{id:"1",status:"pending",revision:1}],[{id:"1",action:"reject"}],"r1")[0].reason).toBe("rejection_reason_required"));
 it("rejects duplicate decisions",()=>expect(validateBulkReview([{id:"1",status:"pending",revision:1}],[{id:"1",action:"approve"},{id:"1",action:"approve"}],"r1")[1].allowed).toBe(false));
});