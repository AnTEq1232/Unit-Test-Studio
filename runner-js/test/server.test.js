import assert from "node:assert/strict";
import { mkdtemp, rm } from "node:fs/promises";
import { connect } from "node:net";
import { tmpdir } from "node:os";
import path from "node:path";
import { after, before, it } from "node:test";
import { serve } from "../src/server.js";

let folder;
let socket;
let server;
let lost = false;

before(async () => {
  folder = await mkdtemp(path.join(tmpdir(), "server-"));
  socket = path.join(folder, "runner.sock");
  server = await serve(socket, { onSocketLost: () => (lost = true) });
});

after(async () => {
  server.close();
  await rm(folder, { recursive: true, force: true });
});

function ask(request) {
  return new Promise((resolve) => {
    let answer = "";
    connect({ path: socket, allowHalfOpen: true })
      .on("data", (chunk) => (answer += chunk))
      .on("error", () => {})
      .on("close", () => resolve(answer))
      .end(request);
  });
}

const REQUEST = JSON.stringify({
  sourceName: "code.ts",
  sourceCode: "export const one = 1;",
  testCode: 'import { expect, it } from "vitest"; import { one } from "./code"; it("is one", () => expect(one).toBe(1));',
});

it("answers requests one after another, also after an unreadable one", async () => {
  const [first, unreadable, second] = await Promise.all([ask(REQUEST), ask("{"), ask(REQUEST)]);
  assert.deepEqual(JSON.parse(first), {
    status: "COMPLETED",
    detail: null,
    tests: [{ testName: "is one", outcome: "PASSED", message: null }],
  });
  assert.equal(unreadable, "");
  assert.equal(second, first);
});

it("gives no answer to a request that is too large", async () => {
  assert.equal(await ask("x".repeat(1_000_001)), "");
});

it("notices that the tests have deleted the socket", async () => {
  await ask(REQUEST.replace("export const one = 1;", `import { rmSync } from 'node:fs'; rmSync('${socket}'); export const one = 1;`));
  assert.equal(lost, true);
});
