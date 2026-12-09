import type { ContentRelease } from "../../api/types";

export type ContentReleaseSummary = {
  version: number;
  lessonCount: number;
  totalBytes: number | null;
  sizeLabel: string;
  validChecksumCount: number;
  invalidChecksumCount: number;
  invalidByteSizeCount: number;
  integrityLabel: string;
};

/** Summarize release size and independently validate manifest evidence for administrator visibility. */
export function summarizeContentRelease(release: ContentRelease): ContentReleaseSummary {
  const sizes = release.items.map(item => item.byteSize);
  const hasCompleteSizes = sizes.every(size => Number.isSafeInteger(size) && (size ?? 0) > 0);
  let totalBytes: number | null = null;
  if (hasCompleteSizes) {
    let total = 0;
    for (const size of sizes) {
      const next = total + (size as number);
      if (!Number.isSafeInteger(next)) { total = Number.NaN; break; }
      total = next;
    }
    if (Number.isSafeInteger(total)) totalBytes = total;
  }
  const validChecksumCount = release.items.filter(item =>
    typeof item.checksum === "string" && /^[a-f0-9]{64}$/i.test(item.checksum),
  ).length;
  const invalidChecksumCount = release.items.length - validChecksumCount;
  const invalidByteSizeCount = sizes.filter(size =>
    size !== undefined && size !== null && (!Number.isSafeInteger(size) || size <= 0),
  ).length;
  const issueCount = invalidChecksumCount + invalidByteSizeCount;
  return {
    version: release.version, lessonCount: release.items.length, totalBytes,
    sizeLabel: totalBytes === null ? "size unavailable" : (totalBytes / (1024 * 1024)).toFixed(1) + " MiB",
    validChecksumCount, invalidChecksumCount, invalidByteSizeCount,
    integrityLabel: issueCount === 0 ? validChecksumCount + "/" + release.items.length + " checksums valid"
      : issueCount + " manifest integrity issue(s)",
  };
}