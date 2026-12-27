import type { RepairStatus, TestExecution, TestResult } from "../api/types";

export const NOT_RUN = "These tests have not been run. Check them in your project.";

export interface ExecutionSummary {
  /** Set only when a test did not pass. */
  problem?: string;
  /** True only when every test passed. */
  passed?: boolean;
  text: string;
}

/** One line about a finished run and its repair. */
export function summarize(execution: TestExecution, repair: RepairStatus | null): ExecutionSummary {
  const summary = describe(execution);
  if (repair === "REPAIRED") return { ...summary, text: `${summary.text} Incorrect tests were fixed automatically.` };
  if (repair === "FAILED") return { ...summary, text: `${summary.text} An automatic fix did not work.` };
  return summary;
}

function describe({ status, detail, tests }: TestExecution): ExecutionSummary {
  switch (status) {
    case "COMPLETED":
      return summarizeTests(tests);
    case "NEEDS_OTHER_CODE":
      return { text: `Not run: this file needs ${detail ?? "other code"}, which is not in it. Check the tests in your project.` };
    case "CODE_DOES_NOT_COMPILE":
      return { text: `Not run: the pasted code does not compile${inBrackets(detail)}.` };
    case "TEST_DOES_NOT_COMPILE":
      return { text: `Not run: the generated tests do not compile${inBrackets(detail)}. Generate them again.` };
    case "NO_TESTS":
      return { text: "Not run: no tests were found in the generated code. Generate them again." };
    case "TIMED_OUT":
      return { text: "Stopped: the tests took longer than 20 seconds. The code may contain an endless loop." };
    case "CRASHED":
      return { text: "Stopped: the tests ended without a result. The code may use too much memory or close the program." };
  }
}

/** The reason under a test that did not pass. */
export function explainFailure({ outcome, message }: TestResult): string {
  const reason = message ? `${asSentence(message)} ` : "";
  return outcome === "BROKEN" ? `${reason}The test itself is written incorrectly.` : `${reason}This may be a bug in your code.`;
}

function summarizeTests(tests: TestResult[]): ExecutionSummary {
  const failed = tests.filter((test) => test.outcome === "FAILED").length;
  const broken = tests.filter((test) => test.outcome === "BROKEN").length;
  const all = `${tests.length} ${tests.length === 1 ? "test" : "tests"}`;
  if (failed > 0) {
    const hint = failed === 1 ? "It may show a bug in your code." : "They may show bugs in your code.";
    const others = broken === 1 ? " 1 other test is written incorrectly." : ` ${broken} other tests are written incorrectly.`;
    return { problem: `${failed} of ${all} failed.`, text: broken > 0 ? hint + others : hint };
  }
  if (broken > 0) {
    const text = broken === 1 ? "The test itself is written incorrectly, not your code." : "The tests themselves are written incorrectly, not your code.";
    return { problem: `${broken} of ${all} failed.`, text };
  }
  return { passed: true, text: `${tests.length} of ${all} passed.` };
}

function inBrackets(detail: string | null): string {
  return detail ? ` (${detail})` : "";
}

function asSentence(message: string): string {
  return /[.!?]$/.test(message) ? message : `${message}.`;
}
