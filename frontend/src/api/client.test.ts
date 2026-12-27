import { AxiosError, AxiosHeaders } from "axios";
import type { AxiosResponse, InternalAxiosRequestConfig } from "axios";
import { afterEach, beforeEach, expect, it } from "vitest";
import { deleteRun, errorMessage, http } from "./client";

const realAdapter = http.defaults.adapter;
let requests: InternalAxiosRequestConfig[];

beforeEach(() => {
  requests = [];
  http.defaults.adapter = async (config) => {
    requests.push(config);
    // The backend sets this cookie with every answer
    document.cookie = "XSRF-TOKEN=token-1";
    return { data: [], status: 200, statusText: "", headers: {}, config };
  };
});

afterEach(() => {
  http.defaults.adapter = realAdapter;
  document.cookie = "XSRF-TOKEN=; max-age=0";
});

it("gets a CSRF token before the first change", async () => {
  await deleteRun("1");
  await deleteRun("2");
  expect(requests.map((request) => `${request.method} ${request.url}`)).toEqual([
    "get /tests/history",
    "delete /tests/history/1",
    "delete /tests/history/2",
  ]);
});

it("uses the names that Spring Security expects", () => {
  expect(http.defaults.xsrfCookieName).toBe("XSRF-TOKEN");
  expect(http.defaults.xsrfHeaderName).toBe("X-XSRF-TOKEN");
});

it("shows the message from the backend", () => {
  expect(errorMessage(failure({ status: 429, message: "Try again in 20 seconds." }))).toBe("Try again in 20 seconds.");
});

it("explains a failure without a message", () => {
  expect(errorMessage(failure(""))).toContain("Could not reach the backend");
  expect(errorMessage(new AxiosError("timeout", "ECONNABORTED"))).toContain("did not answer in time");
});

function failure(data: unknown): AxiosError {
  const config = { headers: new AxiosHeaders() };
  const response = { data, status: 500, statusText: "", headers: {}, config } as AxiosResponse;
  return new AxiosError("failed", "ERR_BAD_RESPONSE", config, null, response);
}
