export type LessonQualityInput={title?:string;objectives?:string[];estimatedMinutes?:number;questionCount?:number;tags?:string[]};
export type QualityFinding={field:string;code:"missing"|"invalid"|"too_short"|"too_long"|"duplicate"};
export function auditLessonQuality(input:LessonQualityInput):QualityFinding[]{
 const f:QualityFinding[]=[];
 const title=input.title?.trim()??"";
 if(!title)f.push({field:"title",code:"missing"});
 else if(title.length<8)f.push({field:"title",code:"too_short"});
 else if(title.length>120)f.push({field:"title",code:"too_long"});
 const objectives=(input.objectives??[]).map(x=>x.trim()).filter(Boolean);
 if(!objectives.some(x=>x.length>=8))f.push({field:"objectives",code:"missing"});
 if(new Set(objectives.map(x=>x.toLocaleLowerCase("en"))).size!==objectives.length)f.push({field:"objectives",code:"duplicate"});
 if(!Number.isInteger(input.estimatedMinutes)||!input.estimatedMinutes||input.estimatedMinutes<1||input.estimatedMinutes>480)f.push({field:"estimatedMinutes",code:"invalid"});
 if(!Number.isInteger(input.questionCount)||input.questionCount!<0||input.questionCount!>500)f.push({field:"questionCount",code:"invalid"});
 const tags=(input.tags??[]).map(x=>x.trim()).filter(Boolean);
 if(tags.length===0)f.push({field:"tags",code:"missing"});
 if(new Set(tags.map(x=>x.toLocaleLowerCase("en"))).size!==tags.length)f.push({field:"tags",code:"duplicate"});
 return f;
}