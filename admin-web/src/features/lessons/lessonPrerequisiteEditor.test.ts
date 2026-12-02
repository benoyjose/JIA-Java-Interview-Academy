import { describe, expect, it } from "vitest";
import type { AdminLesson, PrerequisiteLesson } from "../../api/types";
import { mergePrerequisiteOptions, togglePrerequisiteSelection } from "./lessonPrerequisiteEditor";

describe("lesson prerequisite editor", () => {
  it("merges existing prerequisites with published choices and excludes the lesson itself", () => {
    const current: PrerequisiteLesson[] = [
      { id: "old", slug: "archived-basics", title: "Archived Basics" },
      { id: "self", slug: "current", title: "Current lesson" },
    ];
    const published: AdminLesson[] = [
      { id: "new", slug: "java-basics", title: "Java Basics", categorySlug: "java",
        status: "PUBLISHED", contentRevision: 1, publishedRevision: 1, draftRevision: null, updatedAt: "" },
      { id: "self", slug: "current", title: "Current lesson", categorySlug: "java",
        status: "PUBLISHED", contentRevision: 1, publishedRevision: 1, draftRevision: null, updatedAt: "" },
    ];

    expect(mergePrerequisiteOptions(current, published, "self")).toEqual([
      { id: "new", slug: "java-basics", title: "Java Basics" },
      { id: "old", slug: "archived-basics", title: "Archived Basics" },
    ]);
  });

  it("keeps selection unique when checked repeatedly and removes only the unchecked edge", () => {
    expect(togglePrerequisiteSelection(["a"], "b", true)).toEqual(["a", "b"]);
    expect(togglePrerequisiteSelection(["a", "b"], "b", true)).toEqual(["a", "b"]);
    expect(togglePrerequisiteSelection(["a", "b"], "a", false)).toEqual(["b"]);
  });
});
