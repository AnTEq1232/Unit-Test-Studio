/** The shapes returned by the backend. See the API section in CLAUDE.md. */

export type Framework = "JAVA_JUNIT5" | "TS_VITEST";

export type EdgeCaseCategory = "HAPPY_PATH" | "BOUNDARY" | "NULL_CHECK" | "EXCEPTION";

export interface EdgeCase {
  id: string;
  title: string;
  category: EdgeCaseCategory;
  description: string;
  /** Null, like failsIf, in runs saved before tests were explained one by one. */
  testName: string | null;
  failsIf: string | null;
}

/** COMPLETED means that the tests ran, even if some of them failed. */
export type ExecutionStatus =
  | "COMPLETED"
  | "NEEDS_OTHER_CODE"
  | "CODE_DOES_NOT_COMPILE"
  | "TEST_DOES_NOT_COMPILE"
  | "NO_TESTS"
  | "TIMED_OUT"
  | "CRASHED";

/** BROKEN is a test that is written incorrectly, so it says nothing about the code. */
export type TestOutcome = "PASSED" | "FAILED" | "BROKEN";

export interface TestResult {
  testName: string;
  outcome: TestOutcome;
  message: string | null;
}

export interface TestExecution {
  status: ExecutionStatus;
  detail: string | null;
  tests: TestResult[];
}

/** POSSIBLE means that the tests are written incorrectly and nobody has tried to repair them yet. */
export type RepairStatus = "POSSIBLE" | "STARTED" | "REPAIRED" | "FAILED";

export interface TestRunSummary {
  id: string;
  sourceName: string;
  sourceUrl: string | null;
  framework: Framework;
  createdAt: string;
}

export interface TestRun extends TestRunSummary {
  sourceCode: string;
  otherFiles: CodeFile[];
  generatedTestCode: string;
  modelUsed: string;
  tokensUsed: number | null;
  edgeCases: EdgeCase[];
  /** Null when the tests have not been run. */
  execution: TestExecution | null;
  /** Null when the tests do not need a repair. */
  repair: RepairStatus | null;
}

/** A file that the tested one uses, named by its path relative to the folder of the tested one. */
export interface CodeFile {
  name: string;
  code: string;
}

export interface GithubFile {
  sourceName: string;
  sourceCode: string;
}

export interface GenerationRequest {
  sourceCode: string;
  otherFiles: CodeFile[];
  sourceName: string;
  sourceUrl: string | null;
  framework: Framework;
}
