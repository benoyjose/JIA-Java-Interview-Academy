import { describe, expect, it } from "vitest";
import type { CategoryItem } from "../../api/types";
import { summarizeTaxonomy } from "./taxonomySummary";

const category = (id: string, status: string, lessonCount: number, questionCount: number): CategoryItem => ({
  id, technologyId: "tech", technologySlug: "java", parentId: null, parentSlug: null,
  slug: id, name: id, sortOrder: 0, status, lessonCount, questionCount,
});

describe("summarizeTaxonomy", () => {
  it("summarizes category status and content counts for the selected technology", () => {
    expect(summarizeTaxonomy([
      category("core", "ACTIVE", 4, 12),
      category("security", "ACTIVE", 0, 0),
      category("legacy", "ARCHIVED", 2, 1),
    ])).toEqual({
      totalCategories: 3, activeCategories: 2, archivedCategories: 1,
      lessonCount: 6, questionCount: 13, emptyCategories: 1,
    });
  });
  it("returns zeroed metrics for an empty selection and clamps invalid negative counts", () => {
    expect(summarizeTaxonomy([]).totalCategories).toBe(0);
    expect(summarizeTaxonomy([category("empty", "ACTIVE", -2, 0)]).lessonCount).toBe(0);
  });
});
