import fs from "node:fs";
import { fileURLToPath } from "node:url";
// Resolve repo-relative paths from the repository root, not the caller CWD.
process.chdir(fileURLToPath(new URL("..", import.meta.url)));

const file = "docs/api/BACKEND_PARITY_MATRIX.md";
const text = fs.readFileSync(file, "utf8");
const rows = [...text.matchAll(/^\| ([^|]+) \| ([^|]+) \| ([^|]+) \| ([^|]+) \| ([^|]+) \|$/gm)]
  .map((match) => match.slice(1).map((cell) => cell.trim()));

const header = ["Capability", "Contract / route family", "Spring Boot evidence", "Laravel evidence", "Policy / follow-up"];
if (!text.includes(header.join(" | "))) {
  console.error("Parity matrix is missing its canonical table header.");
  process.exit(1);
}
const data = rows.filter((row) => row[0] !== "Capability" && !row.every((cell) => /^-+$/.test(cell)));
if (data.length < 8) {
  console.error("Parity matrix unexpectedly contains fewer than eight capability rows.");
  process.exit(1);
}
const names = new Set();
const errors = [];
for (const [capability, contract, spring, laravel, policy] of data) {
  if (!capability || !contract || !spring || !laravel || !policy) {
    errors.push("Every matrix row must populate all five columns.");
  }
  if (names.has(capability)) errors.push("Duplicate capability row: " + capability);
  names.add(capability);
  if (!/Parity-required|Spring-first|Gap/.test(policy)) {
    errors.push("Capability policy must state Parity-required, Spring-first, or Gap: " + capability);
  }
}
const progressRow = data.find((row) => row[0] === "Progress event ledger and reconciliation");
if (!progressRow || !progressRow[1].includes("/me/progress-events/batch")
    || !progressRow[1].includes("/me/progress-sync/batch")
    || !/Gap/.test(progressRow[4]) || !progressRow[4].includes("#226")) {
  errors.push("Progress event ledger must disclose the Spring/Laravel contract gap and link #226.");
}
const learnerSyncRow = data.find((row) => row[0] === "Learner progress snapshots and legacy sync");
if (!learnerSyncRow || !/Gap/.test(learnerSyncRow[4])
    || !learnerSyncRow[4].includes("#189") || !learnerSyncRow[4].includes("#244")) {
  errors.push("Learner progress sync must remain marked as a gap until receipt and reconciliation parity is demonstrated.");
}
const studyPlanRow = data.find((row) => row[0] === "Study plan and commitment");
if (!studyPlanRow || !/Gap/.test(studyPlanRow[4]) || !studyPlanRow[4].includes("#226")) {
  errors.push("Study plan parity must not be claimed without equivalent behavior tests.");
}

if (errors.length) {
  for (const error of errors) console.error(error);
  process.exit(1);
}
console.log("Validated " + data.length + " backend parity matrix capabilities.");
