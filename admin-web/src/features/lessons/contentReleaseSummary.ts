import type { ContentRelease } from "../../api/types";

export type ContentReleaseSummary = {
  version: number;
  lessonCount: number;
  totalBytes: number | null;
  sizeLabel: string;
};

/** Show package size only when every manifest item reports a valid UTF-8 byte count. */
export function summarizeContentRelease(release: ContentRelease): ContentReleaseSummary {
  const sizes = release.items.map(item => item.byteSize);
  const hasCompleteSizes = sizes.every(size => Number.isSafeInteger(size) && (size ?? 0) > 0);
  const totalBytes = hasCompleteSizes
    ? sizes.reduce<number>((total, size) => total + (size as number), 0)
    : null;
  return {
    version: release.version,
    lessonCount: release.items.length,
    totalBytes,
    sizeLabel: totalBytes === null ? "size unavailable" : `${(totalBytes / (1024 * 1024)).toFixed(1)} MiB`,
  };
}
