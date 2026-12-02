import type { AdminLesson, PrerequisiteLesson } from "../../api/types";

/** Merge current edges with the published candidate page, retaining older current edges. */
export function mergePrerequisiteOptions(
  current: PrerequisiteLesson[],
  published: AdminLesson[],
  lessonId: string,
): PrerequisiteLesson[] {
  const options = new Map<string, PrerequisiteLesson>();
  current.forEach(item => options.set(item.id, item));
  published.forEach(item => options.set(item.id, { id: item.id, slug: item.slug, title: item.title }));
  return [...options.values()]
    .filter(item => item.id !== lessonId)
    .sort((left, right) => left.title.localeCompare(right.title) || left.slug.localeCompare(right.slug));
}

export function togglePrerequisiteSelection(selectedIds: string[], id: string, checked: boolean): string[] {
  if (checked) return selectedIds.includes(id) ? selectedIds : [...selectedIds, id];
  return selectedIds.filter(selectedId => selectedId !== id);
}
