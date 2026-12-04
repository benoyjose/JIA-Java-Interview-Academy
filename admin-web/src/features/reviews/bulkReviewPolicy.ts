export type ReviewRecord={id:string;status:"pending"|"approved"|"rejected";revision:number;assignedReviewer?:string};
export type BulkReviewDecision={id:string;action:"approve"|"reject";reason?:string};
export function validateBulkReview(records:readonly ReviewRecord[],decisions:readonly BulkReviewDecision[],reviewerId:string){
 if(!reviewerId.trim())throw new Error("reviewer identity required");
 const byId=new Map(records.map(r=>[r.id,r]));const seen=new Set<string>();
 return decisions.map(d=>{const r=byId.get(d.id);if(!r||seen.has(d.id))return {id:d.id,allowed:false,reason:"missing_or_duplicate"};seen.add(d.id);
 if(r.status!=="pending")return {id:d.id,allowed:false,reason:"not_pending"};
 if(r.assignedReviewer&&r.assignedReviewer!==reviewerId)return {id:d.id,allowed:false,reason:"assigned_to_another_reviewer"};
 if(!Number.isInteger(r.revision)||r.revision<1)return {id:d.id,allowed:false,reason:"invalid_revision"};
 if(d.action==="reject"&&!(d.reason??"").trim())return {id:d.id,allowed:false,reason:"rejection_reason_required"};
 return {id:d.id,allowed:true,reason:"ready"};});
}
