import test from "node:test";
import assert from "node:assert/strict";
import { parseJobSearchParams, jobPageRange } from "../lib/recruitment/job-search";
import {
  readJob,
  readApplication,
  readMessage,
} from "../lib/recruitment/validation";
test("job posts validate lengths, salary and acknowledgement without trusting supplied owner", () => {
  const f = new FormData();
  for (const [k, v] of Object.entries({
    title: "Engineer",
    company: "Test organization",
    location: "Addis Ababa",
    work_type: "Contract",
    description:
      "A legitimate role description with enough detail for applicants.",
    requirements: "Relevant engineering experience",
    salary_min: "100",
    salary_max: "500",
    posting_acknowledgement: "yes",
    employer_id: "attacker",
  }))
    f.set(k, v);
  assert.ok(readJob(f));
  assert.ok(!("employer_id" in readJob(f)!));
  f.set("salary_max", "50");
  assert.equal(readJob(f), null);
  f.set("salary_max", "500");
  f.delete("posting_acknowledgement");
  assert.equal(readJob(f), null);
});
test("application sharing and message validation reject invalid ids and overlong content", () => {
  const f = new FormData();
  f.set("job_id", "1");
  f.set("cover_note", "This is a thoughtful application note.");
  f.set("share_profile", "yes");
  assert.equal(readApplication(f), null);
  f.set("job_id", "36c7a54e-88d8-4fc0-aa91-11582cae249f");
  assert.ok(readApplication(f));
  f.delete("share_profile");
  assert.equal(readApplication(f), null);
  f.set("application_id", "36c7a54e-88d8-4fc0-aa91-11582cae249f");
  f.set("body", "   ");
  assert.equal(readMessage(f), null);
  f.set("body", "x".repeat(4001));
  assert.equal(readMessage(f), null);
  f.set("body", "Thanks for your application.");
  assert.ok(readMessage(f));
});

test("jobs search normalizes repeated, invalid and out-of-range URL parameters", () => {
  assert.deepEqual(parseJobSearchParams({ q: ["developer", "engineer"], type: "not-a-type", sort: "random", page: "1abc" }), {
    q: "", location: "", company: "", type: "", sort: "newest", page: 1
  });
  assert.deepEqual(parseJobSearchParams({ q: "  Developer  ", location: " Addis Ababa ", company: " Sera ", type: "Contract", sort: "oldest", page: "2000" }), {
    q: "Developer", location: "Addis Ababa", company: "Sera", type: "Contract", sort: "oldest", page: 1000
  });
  assert.equal(parseJobSearchParams({ page: "-1" }).page, 1);
  assert.equal(parseJobSearchParams({ page: "0" }).page, 1);
  assert.equal(parseJobSearchParams({ q: "a".repeat(120) }).q.length, 100);
});

test("jobs pagination uses inclusive 20-row ranges without overlap", () => {
  assert.deepEqual(jobPageRange(1), { from: 0, to: 19 });
  assert.deepEqual(jobPageRange(2), { from: 20, to: 39 });
  assert.deepEqual(jobPageRange(1000), { from: 19980, to: 19999 });
  assert.deepEqual(jobPageRange(NaN), { from: 0, to: 19 });
});
