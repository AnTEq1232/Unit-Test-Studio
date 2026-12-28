import axios from "axios";
import type { CodeFile, GenerationRequest, GithubFile, TestRun, TestRunSummary } from "./types";

/** The backend waits up to 5 minutes for Gemini, so the browser waits a little longer. */
const GENERATION_TIMEOUT = 330_000;

/** The backend waits up to a minute for the tests to finish. */
const EXECUTION_TIMEOUT = 75_000;

/** Both of the above: Gemini writes the tests again, and then they are run. */
const REPAIR_TIMEOUT = 390_000;

/** GitHub may be asked for a few possible names of every file. */
const RELATED_TIMEOUT = 60_000;

/** Axios reads the XSRF-TOKEN cookie and repeats it in the X-XSRF-TOKEN header by itself. */
export const http = axios.create({ baseURL: "/api", timeout: 20_000 });

export async function listRuns(): Promise<TestRunSummary[]> {
  return (await http.get<TestRunSummary[]>("/tests/history")).data;
}

export async function getRun(id: string): Promise<TestRun> {
  return (await http.get<TestRun>(`/tests/history/${id}`)).data;
}

export async function deleteRun(id: string): Promise<void> {
  await ensureCsrfToken();
  await http.delete(`/tests/history/${id}`);
}

export async function fetchGithubFile(url: string): Promise<GithubFile> {
  await ensureCsrfToken();
  return (await http.post<GithubFile>("/github/fetch", { url })).data;
}

/** Returns those of the files that exist. The paths are relative to the folder of the linked file. */
export async function fetchRelatedFiles(url: string, paths: string[]): Promise<CodeFile[]> {
  await ensureCsrfToken();
  return (await http.post<CodeFile[]>("/github/related", { url, paths }, { timeout: RELATED_TIMEOUT })).data;
}

export async function generateTests(request: GenerationRequest): Promise<TestRun> {
  await ensureCsrfToken();
  return (await http.post<TestRun>("/tests/generate", request, { timeout: GENERATION_TIMEOUT })).data;
}

/** Runs the tests of a saved run and returns it with the result. */
export async function runTests(id: string): Promise<TestRun> {
  await ensureCsrfToken();
  return (await http.post<TestRun>(`/tests/history/${id}/execution`, null, { timeout: EXECUTION_TIMEOUT })).data;
}

/** Asks Gemini once to repair incorrect tests. When it does not help, the run comes back with the first ones. */
export async function repairTests(id: string): Promise<TestRun> {
  await ensureCsrfToken();
  return (await http.post<TestRun>(`/tests/history/${id}/repair`, null, { timeout: REPAIR_TIMEOUT })).data;
}

/** Any answer from the backend sets the cookie. It is missing when the page opened before the backend started. */
async function ensureCsrfToken(): Promise<void> {
  if (!/(^|; )XSRF-TOKEN=/.test(document.cookie)) {
    await listRuns();
  }
}

/** The backend writes its messages for the user, so they are shown as they are. */
export function errorMessage(error: unknown): string {
  if (axios.isAxiosError(error)) {
    const message: unknown = error.response?.data?.message;
    if (typeof message === "string" && message) {
      return message;
    }
    if (error.code === "ECONNABORTED" || error.code === "ETIMEDOUT") {
      return "The backend did not answer in time. Try again.";
    }
  }
  return "Could not reach the backend. Check that it is running and try again.";
}

export function isNotFound(error: unknown): boolean {
  return axios.isAxiosError(error) && error.response?.status === 404;
}
