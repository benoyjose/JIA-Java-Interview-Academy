import { describe, expect, it } from "vitest";
import type { CategoryItem } from "../../api/types";
import { analyzeTaxonomyIntegrity, buildCategoryTree, getCategoryBranchIds } from "./categoryTree";

const item = (id: string, name: string, parentId: string | null, sortOrder = 0, status = "ACTIVE"): CategoryItem => ({
  id, name, parentId, parentSlug: null, technologyId: "t", technologySlug: "java",
  slug: name.toLowerCase(), sortOrder, status, lessonCount: 2, questionCount: 3,
});

describe("buildCategoryTree", () => {
  it("sorts parent-first and respects configured order", () => {
    const rows = buildCategoryTree([
      item("child", "Child", "root"),
      item("late", "Late", null, 9),
      item("root", "Root", null, 1),
      item("early", "Early", null, 0),
    ]);
    expect(rows.map(row => [row.item.id, row.depth])).toEqual([
      ["early", 0], ["root", 0], ["child", 1], ["late", 0],
    ]);
  });

  it("keeps ancestors when a descendant matches search", () => {
    const rows = buildCategoryTree([item("parent", "Java", null), item("child", "Streams", "parent")], "stream");
    expect(rows.map(row => row.item.id)).toEqual(["parent", "child"]);
  });

  it("applies status filter to matching nodes but preserves context ancestors", () => {
    const rows = buildCategoryTree([item("parent", "Java", null), item("child", "Archived", "parent", 0, "ARCHIVED")], "", "ARCHIVED");
    expect(rows.map(row => row.item.id)).toEqual(["parent", "child"]);
  });

  it("collapses descendants while retaining the parent row", () => {
    const categories = [
      item("root", "Java", null),
      item("child", "Collections", "root"),
      item("grandchild", "HashMap", "child"),
      item("sibling", "Spring", null),
    ];
    const rows = buildCategoryTree(categories, "", "ALL", new Set(["root"]));
    expect(rows.map(row => row.item.id)).toEqual(["root", "sibling"]);
    expect(rows[0].hasChildren).toBe(true);
    expect(rows[1].hasChildren).toBe(false);
  });

  it("ignores collapsed state while filters need to reveal matching descendants", () => {
    const categories = [item("root", "Java", null), item("child", "Collections", "root")];
    const rows = buildCategoryTree(categories, "collections", "ALL", new Set(["root"]));
    expect(rows.map(row => row.item.id)).toEqual(["root", "child"]);
  });
});


describe("getCategoryBranchIds", () => {
  it("returns only parent categories in stable order and ignores dangling parent references", () => {
    expect(getCategoryBranchIds([
      item("child-z", "Child Z", "z-parent"), item("z-parent", "Z parent", null),
      item("child-a", "Child A", "a-parent"), item("a-parent", "A parent", null),
      item("orphan", "Orphan", "missing"),
    ])).toEqual(["a-parent", "z-parent"]);
  });
  it("returns an empty list for a flat taxonomy", () => {
    expect(getCategoryBranchIds([item("one", "One", null), item("two", "Two", null)])).toEqual([]);
  });
});

describe("analyzeTaxonomyIntegrity", () => {
  it("reports missing parents, parent cycles and duplicate slugs deterministically", () => {
    const categories = [
      { ...item("orphan", "Orphan", "missing") },
      { ...item("cycle-a", "Cycle A", "cycle-b") },
      { ...item("cycle-b", "Cycle B", "cycle-a") },
      { ...item("dup-a", "Duplicate A", null), slug: "same-slug" },
      { ...item("dup-b", "Duplicate B", null), slug: "same-slug" },
    ];
    expect(analyzeTaxonomyIntegrity(categories)).toEqual({
      missingParentIds: ["orphan"], cycleIds: ["cycle-a", "cycle-b"], duplicateSlugs: ["dup-a", "dup-b"],
    });
  });

  it("returns no warnings for a valid hierarchy", () => {
    expect(analyzeTaxonomyIntegrity([item("root", "Java", null), item("child", "Streams", "root")]))
      .toEqual({ missingParentIds: [], cycleIds: [], duplicateSlugs: [] });
  });
});
