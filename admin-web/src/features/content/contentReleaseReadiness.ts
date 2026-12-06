export type ReleaseCheck={id:string;passed:boolean;detail:string};
export type LessonReleaseInput={title?:string;body?:string;learningObjectives?:string[];references?:string[];sourceAttribution?:string;reviewStatus?:string;revision?:number;approvedRevision?:number};
export function evaluateReleaseReadiness(input:LessonReleaseInput):ReleaseCheck[]{
 const title=(input.title??"").trim(),body=(input.body??"").trim();
 return [
 {id:"title",passed:title.length>=5,detail:title.length>=5?"Title is descriptive":"Add a descriptive title"},
 {id:"content",passed:body.length>=300,detail:body.length>=300?"Lesson content is substantive":"Add at least 300 characters of lesson content"},
 {id:"objectives",passed:(input.learningObjectives??[]).some(x=>x.trim().length>=12),detail:"At least one measurable learning objective is required"},
 {id:"references",passed:(input.references??[]).some(x=>{try{const u=new URL(x);return u.protocol==="https:"&&!u.username&&!u.password}catch{return false}}),detail:"Add a public HTTPS reference"},
 {id:"attribution",passed:(input.sourceAttribution??"").trim().length>=8,detail:"Record the source and attribution for lesson material"},
 {id:"review",passed:input.reviewStatus==="approved"&&Number.isInteger(input.revision)&&Number(input.revision)>0&&input.approvedRevision===input.revision,detail:"Approval must be recorded against the exact current content revision"}
 ];
}
export function canPublishLesson(input:LessonReleaseInput):boolean{return evaluateReleaseReadiness(input).every(x=>x.passed)}
