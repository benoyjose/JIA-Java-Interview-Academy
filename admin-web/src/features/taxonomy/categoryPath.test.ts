import { describe, expect, it } from "vitest";
import type { CategoryItem } from "../../api/types";
import { getCategoryPath } from "./categoryPath";

const category = (id: string, name: string, parentId: string | null): CategoryItem => ({
  id, technologyId: "tech", technologySlug: "java", parentId, parentSlug: null,
  slug: id, name, sortOrder: 0, status: "ACTIVE", lessonCount: 0, questionCount: 0,
});

describe("getCategoryPath", () => {
  it("returns a root-to-leaf path for nested categories", () => {
    expect(getCategoryPath([
      category("jvm", "JVM", "java"),
      category("java", "Java", null),
      category("gc", "Garbage Collection", "jvm"),
    ], "gc")).toEqual(["Java", "JVM", "Garbage Collection"]);
  });

  it("returns the category name when it is a root", () => {
    expect(getCategoryPath([category("java", "Java", null)], "java")).toEqual(["Java"]);
  });

  it("marks missing parent references without dropping the category", () => {
    expect(getCategoryPath([category("jvm", "JVM", "missing")], "jvm"))
      .toEqual(["[missing parent]", "JVM"]);
  });

  it("terminates safely when imported taxonomy contains a parent cycle", () => {
    expect(getCategoryPath([
      category("a", "A", "b"),
      category("b", "B", "a"),
    ], "a")).toEqual(["[cycle]", "B", "A"]);
  });

  it("returns an empty path for an unknown category", () => {
    expect(getCategoryPath([], "unknown")).toEqual([]);
  });
});
