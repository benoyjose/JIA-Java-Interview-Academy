import type { CategoryItem } from "../../api/types";

export type TaxonomySummary = {
  totalCategories: number;
  activeCategories: number;
  archivedCategories: number;
  lessonCount: number;
  questionCount: number;
  emptyCategories: number;
};

/** Aggregates the selected technology's category-level content counts without double counting descendants. */
export function summarizeTaxonomy(categories: CategoryItem[]): TaxonomySummary {
  return categories.reduce<TaxonomySummary>((summary, category) => {
    summary.totalCategories += 1;
    if (category.status === "ARCHIVED") summary.archivedCategories += 1;
    else summary.activeCategories += 1;
    summary.lessonCount += Math.max(0, category.lessonCount || 0);
    summary.questionCount += Math.max(0, category.questionCount || 0);
    if ((category.lessonCount || 0) === 0 && (category.questionCount || 0) === 0) summary.emptyCategories += 1;
    return summary;
  }, { totalCategories: 0, activeCategories: 0, archivedCategories: 0, lessonCount: 0, questionCount: 0, emptyCategories: 0 });
}
