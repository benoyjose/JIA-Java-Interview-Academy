import fs from "node:fs";
import { fileURLToPath } from "node:url";
// Resolve repo-relative paths from the repository root, not the caller CWD.
process.chdir(fileURLToPath(new URL("..", import.meta.url)));

const lessons = [
  "docs/curriculum/advanced-java/01-java-memory-model-and-safe-publication.md",
  "docs/curriculum/advanced-java/02-collections-generics-and-streams.md",
  "docs/curriculum/advanced-java/03-jvm-internals-gc-and-performance.md",
  "docs/curriculum/spring/01-spring-container-boot-transactions-security.md",
  "docs/curriculum/persistence/01-jpa-hibernate-sql-and-data-engineering.md",
  "docs/curriculum/distributed-systems/01-microservices-resilience-consistency-and-sagas.md",
  "docs/curriculum/messaging/01-kafka-rabbitmq-event-driven-systems.md",
  "docs/curriculum/system-design/01-system-design-capacity-reliability-multiregion.md",
  "docs/curriculum/platform/01-docker-kubernetes-cloud-cicd-gitops.md",
  "docs/curriculum/operations/01-observability-security-incidents-engineering-leadership.md",
];

const checks = [
  ["draft status", /editorial status:\\s*draft|draft for technical review|status:\\s*draft/i],
  ["learning outcomes", /## learning outcomes|## outcomes/i],
  ["interview answer", /interview answer|spoken interview answer|interview-ready summary|repeatable interview framework/i],
  ["practice task", /exercises|hands-on scenarios|practice task|design exercise/i],
  ["senior-level assessment", /senior.*interview|architect.*interview|follow-up questions|interview case studies|interview questions and expected points|staff \/ principal interview questions/i],
  ["production/failure analysis", /production|incident|failure scenario|operational/i],
];

let failures = 0;
for (const file of lessons) {
  if (!fs.existsSync(file)) {
    console.error("Missing lesson: " + file);
    failures++;
    continue;
  }
  const content = fs.readFileSync(file, "utf8");
  const missing = checks.filter(([, pattern]) => !pattern.test(content)).map(([label]) => label);
  const references = (content.match(/https:\/\//g) ?? []).length;
  if (content.length < 8_000) missing.push("deep-content threshold (8,000 characters)");
  if (references < 2) missing.push("two independently verifiable source URLs");
  if (/TODO|TBD|lorem ipsum|replace this text/i.test(content)) missing.push("placeholder text");
  if (missing.length) {
    console.error(file + " failed release-structure checks: " + missing.join(", "));
    failures++;
  } else {
    console.log("PASS " + file + " (" + content.length + " chars; " + references + " source URLs)");
  }
}
if (failures) process.exit(1);
console.log("All " + lessons.length + " curriculum drafts pass structural/provenance checks. This is not technical review approval or publication authorization.");
