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

export interface TestRunSummary {
  id: string;
  sourceName: string;
  sourceUrl: string | null;
  framework: Framework;
  createdAt: string;
}

export interface TestRun extends TestRunSummary {
  sourceCode: string;
  generatedTestCode: string;
  modelUsed: string;
  tokensUsed: number | null;
  edgeCases: EdgeCase[];
}

export interface GithubFile {
  sourceName: string;
  sourceCode: string;
}

export interface GenerationRequest {
  sourceCode: string;
  sourceName: string;
  sourceUrl: string | null;
  framework: Framework;
}
