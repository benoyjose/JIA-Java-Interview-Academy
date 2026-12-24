import fs from "node:fs";
import path from "node:path";
import { fileURLToPath } from "node:url";
// Resolve repo-relative paths from the repository root, not the caller CWD.
process.chdir(fileURLToPath(new URL("..", import.meta.url)));

const root = "content/drafts";
const allowedQuestionFields = new Set([
  "categorySlug", "slug", "questionType", "difficulty", "prompt", "options",
  "answer", "explanation", "hint", "provenance", "changeNote",
]);
const difficulties = new Set(["BEGINNER", "NOVICE", "PROFESSIONAL", "EXPERT"]);
const questionTypes = new Set(["SINGLE_SELECT", "MULTI_SELECT", "TRUE_FALSE"]);
const sourceTypes = new Set(["USER_ORIGINAL", "ADMIN_AUTHORED", "EXTERNAL_REFERENCE"]);

function fail(file, index, message) {
  const location = index === null ? file : file + " question[" + index + "]";
  throw new Error(location + ": " + message);
}

function listJsonFiles(directory) {
  if (!fs.existsSync(directory)) return [];
  return fs.readdirSync(directory, { withFileTypes: true }).flatMap((entry) => {
    const resolved = path.join(directory, entry.name);
    return entry.isDirectory() ? listJsonFiles(resolved)
      : entry.isFile() && entry.name.endsWith(".json") ? [resolved] : [];
  }).sort();
}

const files = listJsonFiles(root);
if (files.length === 0) throw new Error("No question draft JSON files found under " + root);

const seenKeys = new Set();
const totals = { files: files.length, questions: 0, byDifficulty: {}, byType: {} };

for (const file of files) {
  let batch;
  try {
    batch = JSON.parse(fs.readFileSync(file, "utf8"));
  } catch (error) {
    fail(file, null, "invalid JSON: " + error.message);
  }

  if (!batch || typeof batch !== "object" || Array.isArray(batch)
      || batch.formatVersion !== 1 || !Array.isArray(batch.questions)
      || batch.questions.length < 1 || batch.questions.length > 100) {
    fail(file, null, "expected formatVersion 1 and between 1 and 100 questions");
  }
  const unknownBatchFields = Object.keys(batch).filter((key) => !["formatVersion", "questions"].includes(key));
  if (unknownBatchFields.length) fail(file, null, "unknown batch fields: " + unknownBatchFields.join(", "));

  const batchKeys = new Set();
  batch.questions.forEach((question, index) => {
    if (!question || typeof question !== "object" || Array.isArray(question)) {
      fail(file, index, "question must be an object");
    }
    const unknownFields = Object.keys(question).filter((key) => !allowedQuestionFields.has(key));
    if (unknownFields.length) fail(file, index, "unknown fields: " + unknownFields.join(", "));

    for (const field of ["categorySlug", "slug", "questionType", "difficulty", "prompt",
      "options", "answer", "explanation", "provenance", "changeNote"]) {
      if (!(field in question)) fail(file, index, "missing required field: " + field);
    }
    if (typeof question.categorySlug !== "string" || !/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(question.categorySlug)) {
      fail(file, index, "categorySlug must be a lowercase kebab-case identifier");
    }
    if (typeof question.slug !== "string" || !/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(question.slug)) {
      fail(file, index, "slug must be a lowercase kebab-case identifier");
    }
    const stableKey = question.categorySlug + "/" + question.slug;
    if (batchKeys.has(stableKey) || seenKeys.has(stableKey)) {
      fail(file, index, "duplicate categorySlug + slug: " + stableKey);
    }
    batchKeys.add(stableKey);

    if (!questionTypes.has(question.questionType)) fail(file, index, "unsupported questionType");
    if (!difficulties.has(question.difficulty)) fail(file, index, "unsupported difficulty");
    if (!question.prompt || typeof question.prompt.text !== "string" || !question.prompt.text.trim()) {
      fail(file, index, "prompt.text must be non-blank");
    }
    if (!Array.isArray(question.options) || question.options.length < 2) {
      fail(file, index, "at least two options are required");
    }
    const optionValues = question.options.map((option) => option?.value);
    if (question.options.some((option) => !option || typeof option.value !== "string"
        || !option.value.trim() || typeof option.label !== "string" || !option.label.trim())) {
      fail(file, index, "every option requires non-blank string value and label");
    }
    if (new Set(optionValues).size !== optionValues.length) fail(file, index, "option values must be unique");

    const correct = question.answer?.correctValues;
    if (!Array.isArray(correct) || correct.length === 0
        || correct.some((value) => typeof value !== "string" || !optionValues.includes(value))
        || new Set(correct).size !== correct.length) {
      fail(file, index, "answer.correctValues must contain unique values present in options");
    }
    if (question.questionType === "SINGLE_SELECT" && correct.length !== 1) {
      fail(file, index, "SINGLE_SELECT requires exactly one correct value");
    }
    if (question.questionType === "MULTI_SELECT" && correct.length < 1) {
      fail(file, index, "MULTI_SELECT requires at least one correct value");
    }
    if (question.questionType === "TRUE_FALSE"
        && (optionValues.length !== 2 || new Set(optionValues).size !== 2
          || !optionValues.includes("true") || !optionValues.includes("false") || correct.length !== 1)) {
      fail(file, index, 'TRUE_FALSE requires exactly the "true" and "false" options and one correct value');
    }

    if (typeof question.explanation !== "string" || !question.explanation.trim()) {
      fail(file, index, "explanation must be non-blank");
    }
    if (question.hint !== undefined && (typeof question.hint !== "string" || !question.hint.trim())) {
      fail(file, index, "hint must be a non-blank string when supplied");
    }
    const provenance = question.provenance;
    if (!provenance || !sourceTypes.has(provenance.sourceType)
        || typeof provenance.sourceDescription !== "string" || !provenance.sourceDescription.trim()) {
      fail(file, index, "provenance requires a supported sourceType and sourceDescription");
    }
    if (provenance.sourceType === "EXTERNAL_REFERENCE"
        && (typeof provenance.attribution !== "string" || !provenance.attribution.trim())) {
      fail(file, index, "EXTERNAL_REFERENCE requires non-blank attribution");
    }
    if (provenance.sourceType !== "EXTERNAL_REFERENCE"
        && provenance.attribution !== null && provenance.attribution !== undefined
        && typeof provenance.attribution !== "string") {
      fail(file, index, "attribution must be a string or null");
    }
    if (typeof question.changeNote !== "string" || !question.changeNote.trim()) {
      fail(file, index, "changeNote must be non-blank");
    }

    seenKeys.add(stableKey);
    totals.questions += 1;
    totals.byDifficulty[question.difficulty] = (totals.byDifficulty[question.difficulty] ?? 0) + 1;
    totals.byType[question.questionType] = (totals.byType[question.questionType] ?? 0) + 1;
  });
}

console.log(JSON.stringify({
  ...totals,
  stableQuestionKeys: seenKeys.size,
  interpretation: "Draft import validation only. This does not submit for review, approve, or publish questions.",
}, null, 2));
