import type { CategoryItem } from "../../api/types";

export type CategoryTreeRow = { item: CategoryItem; depth: number; hasChildren: boolean };

/** Sorts categories into a stable parent-first tree and retains ancestor context for filters. */
export function buildCategoryTree(
  categories: CategoryItem[],
  searchText = "",
  status = "ALL",
  collapsedIds: ReadonlySet<string> = new Set(),
): CategoryTreeRow[] {
  const query = searchText.trim().toLocaleLowerCase();
  const byId = new Map(categories.map(item => [item.id, item]));
  const children = new Map<string | null, CategoryItem[]>();
  for (const item of categories) {
    const parent = item.parentId && byId.has(item.parentId) ? item.parentId : null;
    const bucket = children.get(parent) ?? [];
    bucket.push(item);
    children.set(parent, bucket);
  }
  const compare = (a: CategoryItem, b: CategoryItem) =>
    a.sortOrder - b.sortOrder || a.name.localeCompare(b.name) || a.id.localeCompare(b.id);
  for (const bucket of children.values()) bucket.sort(compare);

  const matches = (item: CategoryItem) =>
    (status === "ALL" || item.status === status)
    && (!query || [item.name, item.slug, item.status].some(value => value.toLocaleLowerCase().includes(query)));
  const included = new Set<string>();
  function includeAncestors(item: CategoryItem) {
    if (included.has(item.id)) return;
    included.add(item.id);
    if (item.parentId && byId.has(item.parentId)) includeAncestors(byId.get(item.parentId)!);
  }
  for (const item of categories) if (matches(item)) includeAncestors(item);

  const rows: CategoryTreeRow[] = [];
  function visit(parentId: string | null, depth: number) {
    for (const item of children.get(parentId) ?? []) {
      if (included.has(item.id)) {
        rows.push({ item, depth, hasChildren: (children.get(item.id)?.length ?? 0) > 0 });
        // Active filters always reveal matching descendants and their ancestor context.
        if (query || status !== "ALL" || !collapsedIds.has(item.id)) visit(item.id, depth + 1);
      }
    }
  }
  visit(null, 0);
  return rows;
}


export type TaxonomyIntegrity = { missingParentIds: string[]; cycleIds: string[]; duplicateSlugs: string[] };

/** Finds hierarchy defects before editors rely on the displayed curriculum tree. */
export function analyzeTaxonomyIntegrity(categories: CategoryItem[]): TaxonomyIntegrity {
  const ids = new Set(categories.map(item => item.id));
  const missingParentIds = [...new Set(categories.filter(item => item.parentId !== null && !ids.has(item.parentId)).map(item => item.id))].sort();
  const slugGroups = new Map<string, string[]>();
  for (const item of categories) {
    const key = item.slug.trim().toLocaleLowerCase();
    const group = slugGroups.get(key) ?? [];
    group.push(item.id);
    slugGroups.set(key, group);
  }
  const duplicateSlugs = [...slugGroups.values()].filter(group => group.length > 1).flat().sort();
  const state = new Map<string, 0 | 1 | 2>();
  const stack: string[] = [];
  const cycleIds = new Set<string>();
  const byId = new Map(categories.map(item => [item.id, item]));
  function visit(id: string) {
    const current = state.get(id) ?? 0;
    if (current === 2) return;
    if (current === 1) {
      const start = stack.lastIndexOf(id);
      for (const cycleId of stack.slice(start)) cycleIds.add(cycleId);
      return;
    }
    state.set(id, 1);
    stack.push(id);
    const parentId = byId.get(id)?.parentId;
    if (parentId && byId.has(parentId)) visit(parentId);
    stack.pop();
    state.set(id, 2);
  }
  for (const item of categories) visit(item.id);
  return { missingParentIds, cycleIds: [...cycleIds].sort(), duplicateSlugs };
}


/** Returns the stable set of category IDs that own at least one child row. */
export function getCategoryBranchIds(categories: CategoryItem[]): string[] {
  const ids = new Set(categories.map(item => item.id));
  return [...new Set(categories.map(item => item.parentId).filter((id): id is string => id !== null && ids.has(id)))].sort();
}
