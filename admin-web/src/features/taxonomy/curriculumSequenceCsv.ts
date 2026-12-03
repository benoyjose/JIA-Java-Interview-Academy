import type { CurriculumSequenceRow } from "./curriculumDependencies";

function escapeCsvCell(value: string): string {
  return /[",\r\n]/.test(value) ? `"${value.replace(/"/g, '""')}"` : value;
}

/** Serializes validated curriculum sequence rows as RFC 4180-compatible CSV. */
export function serializeCurriculumSequenceCsv(rows: CurriculumSequenceRow[]): string {
  const header = ["position", "level", "lessonId", "prerequisites"];
  const lines = [header.join(",")];
  for (const row of rows) {
    lines.push([
      String(row.position),
      String(row.level),
      row.lessonId,
      row.prerequisites.join(";"),
    ].map(escapeCsvCell).join(","));
  }
  return lines.join("\r\n") + "\r\n";
}
