export type DependencyIssue = { lessonId: string; dependencyId: string; reason: "missing" | "self" | "duplicate" | "cycle" };

export function validateCurriculumDependencies(graph: Record<string, string[]>): DependencyIssue[] {
  const issues: DependencyIssue[] = [];
  for (const [lessonId, dependencies] of Object.entries(graph)) {
    const seen = new Set<string>();
    for (const dependencyId of dependencies) {
      if (seen.has(dependencyId)) { issues.push({ lessonId, dependencyId, reason: "duplicate" }); continue; }
      seen.add(dependencyId);
      if (dependencyId === lessonId) issues.push({ lessonId, dependencyId, reason: "self" });
      else if (!(dependencyId in graph)) issues.push({ lessonId, dependencyId, reason: "missing" });
    }
  }
  const visiting = new Set<string>(), visited = new Set<string>();
  const visit = (node: string, stack: string[]) => {
    if (visiting.has(node)) {
      const from = stack[stack.length - 1];
      if (from) issues.push({ lessonId: from, dependencyId: node, reason: "cycle" });
      return;
    }
    if (visited.has(node)) return;
    visiting.add(node);
    for (const dep of graph[node] ?? []) if (dep in graph) visit(dep, [...stack, node]);
    visiting.delete(node); visited.add(node);
  };
  for (const node of Object.keys(graph)) visit(node, []);
  return issues;
}

/** Returns a stable prerequisite-first lesson order, or null when the graph is invalid. */
export function getCurriculumSequence(graph: Record<string, string[]>): string[] | null {
  if (validateCurriculumDependencies(graph).length > 0) return null;
  const indegree = new Map<string, number>();
  const dependents = new Map<string, string[]>();
  for (const lessonId of Object.keys(graph)) {
    indegree.set(lessonId, graph[lessonId].length);
    for (const prerequisiteId of graph[lessonId]) {
      dependents.set(prerequisiteId, [...(dependents.get(prerequisiteId) ?? []), lessonId]);
    }
  }
  // Sorting each ready batch makes output independent of object/edge insertion order.
  const ready = [...indegree].filter(([, degree]) => degree === 0).map(([id]) => id).sort();
  const sequence: string[] = [];
  while (ready.length > 0) {
    const current = ready.shift()!;
    sequence.push(current);
    for (const dependent of (dependents.get(current) ?? []).sort()) {
      const next = indegree.get(dependent)! - 1;
      indegree.set(dependent, next);
      if (next === 0) {
        ready.push(dependent);
        ready.sort();
      }
    }
  }
  return sequence.length === Object.keys(graph).length ? sequence : null;
}


/** Groups lessons into parallel learning levels, with every prerequisite in an earlier level. */
export function getCurriculumLearningLevels(graph: Record<string, string[]>): string[][] | null {
  if (validateCurriculumDependencies(graph).length > 0) return null;
  const remaining = new Map(Object.entries(graph).map(([id, prerequisites]) => [id, prerequisites.length]));
  const dependents = new Map<string, string[]>();
  for (const [lessonId, prerequisites] of Object.entries(graph)) {
    for (const prerequisite of prerequisites) {
      dependents.set(prerequisite, [...(dependents.get(prerequisite) ?? []), lessonId]);
    }
  }
  let ready = [...remaining].filter(([, count]) => count === 0).map(([id]) => id).sort();
  const levels: string[][] = [];
  let visited = 0;
  while (ready.length > 0) {
    const level = ready;
    levels.push(level);
    visited += level.length;
    const next = new Set<string>();
    for (const completed of level) {
      for (const dependent of dependents.get(completed) ?? []) {
        const count = remaining.get(dependent)! - 1;
        remaining.set(dependent, count);
        if (count === 0) next.add(dependent);
      }
    }
    ready = [...next].sort();
  }
  return visited === remaining.size ? levels : null;
}


export type CurriculumSequenceRow = {
  position: number;
  level: number;
  lessonId: string;
  prerequisites: string[];
};

/** Produces deterministic export rows without mutating the source dependency graph. */
export function getCurriculumSequenceRows(
  graph: Record<string, string[]>
): CurriculumSequenceRow[] | null {
  const levels = getCurriculumLearningLevels(graph);
  if (levels === null) return null;
  return levels.flatMap((lessonIds, levelIndex) =>
    lessonIds.map((lessonId) => ({
      position: 0,
      level: levelIndex + 1,
      lessonId,
      prerequisites: [...graph[lessonId]].sort(),
    }))
  ).map((row, index) => ({ ...row, position: index + 1 }));
}
