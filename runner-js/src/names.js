import path from "node:path";

/** The file has to keep its name, because the test imports it. */
export function sourceFileName(sourceName) {
  const name = String(sourceName).split(/[\\/]/).pop().replace(/\0/g, "");
  if (/^.+\.[jt]sx?$/i.test(name)) return name;
  return `${path.parse(name).name || "code"}.ts`;
}

/** The name does not matter to the test, but the ending decides whether it may contain JSX. */
export function testFileName(source, testCode) {
  const usesReact = /\.[jt]sx$/i.test(source) || testCode.includes("@testing-library/react");
  return `studio-generated.test.${usesReact ? "tsx" : "ts"}`;
}

/**
 * The names of the other files are paths that start in the folder of the tested one, such as
 * ../lib/price.ts. Returns that folder, placed deep enough to keep all of them inside the project.
 */
export function sourceFolder(names) {
  const levels = names.map((name) => path.posix.normalize(name).split("/").filter((part) => part === "..").length);
  return "folder/".repeat(Math.max(0, ...levels));
}

/** Finds the file meant by an import written in another one. All names are paths inside the project. */
export function findFile(files, importer, from) {
  const clean = from.replace(/\?.*$/, "");
  const target = /^[@~]\//.test(clean)
    ? clean.slice(2)
    : /^\.\.?(\/|$)/.test(clean) ? path.posix.join(path.posix.dirname(importer), clean) : undefined;
  if (target === undefined) return undefined;
  const isMeant = (file) => {
    const bare = withoutEnding(file);
    // TypeScript projects may import Price.ts as ./Price.js
    return file === target || bare === target || bare === withoutEnding(target) || bare === path.posix.join(target, "index");
  };
  // The settings that say where "@/" leads are not known, so the end of the path has to be enough
  return clean.startsWith(".") ? files.find(isMeant) : files.find((file) => endings(file).some(isMeant));
}

function endings(file) {
  const parts = file.split("/");
  return parts.map((_, index) => parts.slice(index).join("/"));
}

function withoutEnding(name) {
  return name.replace(/\.[jt]sx?$/i, "");
}
