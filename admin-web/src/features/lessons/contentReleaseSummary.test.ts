import { describe, expect, it } from "vitest";
import { summarizeContentRelease } from "./contentReleaseSummary";

describe("content release summary", () => {
  it("reports lesson count, aggregate UTF-8 size and checksum coverage", () => {
    expect(summarizeContentRelease({ version: 4, createdAt: "2026-12-03T00:00:00Z", items: [
      { id: "1", slug: "java", title: "Java", contentRevision: 2, checksum: "a".repeat(64), byteSize: 1024 * 1024 },
      { id: "2", slug: "spring", title: "Spring", contentRevision: 3, checksum: "b".repeat(64), byteSize: 512 * 1024 },
    ] })).toEqual({ version: 4, lessonCount: 2, totalBytes: 1572864, sizeLabel: "1.5 MiB",
      validChecksumCount: 2, invalidChecksumCount: 0, invalidByteSizeCount: 0, integrityLabel: "2/2 checksums valid" });
  });
  it("does not report an inexact aggregate when byte counts overflow safe integers", () => {
    expect(summarizeContentRelease({ version: 5, createdAt: "2026-12-03T00:00:00Z", items: [
      { id: "1", slug: "java", title: "Java", contentRevision: 1, checksum: "a".repeat(64), byteSize: Number.MAX_SAFE_INTEGER },
      { id: "2", slug: "spring", title: "Spring", contentRevision: 1, checksum: "b".repeat(64), byteSize: 1 },
    ] })).toMatchObject({ lessonCount: 2, totalBytes: null, sizeLabel: "size unavailable" });
  });
  it("does not present a misleading partial size for legacy manifests", () => {
    expect(summarizeContentRelease({ version: 2, createdAt: "2026-12-03T00:00:00Z", items: [
      { id: "1", slug: "java", title: "Java", contentRevision: 1, checksum: "c".repeat(64) },
    ] })).toMatchObject({ lessonCount: 1, totalBytes: null, sizeLabel: "size unavailable", validChecksumCount: 1, invalidChecksumCount: 0 });
  });
  it("flags malformed checksums and explicitly invalid byte sizes", () => {
    expect(summarizeContentRelease({ version: 6, createdAt: "2026-12-03T00:00:00Z", items: [
      { id: "1", slug: "java", title: "Java", contentRevision: 1, checksum: "bad", byteSize: 0 },
      { id: "2", slug: "spring", title: "Spring", contentRevision: 1, checksum: "d".repeat(64), byteSize: -1 },
      { id: "3", slug: "kafka", title: "Kafka", contentRevision: 1, checksum: "e".repeat(64), byteSize: 10 },
    ] })).toMatchObject({ validChecksumCount: 2, invalidChecksumCount: 1, invalidByteSizeCount: 2, integrityLabel: "3 manifest integrity issue(s)" });
  });
  it("flags a missing checksum instead of treating the manifest as verified", () => {
    expect(summarizeContentRelease({ version: 7, createdAt: "2026-12-03T00:00:00Z", items: [
      { id: "1", slug: "java", title: "Java", contentRevision: 1, checksum: "" },
    ] })).toMatchObject({ validChecksumCount: 0, invalidChecksumCount: 1, integrityLabel: "1 manifest integrity issue(s)" });
  });
});