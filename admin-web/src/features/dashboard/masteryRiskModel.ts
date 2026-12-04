export type LearnerMasteryRow={learnerId:string;topic:string;attempts:number;correct:number;confidence:number;lastActiveAt:string};
export type MasteryRisk={learnerId:string;topic:string;mastery:number;risk:"critical"|"watch"|"healthy";stale:boolean};
export function assessMasteryRisk(rows:readonly LearnerMasteryRow[],now:Date,staleAfterDays=14):MasteryRisk[]{
 if(!Number.isFinite(staleAfterDays)||staleAfterDays<1)throw new Error("staleAfterDays must be positive");
 return rows.filter(r=>r.learnerId.trim()&&r.topic.trim()&&Number.isFinite(Date.parse(r.lastActiveAt))).map(r=>{
  const attempts=Math.max(0,r.attempts),correct=Math.max(0,Math.min(attempts,r.correct)),confidence=Math.max(0,Math.min(100,r.confidence));
  const mastery=attempts===0?0:Math.round((correct/attempts*100)*.7+confidence*.3);
  const stale=now.getTime()-Date.parse(r.lastActiveAt)>staleAfterDays*86400000;
  return {learnerId:r.learnerId,topic:r.topic,mastery,risk:mastery<40?"critical":mastery<65?"watch":"healthy",stale};
 }).sort((a,b)=>({critical:0,watch:1,healthy:2}[a.risk]-{critical:0,watch:1,healthy:2}[b.risk])||a.mastery-b.mastery||a.learnerId.localeCompare(b.learnerId));
}
