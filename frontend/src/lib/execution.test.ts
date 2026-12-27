import { expect, it } from "vitest";
import type { ExecutionStatus, TestOutcome, TestResult } from "../api/types";
import { explainFailure, summarize } from "./execution";

const tests = (...outcomes: TestOutcome[]): TestResult[] =>
  outcomes.map((outcome, index) => ({ testName: `test${index}`, outcome, message: null }));
const completed = (...outcomes: TestOutcome[]) => summarize({ status: "COMPLETED", detail: null, tests: tests(...outcomes) }, null);

it("counts the tests", () => {
  expect(completed("PASSED")).toEqual({ passed: true, text: "1 of 1 test passed." });
  expect(completed("PASSED", "PASSED")).toEqual({ passed: true, text: "2 of 2 tests passed." });
  expect(completed("PASSED", "FAILED")).toEqual({ problem: "1 of 2 tests failed.", text: "It may show a bug in your code." });
  expect(completed("FAILED", "FAILED").text).toBe("They may show bugs in your code.");
});

it("does not blame the code for a test that is written incorrectly", () => {
  expect(completed("PASSED", "BROKEN")).toEqual({
    problem: "1 of 2 tests failed.",
    text: "The test itself is written incorrectly, not your code.",
  });
  expect(completed("FAILED", "BROKEN", "BROKEN")).toEqual({
    problem: "1 of 3 tests failed.",
    text: "It may show a bug in your code. 2 other tests are written incorrectly.",
  });
  expect(explainFailure({ testName: "a", outcome: "BROKEN", message: null })).toBe("The test itself is written incorrectly.");
});

it("ends every reason as a sentence", () => {
  const failed = (message: string) => explainFailure({ testName: "a", outcome: "FAILED", message });
  expect(failed("Expected 2, but got 1.")).toBe("Expected 2, but got 1. This may be a bug in your code.");
  expect(failed("The code threw IOException: no file")).toBe("The code threw IOException: no file. This may be a bug in your code.");
});

it.each<[ExecutionStatus, string | null, string]>([
  ["NEEDS_OTHER_CODE", "Price, Tax", "Not run: this file needs Price, Tax, which is not in it."],
  ["CODE_DOES_NOT_COMPILE", "line 3: ';' expected", "Not run: the pasted code does not compile (line 3: ';' expected)."],
  ["TEST_DOES_NOT_COMPILE", null, "Not run: the generated tests do not compile."],
  ["NO_TESTS", null, "Not run: no tests were found"],
  ["TIMED_OUT", null, "Stopped: the tests took longer than 20 seconds."],
  ["CRASHED", null, "Stopped: the tests ended without a result."],
])("explains %s", (status, detail, text) => {
  expect(summarize({ status, detail, tests: [] }, null).text).toContain(text);
});

it("says what happened to incorrect tests", () => {
  const passed = { status: "COMPLETED" as const, detail: null, tests: tests("PASSED") };
  expect(summarize(passed, "REPAIRED")).toEqual({
    passed: true,
    text: "1 of 1 test passed. Incorrect tests were fixed automatically.",
  });
  expect(summarize({ ...passed, tests: tests("BROKEN") }, "FAILED").text).toMatch(/not your code\. An automatic fix did not work\.$/);
  expect(summarize(passed, "STARTED").text).toBe("1 of 1 test passed.");
});
