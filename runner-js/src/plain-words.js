const MAX_PAGE_TEXTS = 5;
const MAX_PAGE_TEXT = 60;

/** What Testing Library calls the things it looks for. */
const QUERIES = {
  "the placeholder text of": "the placeholder",
  "the display value": "the value",
  "the alt text": "the alt text",
  "the title": "the title",
};

/** The messages of the matchers, with a sentence for a person. The name of a mock is the first group. */
const MATCHERS = [
  [/^expected (.+?) to be called (at least once|once|\d+ times)(?:, but got (\d+) times)?$/, (mock, expected, count) =>
    `Expected ${nameOf(mock)} to be called${expected === "at least once" ? "" : ` ${times(expected)}`}, but it was ${called(count)}.`],
  [/^expected (.+?) to not be called at all, but actually been called (\d+) times/, (mock, count) =>
    `Expected ${nameOf(mock)} not to be called, but it was ${called(count)}.`],
  [/^expected (.+?) to be called with arguments: ([^]+?)\n\s*\n([^]*)$/, (mock, expected, calls) =>
    `Expected ${nameOf(mock)} to be called with ${oneLine(expected)}, but ${describeCalls(calls)}.`],
  [/^expected .+ to throw an error$/, () => "Expected the code to throw an error, but it did not."],
  [/^expected .+ to throw error (including|matching) ([^]+) but got ([^]+)$/, (how, expected, actual) =>
    `Expected the code to throw an error ${how} ${oneLine(expected)}, but got ${oneLine(actual)}.`],
  [/^expected error to be instance of (.+)$/, (type) => `Expected the code to throw ${type}, but it threw another error.`],
  [/^expected .+ to not throw an error but ([^]+) was thrown$/, (actual) =>
    `Expected the code not to throw an error, but it threw ${oneLine(actual)}.`],
  [/^promise resolved ([^]+) instead of rejecting$/, (value) => `Expected the promise to be rejected, but it resolved to ${oneLine(value)}.`],
  [/^promise rejected ([^]+) instead of resolving$/, (error) => `Expected the promise to resolve, but it was rejected with ${oneLine(error)}.`],
  [/^expected ([^]+) to be (truthy|falsy|(?:greater|less) than .+)$/, (actual, expected) => `Expected a value ${expected}, but got ${oneLine(actual)}.`
    .replace(/^Expected a value (truthy|falsy)/, "Expected a $1 value")],
  [/^expected (\S+) to be close to (\S+), received difference/, (actual, expected) => `Expected a value close to ${expected}, but got ${actual}.`],
  [/^expected [^]+ to have a length of (\S+) but got (\S+)$/, (expected, actual) => `Expected a length of ${expected}, but got ${actual}.`],
];

/**
 * Says what the test expected and what it saw. The libraries write for the author of the test, who
 * here is a model. Returns undefined for a message it does not know, which is then shown as it is.
 */
export function inPlainWords(error) {
  const message = String(error.message).replace(/\0/g, "");
  const text = withoutColours(message).trim();
  return describeSearch(text, message) ?? describeElement(text) ?? describeCall(text, error.actual) ?? describeMatcher(text);
}

/** When the values are long, Vitest shortens them until they say nothing, so only the differences are shown. */
export function describeDifference(diff) {
  const lines = withoutColours(String(diff ?? "")).split("\n").filter((line) => !/^[-+] (Expected|Received)\b/.test(line));
  const changed = (sign) => lines.filter((line) => line.startsWith(sign)).map((line) => line.slice(1).trim().replace(/,$/, "")).join(", ");
  const [expected, actual] = [changed("-"), changed("+")];
  if (expected && actual) return `Expected ${expected}, but got ${actual}.`;
  if (expected) return `Expected ${expected}, but it is missing.`;
  return actual ? `Got ${actual}, which was not expected.` : undefined;
}

function describeSearch(text, message) {
  const heading = text.split(/\n\s*\n/)[0];
  const byRole = /^Unable to find an (?:accessible )?element with the role "(.+?)"(?: and name (["`])([^]+)\2)?$/.exec(heading);
  if (byRole) {
    const [, role, , name] = byRole;
    const names = name === undefined ? [] : namesOf(role, text);
    const found = names.length === 0 ? "there is no visible one"
      : names.length === 1 ? `the name is ${names[0]}` : `the names are ${list(names)}`;
    return `Expected an element with the role "${role}"${name === undefined ? "" : ` and the name ${quote(name)}`} on the page, but ${found}.`;
  }

  const byText = /^Unable to find an element with the text: ([^]+?)(?:, which matches selector '(.+)')?\. This could be because/.exec(heading);
  if (byText) {
    const wanted = quote(byText[1]);
    const what = `${wanted.startsWith('"') ? "the text" : "a text matching"} ${wanted}${byText[2] ? ` in ${byText[2]}` : ""}`;
    const [place, subject] = /\n<body\b/.test(text) ? ["on the page", "the page"] : ["in a part of the page", "it"];
    return `Expected ${what} ${place}, but ${subject} shows ${list(textsOf(message, wanted)) || "no text"}.`;
  }

  const byLabel = /^Unable to find a label with the text of: ([^]+)$/.exec(heading);
  if (byLabel) return `Expected a field with the label ${quote(byLabel[1])} on the page, but there is none.`;
  const byTestId = /^Unable to find an element by: \[(.+)\]$/.exec(heading);
  if (byTestId) return `Expected an element with ${byTestId[1]} on the page, but there is none.`;
  const byOther = /^Unable to find an element with (the (?:placeholder text of|display value|alt text|title)): ([^]+?)(\.?)$/.exec(heading);
  if (byOther) return `Expected an element with ${QUERIES[byOther[1]]} ${quote(byOther[2])} on the page, but there is none.`;

  const several = /^Found multiple elements with the (text|role)(?: of)?:? ([^]+)$/.exec(heading);
  if (several) {
    const count = text.split("(If this is intentional")[0].split("Ignored nodes:").length - 1;
    const what = several[1] === "text" ? `the text ${quote(several[2])}` : `the role ${several[2].replace(" and name ", " and the name ")}`;
    return `Expected one element with ${what} on the page, but there are ${count > 1 ? count : "more"}.`;
  }
}

function describeElement(text) {
  const [matcher, ...rest] = text.split(/\n\s*\n/);
  if (!/^expect\(/.test(matcher)) return undefined;
  const body = rest.join("\n\n");
  if (/\.toBeInTheDocument\(/.test(matcher)) {
    if (/Received has value: null$/.test(body)) return "Expected an element on the page, but there is none.";
    const found = /^expected document not to contain element, found ([^]+) instead$/.exec(body);
    return found ? `Expected this element not to be on the page, but it is there: ${oneLine(found[1])}.` : undefined;
  }
  const state = /^Received element is (not )?([^:]+):\s*([^]+)$/.exec(body);
  if (state) {
    return state[1]
      ? `Expected the element to be ${state[2]}, but it is not: ${oneLine(state[3])}.`
      : `Expected the element not to be ${state[2]}, but it is: ${oneLine(state[3])}.`;
  }
  if (/\)\.toBeEmptyDOMElement\(/.test(matcher)) {
    return `Expected the element to be empty, but it contains ${oneLine(body.replace(/^Received:\s*"|"$/g, ""))}.`;
  }
  const having = /^Expected (?:the )?element (not )?to have (text content|[\w ]+):\n([^]*?)\nReceived:(?:\n([^]*?))?(?:\n\s*\nIgnored nodes:[^]*)?$/.exec(body);
  if (having) {
    const [, not = "", what, expected, actual = ""] = having;
    const show = /^(text content|value)$/.test(what) ? quote : oneLine;
    return `Expected the element ${not}to have the ${what === "text content" ? "text" : what} ${show(expected)}, but got ${actual.trim() ? show(actual) : "nothing"}.`;
  }
}

/** One chosen call. Its arguments are not in the message. */
function describeCall(text, actual) {
  const call = /^expected (last|\d+\w\w) (.+?) call to have been called with ([^]+?)(, but called only (\d+) times)?$/.exec(text);
  if (!call) return undefined;
  const [, which, mock, expected, , count] = call;
  const seen = count !== undefined ? `it was ${called(count)}` : typeof actual === "string" && actual !== "undefined" ? `it was with ${tidy(actual)}` : "it was not called";
  return `Expected the ${which} call of ${nameOf(mock)} to be with ${oneLine(expected)}, but ${seen}.`;
}

function describeMatcher(text) {
  for (const [pattern, describe] of MATCHERS) {
    const match = pattern.exec(text);
    if (match) return describe(...match.slice(1));
  }
  const same = /^expected ([^]+) to be ([^]+) \/\/ Object\.is equality\n/.exec(text);
  return same && same[1] === same[2] ? `Expected the same object, but got another one that looks the same: ${oneLine(same[1])}.` : undefined;
}

/** The texts on the page, which Testing Library prints in their own colour. The ones most like the wanted text come first. */
function textsOf(message, wanted) {
  const texts = [...message.matchAll(/((?:\x1b\[0m[^\x1b]*\x1b\[0m\s*)+)/g)]
    .map(([run]) => oneLine([...run.matchAll(/\x1b\[0m([^\x1b]*)\x1b\[0m/g)].map(([, text]) => text).join("")))
    .filter(Boolean);
  const words = wanted.toLowerCase().match(/\p{L}+/gu) ?? [];
  const likeness = (text) => words.filter((word) => text.toLowerCase().includes(word)).length;
  const sorted = [...new Set(texts)].sort((a, b) => likeness(b) - likeness(a));
  const shown = sorted.slice(0, MAX_PAGE_TEXTS).map((text) => `"${text.length > MAX_PAGE_TEXT ? `${text.slice(0, MAX_PAGE_TEXT - 1)}…` : text}"`);
  return sorted.length > MAX_PAGE_TEXTS ? [...shown, "more"] : shown;
}

function namesOf(role, text) {
  const section = text.split(/\n\s*-{10,}\n/).find((part) => part.split("\n").some((line) => line.trim() === `${role}:`)) ?? "";
  return [...new Set([...section.matchAll(/^\s*Name (".*"):$/gm)].map(([, name]) => name))].slice(0, MAX_PAGE_TEXTS);
}

function describeCalls(text) {
  const count = Number(/Number of calls: (\d+)\s*$/.exec(text)?.[1] ?? 0);
  if (count !== 1) return count === 0 ? "it was not called" : `none of its ${count} calls was like this`;
  const received = text.replace(/^[^]*?call:\n/, "").replace(/\n\s*Number of calls:[^]*$/, "")
    .split("\n").filter((line) => !line.startsWith("-")).map((line) => line.replace(/^\+/, "")).join("\n");
  return `it was called with ${tidy(received)}`;
}

/** Turns a value printed in many lines into one, without the names of types. */
function tidy(value) {
  return oneLine(value).replace(/\b(Array|Object) (?=[[{])/g, "").replace(/,(?= [\]}])/g, "");
}

const nameOf = (mock) => (mock === '"vi.fn()"' ? "the mock function" : mock);
const times = (count) => (Number(count.split(" ")[0]) === 1 ? "once" : count);
const called = (count) => (!Number(count) ? "not called" : Number(count) === 1 ? "called once" : `called ${count} times`);
const oneLine = (text) => text.trim().replace(/\s+/g, " ");
const withoutColours = (text) => text.replace(/\x1b\[[\d;]*m/g, "");

/** A pattern without special characters reads better as a plain text. Other patterns and functions stay as they are. */
function quote(value) {
  const text = oneLine(value);
  const pattern = /^\/(.+)\/[a-z]*$/.exec(text);
  if (pattern) return /[\\^$.*+?()[\]{}|]/.test(pattern[1]) ? text : `"${pattern[1]}"`;
  return /=>|^function\b/.test(text) ? text : `"${text}"`;
}

function list(items) {
  return items.length < 2 ? items.join("") : `${items.slice(0, -1).join(", ")} and ${items.at(-1)}`;
}
