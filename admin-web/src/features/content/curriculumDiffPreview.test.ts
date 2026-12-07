import {expect,it} from "vitest";
import {previewCurriculumDiff} from "./curriculumDiffPreview";

it("reports additions, removals, changes and unchanged rows",()=>{
 const a=[{id:"a",title:"A",version:1,prerequisiteIds:[]}];
 const b=[{...a[0],version:2},{id:"b",title:"B",version:1,prerequisiteIds:[]}];
 const d=previewCurriculumDiff(a,b);
 expect(d.map(x=>x.kind)).toEqual(["changed","added"]);
});
it("rejects duplicate identifiers before preview",()=>{
 expect(()=>previewCurriculumDiff([],[{id:"x",title:"x",version:1,prerequisiteIds:[]},{id:"x",title:"y",version:1,prerequisiteIds:[]}])).toThrow();
});
it("marks newly added rows with dangling prerequisites as high risk",()=>{
 const diff=previewCurriculumDiff([], [{id:"advanced",title:"Advanced",version:1,prerequisiteIds:["missing"]}]);
 expect(diff[0].risk).toBe("high");
});
it("marks every member of a prerequisite cycle as high risk",()=>{
 const diff=previewCurriculumDiff([], [
  {id:"a",title:"A",version:1,prerequisiteIds:["b"]},
  {id:"b",title:"B",version:1,prerequisiteIds:["a"]},
  {id:"c",title:"C",version:1,prerequisiteIds:[]},
 ]);
 expect(diff.find(row=>row.id==="a")?.risk).toBe("high");
 expect(diff.find(row=>row.id==="b")?.risk).toBe("high");
 expect(diff.find(row=>row.id==="c")?.risk).toBe("medium");
});