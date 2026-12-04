export type ReviewAuditEvent={id:string;entityId:string;actorId:string;action:"submitted"|"approved"|"rejected"|"reopened";revision:number;createdAt:string;reason?:string};
export function validateAuditTimeline(events:readonly ReviewAuditEvent[]):{valid:boolean;errors:string[]}{
 const errors:string[]=[];const ids=new Set<string>();const byEntity=new Map<string,ReviewAuditEvent[]>();
 for(const e of events){if(!e.id.trim()||ids.has(e.id))errors.push("duplicate_or_missing_event_id");ids.add(e.id);if(!e.entityId.trim()||!e.actorId.trim())errors.push("missing_actor_or_entity");if(!Number.isInteger(e.revision)||e.revision<1)errors.push("invalid_revision");if(!Number.isFinite(Date.parse(e.createdAt)))errors.push("invalid_timestamp");if(e.action==="rejected"&&!(e.reason??"").trim())errors.push("rejection_reason_required");const list=byEntity.get(e.entityId)??[];list.push(e);byEntity.set(e.entityId,list);}
 for(const list of byEntity.values()){const sorted=[...list].sort((a,b)=>Date.parse(a.createdAt)-Date.parse(b.createdAt));for(let i=1;i<sorted.length;i++)if(sorted[i].revision<sorted[i-1].revision)errors.push("revision_regression");}
 return {valid:errors.length===0,errors:[...new Set(errors)]};
}
