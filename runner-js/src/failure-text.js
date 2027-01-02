import { describeDifference, inPlainWords } from "./plain-words.js";

const MAX_TEXT = 500;

/** Mistakes in using Vitest, which say nothing about the code. */
const MISUSE = /^\[vitest\]|^Invalid Chai property|is not a spy|^vi\.\w+/;

/** Turns an error into a result with one sentence for a person. */
export function describeFailure(error, thrownInTest) {
  // The matchers for the page start with a line like "expect(element).toBeVisible()"
  const text = firstParagraph((error?.message ?? "").replace(/^.*expect\(.*\n\s*\n/, ""));
  // The name of an import is hidden behind Vite's own variable
  const readable = text.replace(/\(0,\s*__vite_ssr_import_\d+__\.([\w$]+)\)/g, "$1").replace(/__vite_ssr_import_\d+__\./g, "");
  const undefinedName = error?.name === "ReferenceError" && thrownInTest;
  const missingImport = readable !== text && thrownInTest;
  if (MISUSE.test(text) || undefinedName || missingImport) {
    return { outcome: "BROKEN", message: shorten(readable) };
  }
  return { outcome: "FAILED", message: shorten(explain(error, readable)) };
}

function explain(error, text) {
  if (!text) return "The test failed without a message.";
  const fromLibrary = error.name === "AssertionError"
    || (/^(Error|TestingLibraryElementError)$/.test(error.name) && !isThrownByCode(error));
  const plain = fromLibrary && inPlainWords(error);
  if (plain) return plain;
  const equality = /^expected (.+)(?<! not) to (?:be|equal|deeply equal|strictly equal) (.+)$/.exec(text);
  if (error.name === "AssertionError") {
    const shortened = equality && /…|\bObject \(|\bArray \(/.test(text) && describeDifference(error.diff);
    if (shortened) return shortened;
    return equality && !/^(greater|less|close|truthy|falsy|called|an? |one of|within)/.test(equality[2])
      ? `Expected ${equality[2]}, but got ${equality[1]}.`
      : text[0].toUpperCase() + text.slice(1);
  }
  if (error.name === "TestTimeoutError") return text.split(". ")[0];
  if (fromLibrary) {
    return text.replace(/ \(test file: .*\)$/, "");
  }
  return `The code threw ${error.name ?? "an error"}: ${text}`;
}

/** Matchers and queries throw plain errors too, but from a library. */
function isThrownByCode(error) {
  return !/^\s*at .*node_modules/m.test((error.stack ?? "").split("\n").find((line) => /^\s*at /.test(line)) ?? "");
}

/** Testing Library adds the whole page after the first paragraph. */
export function firstParagraph(text) {
  return String(text)
    .replace(/\u001b\[[\d;]*m|\0/g, "")
    .trim()
    .split(/\n\s*\n/)[0]
    .replace(/ \/\/ Object\.is equality$/, "")
    .replace(/(?<!\.)\nReceived/g, ". Received")
    .replace(/\s+/g, " ");
}

export function shorten(text) {
  return text.length <= MAX_TEXT ? text : `${text.slice(0, MAX_TEXT - 1)}…`;
}
