import { readFile, rename, writeFile } from "node:fs/promises";
import path from "node:path";
import { startVitest } from "vitest/node";
import { ASSET, check, toJavaScript } from "./check.js";
import { findFile } from "./names.js";
import { ResultReporter } from "./reporter.js";

/**
 * Started by runner.js as a separate process for every run. It runs untrusted code, so it may hang,
 * use all its memory or exit, and the server survives that.
 */
const [project, resultFile, testName, ...names] = process.argv.slice(2);
const load = async (name) => ({ name, code: await readFile(path.join(project, name), "utf8") });
const test = await load(testName);
const files = await Promise.all(names.map(load));

const result = (await check(files, test)) ?? (await run());
await writeFile(`${resultFile}.part`, JSON.stringify(result));
await rename(`${resultFile}.part`, resultFile);
// Timers left by the tests must not keep the process alive
process.exit(0);

async function run() {
  const reporter = new ResultReporter({ names, test });
  await startVitest("test", [], {
    config: false,
    root: project,
    include: [test.name],
    watch: false,
    environment: "jsdom",
    // React Testing Library removes the components after each test only when it finds afterEach
    globals: true,
    // Everything stays in this process, so stopping it stops the tests
    pool: "threads",
    maxWorkers: 1,
    includeTaskLocation: true,
    fsModuleCache: false,
    reporters: [reporter],
  }, {
    cacheDir: path.join(project, "..", "cache"),
    logLevel: "silent",
    oxc: { jsx: { runtime: "automatic" } },
    plugins: [replaceAssets(), findProjectFiles(), jsxInJavaScript()],
  });
  return reporter.result;
}

function replaceAssets() {
  const prefix = "\0asset:";
  return {
    name: "replace-assets",
    enforce: "pre",
    // The ending is hidden, or Vite would treat the replacement as a style or a picture
    resolveId: (id) => (ASSET.test(id) ? prefix + Buffer.from(id).toString("hex") : null),
    load(id) {
      if (!id.startsWith(prefix)) return null;
      const file = Buffer.from(id.slice(prefix.length), "hex").toString();
      if (/\.(css|scss|sass|less|styl)(\?.*)?$/i.test(file)) return "export default {};";
      // Some projects use an SVG file as a component, and the name of an element works as one
      const value = file.includes("?react") ? "svg" : path.basename(file);
      return `export default ${JSON.stringify(value)}; export const ReactComponent = "svg";`;
    },
  };
}

/** Vite finds the files next to each other by itself, but not the ones imported through "@/". */
function findProjectFiles() {
  return {
    name: "find-project-files",
    enforce: "pre",
    resolveId(id) {
      const file = /^[@~]\//.test(id) && findFile(names, testName, id);
      return file ? path.join(project, file) : null;
    },
  };
}

function jsxInJavaScript() {
  const files = names.filter((name) => /\.js$/i.test(name)).map((name) => path.join(project, name));
  return {
    name: "jsx-in-javascript",
    enforce: "pre",
    transform: (code, id) => (files.includes(id) ? toJavaScript(code, id) : null),
  };
}
