export type CurriculumRow = { id: string; title: string; version: number; prerequisiteIds: string[] };
export type DiffKind = "added" | "removed" | "changed" | "unchanged";
export type CurriculumDiff = { id: string; kind: DiffKind; before?: CurriculumRow; after?: CurriculumRow; risk: "low" | "medium" | "high" };
const normalize=(r:CurriculumRow)=>JSON.stringify({title:r.title.trim(),version:r.version,prerequisiteIds:[...new Set(r.prerequisiteIds)].sort()});

function prerequisiteRiskIds(rows:CurriculumRow[]):Set<string>{
 const byId=new Map(rows.map(row=>[row.id,row]));
 const risky=new Set<string>();
 for(const row of rows){
  if(row.prerequisiteIds.some(id=>!byId.has(id)))risky.add(row.id);
 }
 const visiting=new Set<string>(),visited=new Set<string>(),stack:string[]=[];
 function visit(id:string):void{
  if(visiting.has(id)){
   const cycleStart=stack.indexOf(id);
   stack.slice(cycleStart).forEach(cycleId=>risky.add(cycleId));
   return;
  }
  if(visited.has(id))return;
  visiting.add(id);stack.push(id);
  for(const prerequisiteId of byId.get(id)?.prerequisiteIds??[]){
   if(byId.has(prerequisiteId))visit(prerequisiteId);
  }
  stack.pop();visiting.delete(id);visited.add(id);
 }
 for(const id of byId.keys())visit(id);
 return risky;
}

export function previewCurriculumDiff(current:CurriculumRow[],incoming:CurriculumRow[]):CurriculumDiff[]{
 const validate=(rows:CurriculumRow[])=>{const ids=rows.map(r=>r.id.trim());if(ids.some(x=>!x)||new Set(ids).size!==ids.length)throw new Error("Curriculum IDs must be unique and non-empty");};
 validate(current);validate(incoming);
 const old=new Map(current.map(r=>[r.id,r])),next=new Map(incoming.map(r=>[r.id,r]));
 const riskyPrerequisites=prerequisiteRiskIds(incoming);
 const riskFor=(id:string,fallback:"low"|"medium"|"high")=>riskyPrerequisites.has(id)?"high":fallback;
 const result:CurriculumDiff[]=[];
 for(const [id,a] of next){
  const b=old.get(id);
  if(!b)result.push({id,kind:"added",after:a,risk:riskFor(id,"medium")});
  else if(normalize(a)!==normalize(b))result.push({id,kind:"changed",before:b,after:a,risk:riskFor(id,"medium")});
  else result.push({id,kind:"unchanged",before:b,risk:riskFor(id,"low")});
 }
 for(const [id,b] of old)if(!next.has(id))result.push({id,kind:"removed",before:b,risk:"high"});
 return result.sort((a,b)=>a.id.localeCompare(b.id));
}