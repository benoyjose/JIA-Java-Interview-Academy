export type ReviewItem={id:string;title:string;status:string;updatedAt:string;priority:number};
export function buildReviewQueue(items:readonly ReviewItem[],filter:"all"|"pending"|"overdue",now:Date,overdueDays=3):ReviewItem[]{
 if(overdueDays<1)throw new Error("overdueDays must be positive");
 return items.filter(x=>x.id.trim()&&x.title.trim()&&Number.isFinite(Date.parse(x.updatedAt)))
 .filter(x=>filter==="all"||(filter==="pending"&&x.status==="pending")||(filter==="overdue"&&x.status==="pending"&&now.getTime()-Date.parse(x.updatedAt)>overdueDays*86400000))
 .slice().sort((a,b)=>b.priority-a.priority||Date.parse(a.updatedAt)-Date.parse(b.updatedAt)||a.id.localeCompare(b.id));
}
export function selectionSummary(items:readonly ReviewItem[],selectedIds:readonly string[]){const ids=new Set(items.map(x=>x.id));const selected=[...new Set(selectedIds)].filter(id=>ids.has(id));return {selectedIds:selected,count:selected.length,canSubmit:selected.length>0&&selected.length<=50};}
