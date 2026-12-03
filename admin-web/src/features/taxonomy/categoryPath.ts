import type { CategoryItem } from "../../api/types";

/**
 * Builds a root-to-leaf breadcrumb for a category. Missing parents and cycles are
 * reported as incomplete paths instead of causing an infinite traversal.
 */
export function getCategoryPath(
  categories: CategoryItem[],
  categoryId: string,
): string[] {
  const byId = new Map(categories.map((category) => [category.id, category]));
  const path: string[] = [];
  const visited = new Set<string>();
  let current = byId.get(categoryId);

  while (current) {
    if (visited.has(current.id)) {
      path.unshift("[cycle]");
      break;
    }
    visited.add(current.id);
    path.unshift(current.name);
    if (!current.parentId) break;

    const parent = byId.get(current.parentId);
    if (!parent) {
      path.unshift("[missing parent]");
      break;
    }
    current = parent;
  }

  return path;
}
