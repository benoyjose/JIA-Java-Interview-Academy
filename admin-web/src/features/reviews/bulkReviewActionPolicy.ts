import { MAX_BULK_REVIEW, type ReviewRow } from "./bulkReviewSelection";
export type BulkReviewAction="APPROVE"|"REQUEST_CHANGES"|"REJECT";
export type BulkReviewValidation={allowed:true;taskIds:string[]}|{allowed:false;reason:"empty"|"too_many"|"not_pending"|"duplicate"};
export function validateBulkReviewAction(rows:ReviewRow[],selectedIds:string[],action:BulkReviewAction):BulkReviewValidation{
 if(!["APPROVE","REQUEST_CHANGES","REJECT"].includes(action))return {allowed:false,reason:"not_pending"};
 if(selectedIds.length===0)return {allowed:false,reason:"empty"};
 if(selectedIds.length>MAX_BULK_REVIEW)return {allowed:false,reason:"too_many"};
 if(new Set(selectedIds).size!==selectedIds.length)return {allowed:false,reason:"duplicate"};
 const pending=new Set(rows.filter(row=>row.status.toUpperCase()==="PENDING").map(row=>row.taskId));
 if(selectedIds.some(id=>!pending.has(id)))return {allowed:false,reason:"not_pending"};
 return {allowed:true,taskIds:[...selectedIds]};
}