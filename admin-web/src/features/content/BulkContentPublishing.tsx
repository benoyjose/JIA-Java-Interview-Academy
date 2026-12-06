import {useState} from "react";
export type DraftLesson={id:string;title:string;status:"DRAFT"|"IN_REVIEW"|"APPROVED"|"PUBLISHED"|"ARCHIVED";version:number};
export type PublishResult={published:string[];failed:{id:string;message:string}[]};
type Props={items:DraftLesson[];publish:(id:string,expectedVersion:number)=>Promise<void>;refresh:()=>void};
export function eligibleBulkPublishItems(items:DraftLesson[]):DraftLesson[]{
 const seen=new Set<string>();
 return items.filter(item=>{
  if(item.status!=="APPROVED"||!item.id.trim()||!Number.isSafeInteger(item.version)||item.version<1||seen.has(item.id))return false;
  seen.add(item.id);
  return true;
 }).slice(0,100);
}
/**
 * Publishes reviewed items with bounded concurrency. Per-item expected revisions remain
 * authoritative, and one failure never prevents the remaining selected items from running.
 */
export async function publishApprovedLessons(
 items: DraftLesson[],
 publish: (id: string, expectedVersion: number) => Promise<void>,
 concurrency = 3,
): Promise<PublishResult> {
 const limit = Math.max(1, Math.min(5, Math.floor(concurrency) || 1));
 const outcomes: Array<{ id: string; error?: string } | undefined> = new Array(items.length);
 let cursor = 0;
 async function worker() {
  while (true) {
   const index = cursor++;
   if (index >= items.length) return;
   const item = items[index];
   try { await publish(item.id, item.version); outcomes[index] = { id: item.id }; }
   catch (error) { outcomes[index] = { id: item.id, error: error instanceof Error ? error.message : "Publishing failed" }; }
  }
 }
 await Promise.all(Array.from({ length: Math.min(limit, items.length) }, () => worker()));
 return {
  published: outcomes.filter((item): item is { id: string } => Boolean(item && item.error === undefined)).map(item => item.id),
  failed: outcomes.filter((item): item is { id: string; error: string } => Boolean(item?.error)).map(item => ({ id: item.id, message: item.error })),
 };
}
export function BulkContentPublishing({items,publish,refresh}:Props){
 const eligible=eligibleBulkPublishItems(items);const [selected,setSelected]=useState<string[]>([]);const [running,setRunning]=useState(false);const [result,setResult]=useState<PublishResult|null>(null);
 const selectedRows=eligible.filter(item=>selected.includes(item.id));
 async function run(){if(running||!selectedRows.length)return;setRunning(true);
  try{const outcome=await publishApprovedLessons(selectedRows,publish,3);
   setResult(outcome);setSelected(outcome.failed.map(item=>item.id));if(outcome.published.length)refresh();
  }finally{setRunning(false);}}
 return <section aria-label="Bulk content publishing"><h2>Bulk publish approved lessons</h2><p>{selectedRows.length} selected · maximum 100 per run</p>
  <label><input type="checkbox" checked={eligible.length>0&&selectedRows.length===eligible.length} onChange={event=>setSelected(event.target.checked?eligible.map(item=>item.id):[])}/> Select approved lessons on this page</label>
  <ul>{eligible.map(item=><li key={item.id}><label><input type="checkbox" checked={selected.includes(item.id)} onChange={event=>setSelected(old=>event.target.checked?(old.length<100?[...old,item.id]:old):old.filter(id=>id!==item.id))}/>{item.title} · revision {item.version}</label></li>)}</ul>
  <button disabled={running||!selectedRows.length} onClick={()=>void run()}>{running?"Publishing…":"Publish selected"}</button>
  {result&&<div role="status">{result.published.length} published; {result.failed.length} failed. Failed lessons remain selected for retry.</div>}
  <p className="muted">Each publish request is checked by the API; the page does not bypass reviewer permissions or publication rules.</p></section>;
}
