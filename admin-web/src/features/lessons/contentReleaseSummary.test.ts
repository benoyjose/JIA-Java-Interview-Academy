import { describe, expect, it } from "vitest";
import { summarizeContentRelease } from "./contentReleaseSummary";

describe("content release summary", () => {
  it("reports lesson count and aggregate UTF-8 package size", () => {
    expect(summarizeContentRelease({
      version: 4,
      createdAt: "2026-12-03T00:00:00Z",
      items: [
        { id: "1", slug: "java", title: "Java", contentRevision: 2, checksum: "a".repeat(64), byteSize: 1024 * 1024 },
        { id: "2", slug: "spring", title: "Spring", contentRevision: 3, checksum: "b".repeat(64), byteSize: 512 * 1024 },
      ],
    })).toEqual({ version: 4, lessonCount: 2, totalBytes: 1_572_864, sizeLabel: "1.5 MiB" });
  });

  it("does not report an inexact aggregate when byte counts overflow safe integers", () => {
    expect(summarizeContentRelease({
      version: 5,
      createdAt: "2026-12-03T00:00:00Z",
      items: [
        { id: "1", slug: "java", title: "Java", contentRevision: 1, checksum: "a".repeat(64), byteSize: Number.MAX_SAFE_INTEGER },
        { id: "2", slug: "spring", title: "Spring", contentRevision: 1, checksum: "b".repeat(64), byteSize: 1 },
      ],
    })).toMatchObject({ lessonCount: 2, totalBytes: null, sizeLabel: "size unavailable" });
  });

  it("does not present a misleading partial size for legacy manifests", () => {
    expect(summarizeContentRelease({
      version: 2,
      createdAt: "2026-12-03T00:00:00Z",
      items: [{ id: "1", slug: "java", title: "Java", contentRevision: 1, checksum: "c".repeat(64) }],
    })).toMatchObject({ lessonCount: 1, totalBytes: null, sizeLabel: "size unavailable" });
  });
});
