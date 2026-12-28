import type { Framework, TestRun } from "../api/types";

export const MAX_CHARACTERS = 15_000;
const MAX_BYTES = 45_000;
const SUPPORTED = /\.(java|tsx?|jsx?)$/i;

export const TOO_LONG = "The code is too long. The limit is 15,000 characters.";

/** Returns the text of a dropped file, or throws an Error with a message for the user. */
export async function readCodeFile(file: File): Promise<string> {
  if (!SUPPORTED.test(file.name)) {
    throw new Error("Only .java, .ts, .tsx, .js and .jsx files are supported.");
  }
  if (file.size > MAX_BYTES) {
    throw new Error("The file is too large. The limit is 45,000 bytes.");
  }
  try {
    return new TextDecoder("utf-8", { fatal: true }).decode(await file.arrayBuffer());
  } catch {
    throw new Error("The file is not plain text in UTF-8.");
  }
}

export function frameworkFor(fileName: string): Framework {
  return /\.java$/i.test(fileName) ? "JAVA_JUNIT5" : "TS_VITEST";
}

/** The backend needs a file name, and pasted code has none, so it is taken from the code. */
export function nameForPastedCode(code: string, framework: Framework): string {
  if (framework === "JAVA_JUNIT5") {
    const type = /^\s*(?:(?:public|final|abstract|sealed)\s+)*(?:class|interface|record|enum)\s+(\w+)/m.exec(code);
    return `${type?.[1] ?? "PastedCode"}.java`;
  }
  const exported =
    /^\s*export\s+(?:default\s+)?(?:async\s+)?(?:abstract\s+)?(?:function\*?|class|const|let)\s+([\w$]+)/m.exec(code);
  const usesJsx = /<\/[A-Za-z][\w.]*>|<\/>|<[A-Za-z][^<>]*\/>/.test(code);
  return `${exported?.[1] ?? "pastedCode"}.${usesJsx ? "tsx" : "ts"}`;
}

export function testFileName(run: Pick<TestRun, "sourceName" | "framework" | "generatedTestCode">): string {
  const base = run.sourceName.replace(/\.[^.]*$/, "").replace(/[\\/:*?"<>|]/g, "_") || "Generated";
  if (run.framework === "JAVA_JUNIT5") {
    // Java requires the file to be named after its public class
    return `${/\bclass\s+(\w+Test)\b/.exec(run.generatedTestCode)?.[1] ?? `${base}Test`}.java`;
  }
  // A component may also be in a .js file, and its test needs JSX. The runner uses the same rule.
  const usesReact = /\.[jt]sx$/i.test(run.sourceName) || run.generatedTestCode.includes("@testing-library/react");
  return `${base}.test.${usesReact ? "tsx" : "ts"}`;
}

export function downloadText(fileName: string, text: string): void {
  const url = URL.createObjectURL(new Blob([text], { type: "text/plain;charset=utf-8" }));
  const link = document.createElement("a");
  link.href = url;
  link.download = fileName;
  link.click();
  URL.revokeObjectURL(url);
}
