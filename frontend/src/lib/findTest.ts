import type { Framework } from "../api/types";

/** Line numbers as the editor counts them, from 1. */
export interface LineRange {
  first: number;
  last: number;
}

/**
 * Finds a generated test with its comment and annotations. It relies on the indentation of the
 * code, which the model is asked to keep, and returns null when it does not recognise the test.
 */
export function findTest(code: string, testName: string, framework: Framework): LineRange | null {
  const lines = code.split(/\r?\n/);
  const start = lines.findIndex((line) => startsTest(line, testName, framework));
  if (start < 0) return null;

  const indent = /^\s*/.exec(lines[start])![0];
  let first = start;
  while (first > 0 && belongsToNextLine(lines[first - 1], framework)) first--;

  let last = start;
  if (/[{(,]\s*$/.test(lines[start])) {
    const end = lines.findIndex(
      (line, index) => index > start && line.startsWith(indent) && /^[})]+;?\s*$/.test(line.slice(indent.length)),
    );
    if (end > 0) last = end;
  }
  return { first: first + 1, last: last + 1 };
}

function startsTest(line: string, testName: string, framework: Framework): boolean {
  if (framework === "JAVA_JUNIT5") {
    return /\bvoid\s+([^\s(]+)\s*\(/.exec(line)?.[1] === testName;
  }
  return /^\s*(it|test)\b/.test(line) && ['"', "'", "`"].some((quote) => line.includes(quote + testName + quote));
}

/** An annotation may take several lines, so in Java everything up to the previous member belongs to the test. */
function belongsToNextLine(line: string, framework: Framework): boolean {
  const text = line.trim();
  if (framework === "JAVA_JUNIT5") {
    return text !== "" && text !== "}" && !/^[^@].*\{$/.test(text) && !(text.endsWith(";") && !text.startsWith("//"));
  }
  return /^(\/\/|\/\*|\*)/.test(text);
}
