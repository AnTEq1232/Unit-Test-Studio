import { parseSync } from "vite";
import { languageOf, walk } from "./check.js";
import { describeFailure, firstParagraph, shorten } from "./failure-text.js";
import { notRun } from "./runner.js";

const MAX_TESTS = 200;

/** Collects the results from Vitest. */
export class ResultReporter {
  result = notRun("CRASHED");
  #files;
  #test;
  #names;

  constructor({ names, test }) {
    this.#files = names;
    this.#test = test.name;
    this.#names = writtenNames(test.code, test.name);
  }

  onTestRunEnd(modules) {
    this.result = this.#describe(modules[0]);
  }

  #describe(module) {
    if (!module) return notRun("CRASHED");
    const tests = [...module.children.allTests()];
    const loadError = module.errors()[0];
    if (loadError && tests.length === 0) {
      const text = firstParagraph(loadError.message);
      if (/^No test (suite )?found/i.test(text)) return notRun("NO_TESTS");
      const inSource = this.#files.some((name) => topFrame(loadError).includes(`/${name}:`));
      return notRun(inSource ? "CODE_DOES_NOT_COMPILE" : "TEST_DOES_NOT_COMPILE", shorten(text));
    }

    /** A test with several inputs is one result, which fails when any of them fails. */
    const byName = new Map();
    for (const test of tests) {
      const { state, errors } = test.result();
      const failure = errors?.[0] ?? groupError(test);
      if (state === "pending") return notRun("CRASHED");
      if (state === "skipped" && !failure) continue;
      const testName = shorten(this.#nameOf(test));
      const earlier = byName.get(testName);
      if (!earlier || earlier.outcome === "PASSED") {
        byName.set(
          testName,
          state === "passed"
            ? { testName, outcome: "PASSED", message: null }
            : { testName, ...describeFailure(failure, topFrame(failure).includes(this.#test)) },
        );
      }
    }
    const results = [...byName.values()].slice(0, MAX_TESTS);
    return results.length === 0 ? notRun("NO_TESTS") : { status: "COMPLETED", detail: null, tests: results };
  }

  /** Vitest fills in names like "adds %i", but the explanations use them as they are written. */
  #nameOf(test) {
    const line = test.location?.line;
    const written = this.#names.filter(({ first, last }) => first <= line && line <= last);
    return written.some(({ name }) => name === test.name) ? test.name : (written.at(-1)?.name ?? test.name);
  }
}

/** For example a failed beforeAll: none of the tests inside could run. */
function groupError(test) {
  for (let group = test.parent; group; group = group.parent) {
    const error = group.errors?.()[0];
    if (error) return error;
  }
  return undefined;
}

function topFrame(error) {
  return /^\s*at .*$/m.exec(error?.stack ?? "")?.[0] ?? "";
}

/** The names and lines of all tests, with the inner ones after the outer ones. */
function writtenNames(code, file) {
  const names = [];
  const lineAt = (index) => code.slice(0, index).split("\n").length;
  walk(parseSync(file, code, { lang: languageOf(file) }).program, (node) => {
    if (node.type !== "CallExpression") return;
    let callee = node.callee;
    while (callee.type !== "Identifier") {
      callee = callee.object ?? callee.callee ?? callee.tag;
      if (!callee) return;
    }
    const name = node.arguments[0];
    const text = typeof name?.value === "string" ? name.value
      : name?.type === "TemplateLiteral" ? code.slice(name.start + 1, name.end - 1) : undefined;
    if (/^(it|test)$/.test(callee.name) && text !== undefined) {
      names.push({ name: text, first: lineAt(node.start), last: lineAt(node.end) });
    }
  });
  return names;
}
