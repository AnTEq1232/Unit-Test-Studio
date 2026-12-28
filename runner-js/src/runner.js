import { spawn } from "node:child_process";
import { mkdir, mkdtemp, readFile, readdir, rm, symlink, writeFile } from "node:fs/promises";
import { tmpdir } from "node:os";
import path from "node:path";
import { fileURLToPath } from "node:url";
import { sourceFileName, sourceFolder, testFileName } from "./names.js";

const LIMIT = 20_000;
const LIBRARIES = fileURLToPath(new URL("../node_modules", import.meta.url));
const TEST_PROCESS = fileURLToPath(new URL("./test-process.js", import.meta.url));

/**
 * Runs the tests of one file, which may use the other ones, in a new process, with a limit of time and memory. The answer has
 * the same shape as the one from the Java runner.
 */
export async function runTests({ sourceName, sourceCode, otherFiles = [], testCode }, limit = LIMIT) {
  const folder = await mkdtemp(path.join(tmpdir(), "run-"));
  try {
    const project = path.join(folder, "project");
    await mkdir(project);
    await symlink(LIBRARIES, path.join(project, "node_modules"));
    const home = sourceFolder(otherFiles.map(({ name }) => name));
    const source = home + sourceFileName(sourceName);
    const test = home + testFileName(source, testCode);
    const others = otherFiles.map(({ name, code }) => ({ name: path.posix.join(home, name), code }));
    // The tested file and the test come last, so no other file can take their place
    for (const { name, code } of [...others, { name: source, code: sourceCode }, { name: test, code: testCode }]) {
      const file = path.join(project, name);
      const parts = path.relative(project, file).split(path.sep);
      if (parts.includes("..") || parts.includes("node_modules")) throw new Error("A file is outside the project");
      await mkdir(path.dirname(file), { recursive: true });
      await writeFile(file, code);
    }

    const resultFile = path.join(folder, "result.json");
    const finished = await runProcess([TEST_PROCESS, project, resultFile, test, source, ...others.map(({ name }) => name)], folder, limit);
    return finished ? await readResult(resultFile) : notRun("TIMED_OUT");
  } finally {
    await rm(folder, { recursive: true, force: true });
  }
}

async function runProcess(args, folder, limit) {
  const child = spawn(process.execPath, ["--max-old-space-size=256", ...args], {
    cwd: folder,
    // Nothing else from this process, and every file they write is deleted with the folder
    env: { PATH: process.env.PATH, HOME: folder, TMPDIR: folder, NO_COLOR: "1" },
    stdio: "ignore",
    // Its own group, so that everything it starts can be stopped with it
    detached: true,
  });
  const ended = new Promise((resolve, reject) => child.once("error", reject).once("exit", resolve));
  let timer;
  const timeout = new Promise((resolve) => (timer = setTimeout(resolve, limit, "timeout")));
  try {
    return (await Promise.race([ended, timeout])) !== "timeout";
  } finally {
    clearTimeout(timer);
    await stop(child);
    if (child.pid) await ended;
  }
}

async function stop(child) {
  kill(-child.pid);
  // In the container this server is the first process and all others were started by the tests
  if (process.pid === 1) {
    const others = (await readdir("/proc")).map(Number).filter((pid) => pid > 1);
    others.forEach(kill);
  }
}

function kill(pid) {
  if (!pid) return;
  try {
    process.kill(pid, "SIGKILL");
  } catch {
    // It has already ended
  }
}

/** The tests could have written this file themselves. The backend checks what is in it. */
async function readResult(file) {
  try {
    return JSON.parse(await readFile(file, "utf8"));
  } catch {
    return notRun("CRASHED");
  }
}

export function notRun(status, detail = null) {
  return { status, detail, tests: [] };
}
