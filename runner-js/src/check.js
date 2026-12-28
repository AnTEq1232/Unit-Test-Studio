import path from "node:path";
import { parseAst, parseSync, transformWithOxc } from "vite";
import { findFile } from "./names.js";
import { notRun } from "./runner.js";

/** Files that Vite projects import next to the code. They do not matter to the tests, so they are replaced. */
export const ASSET = /\.(css|scss|sass|less|styl|svg|png|jpe?g|gif|webp|avif|ico|woff2?|mp[34]|webm)(\?.*)?$/i;

const MAX_NAMES = 3;

/** Reads JSX in .js files too, as most React projects do. */
export function languageOf(file) {
  const ending = path.extname(file).slice(1).toLowerCase();
  return ending === "js" ? "jsx" : ending;
}

export function toJavaScript(code, file) {
  return transformWithOxc(code, file, { lang: languageOf(file), jsx: { runtime: "automatic" } });
}

/**
 * Checks the pasted code first and the test after it, so it is known which of them has a problem.
 * The first file is the tested one. Types are removed and not checked. Returns null, or the reason
 * why the tests cannot run.
 */
export async function check(files, test) {
  const names = files.map(({ name }) => name);
  const [source] = names;
  const contents = new Map();
  for (const { name, code } of files) {
    const content = await read(code, name);
    if (content.problem) {
      const where = name === source ? "" : `${path.posix.basename(name)}, `;
      return notRun("CODE_DOES_NOT_COMPILE", where + content.problem);
    }
    contents.set(name, content);
  }
  const missing = new Set();
  for (const [name, { imports }] of contents) {
    for (const { from } of imports) {
      if (!findFile(names, name, from) && !isAvailable(from)) missing.add(from);
    }
  }
  if (missing.size > 0) return notRun("NEEDS_OTHER_CODE", [...missing].slice(0, MAX_NAMES).join(", "));
  if (contents.get(source).exports?.size === 0) return notRun("NEEDS_OTHER_CODE", "an export");

  const tests = await read(test.code, test.name);
  if (tests.problem) return notRun("TEST_DOES_NOT_COMPILE", tests.problem);
  for (const { from, names: imported } of tests.imports) {
    const file = findFile(names, test.name, from);
    if (!file && !isAvailable(from)) return notRun("TEST_DOES_NOT_COMPILE", `${from} is not available`);
    const exports = file && contents.get(file).exports;
    const unknown = exports && imported.find((name) => !exports.has(name));
    if (unknown) {
      const what = unknown === "default" ? "a default export" : `an export named ${unknown}`;
      return notRun("TEST_DOES_NOT_COMPILE", `${path.posix.basename(file)} does not have ${what}`);
    }
  }
  return null;
}

async function read(code, file) {
  const { errors } = parseSync(file, code, { lang: languageOf(file) });
  if (errors.length > 0) {
    const start = errors[0].labels?.[0]?.start;
    const line = start === undefined ? "" : `line ${code.slice(0, start).split("\n").length}: `;
    return { problem: line + errors[0].message };
  }
  let program;
  try {
    // Afterwards imports used only as types are gone
    program = parseAst((await toJavaScript(code, file)).code);
  } catch (error) {
    return { problem: String(error?.message).split("\n")[0] };
  }
  return { imports: importsOf(program), exports: /\bexports\b/.test(code) ? null : exportsOf(program) };
}

function importsOf(program) {
  const imports = [];
  walk(program, (node) => {
    if (node.type === "ImportExpression" && typeof node.source.value === "string") {
      imports.push({ from: node.source.value, names: [] });
    } else if (/^(Import|Export(Named|All))Declaration$/.test(node.type) && node.source) {
      const names = (node.specifiers ?? []).map((specifier) => {
        if (specifier.type === "ImportDefaultSpecifier") return "default";
        if (specifier.type === "ImportSpecifier") return nameOf(specifier.imported);
        return undefined;
      });
      imports.push({ from: node.source.value, names: names.filter(Boolean) });
    }
  });
  return imports;
}

/** Returns null when the names cannot be known without running the code. The older CommonJS way is one such case. */
function exportsOf(program) {
  const names = new Set();
  for (const node of program.body) {
    if (node.type === "ExportAllDeclaration" && !node.exported) return null;
    if (node.type === "ExportAllDeclaration") names.add(nameOf(node.exported));
    if (node.type === "ExportDefaultDeclaration") names.add("default");
    if (node.type !== "ExportNamedDeclaration") continue;
    node.specifiers.forEach((specifier) => names.add(nameOf(specifier.exported)));
    for (const { id } of node.declaration?.declarations ?? (node.declaration ? [node.declaration] : [])) {
      if (id.type !== "Identifier") return null;
      names.add(id.name);
    }
  }
  return names;
}

function nameOf(node) {
  return node.name ?? node.value;
}

/** Only the libraries of the runner and Node.js itself are available. */
function isAvailable(from) {
  if (ASSET.test(from)) return true;
  if (/^([./]|[@~]\/)/.test(from)) return false;
  try {
    return /^(file|node):/.test(import.meta.resolve(from));
  } catch {
    return false;
  }
}

export function walk(node, visit) {
  if (Array.isArray(node)) {
    node.forEach((item) => walk(item, visit));
  } else if (node && typeof node === "object") {
    if (typeof node.type === "string") visit(node);
    Object.values(node).forEach((value) => {
      if (value && typeof value === "object") walk(value, visit);
    });
  }
}
