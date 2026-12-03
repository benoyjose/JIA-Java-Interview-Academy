import type { ContentRelease } from "../../api/types";

export type ContentReleaseSummary = {
  version: number;
  lessonCount: number;
  totalBytes: number | null;
  sizeLabel: string;
};

/**
 * Show package size only when every item has a valid byte count and the aggregate
 * remains an exactly representable JavaScript integer.
 */
export function summarizeContentRelease(release: ContentRelease): ContentReleaseSummary {
  const sizes = release.items.map(item => item.byteSize);
  const hasCompleteSizes = sizes.every(size => Number.isSafeInteger(size) && (size ?? 0) > 0);
  let totalBytes: number | null = null;

  if (hasCompleteSizes) {
    let total = 0;
    for (const size of sizes) {
      const next = total + (size as number);
      if (!Number.isSafeInteger(next)) {
        total = Number.NaN;
        break;
      }
      total = next;
    }
    if (Number.isSafeInteger(total)) totalBytes = total;
  }

  return {
    version: release.version,
    lessonCount: release.items.length,
    totalBytes,
    sizeLabel: totalBytes === null ? "size unavailable" : `${(totalBytes / (1024 * 1024)).toFixed(1)} MiB`,
  };
}
