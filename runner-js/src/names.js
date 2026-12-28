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
