import assert from "node:assert/strict";
import { it } from "node:test";
import { runTests } from "../src/runner.js";

const SOURCE = `import { useState } from "react";
export const same = (value) => value;
export const fail = () => { throw new Error("Boom"); };
export function Counter({ max }) {
  const [count, setCount] = useState(0);
  return <div>
    <p>Count: {count}</p>
    <button onClick={() => { if (count <= max) setCount(count + 1); }}>Add one</button>
    <input aria-label="Name" defaultValue="Ann" />
  </div>;
}`;

const START = `import { expect, it, vi } from "vitest";
import { render, screen, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import "@testing-library/jest-dom/vitest";
import { Counter, fail, same } from "./Counter";
const call = (...args) => { const mock = vi.fn(); args.forEach((values) => mock(...values)); return mock; };
`;

/** The body of a test that fails, and what a person reads about it. */
const PAGE = [
  [`const button = screen.getByRole("button");
    await userEvent.click(button);
    await userEvent.click(button);
    screen.getByText(/Count: 1/i);`, 'Expected the text "Count: 1" on the page, but the page shows "Count: 2" and "Add one".'],
  ['screen.getByText("Add two")', 'Expected the text "Add two" on the page, but the page shows "Add one" and "Count: 0".'],
  ["screen.getByText(/^Count: [1-9]$/)", 'Expected a text matching /^Count: [1-9]$/ on the page, but the page shows "Count: 0" and "Add one".'],
  ['screen.getByText("Count: 0", { selector: "h1" })', 'Expected the text "Count: 0" in h1 on the page, but the page shows "Count: 0" and "Add one".'],
  ['within(screen.getByRole("button")).getByText("Save")', 'Expected the text "Save" in a part of the page, but it shows "Add one".'],
  ['document.body.innerHTML = ""; screen.getByText("Hello")', 'Expected the text "Hello" on the page, but the page shows no text.'],
  ['document.body.innerHTML = "<p>One</p><p>Two</p><p>Three</p><p>Four</p><p>Five</p><p>Six</p><p>Total: 7</p>"; screen.getByText("Total: 8")',
    'Expected the text "Total: 8" on the page, but the page shows "Total: 7", "One", "Two", "Three", "Four" and more.'],
  ['screen.getByRole("button", { name: /save/i })', 'Expected an element with the role "button" and the name "save" on the page, but the name is "Add one".'],
  ['document.body.innerHTML = "<button>A</button><button>B</button>"; screen.getByRole("button", { name: "C" })',
    'Expected an element with the role "button" and the name "C" on the page, but the names are "A" and "B".'],
  ['screen.getByRole("heading")', 'Expected an element with the role "heading" on the page, but there is no visible one.'],
  ['screen.getByLabelText("Email")', 'Expected a field with the label "Email" on the page, but there is none.'],
  ['screen.getByPlaceholderText("Email")', 'Expected an element with the placeholder "Email" on the page, but there is none.'],
  ['screen.getByDisplayValue("Bob")', 'Expected an element with the value "Bob" on the page, but there is none.'],
  ['screen.getByAltText("Logo")', 'Expected an element with the alt text "Logo" on the page, but there is none.'],
  ['screen.getByTitle("Close")', 'Expected an element with the title "Close" on the page, but there is none.'],
  ['screen.getByTestId("total")', 'Expected an element with data-testid="total" on the page, but there is none.'],
  ['document.body.innerHTML = "<p>A</p><p>A</p>"; screen.getByText("A")', 'Expected one element with the text "A" on the page, but there are 2.'],
  ['expect(screen.queryByText("Hi")).toBeInTheDocument()', "Expected an element on the page, but there is none."],
  ['expect(screen.queryByText("Add one")).not.toBeInTheDocument()', "Expected this element not to be on the page, but it is there: <button> Add one </button>."],
  ['expect(screen.getByRole("button")).toBeDisabled()', "Expected the element to be disabled, but it is not: <button />."],
  ['expect(screen.getByRole("button")).not.toBeVisible()', "Expected the element not to be visible, but it is: <button />."],
  ['expect(screen.getByText(/Count/)).toHaveTextContent("Count: 1")', 'Expected the element to have the text "Count: 1", but got "Count: 0".'],
  ['expect(screen.getByText(/Count/)).not.toHaveTextContent("Count: 0")', 'Expected the element not to have the text "Count: 0", but got "Count: 0".'],
  ['expect(screen.getByRole("textbox")).toHaveValue("Bob")', 'Expected the element to have the value "Bob", but got "Ann".'],
  ['expect(screen.getByRole("button")).toHaveAttribute("type", "submit")', 'Expected the element to have the attribute type="submit", but got null.'],
  ['expect(screen.getByRole("button")).toHaveClass("red")', "Expected the element to have the class red, but got nothing."],
  ['expect(screen.getByRole("button")).toBeEmptyDOMElement()', "Expected the element to be empty, but it contains Add one."],
];

const VALUES = [
  ["expect(call()).toHaveBeenCalled()", "Expected the mock function to be called, but it was not called."],
  ["expect(call([], [])).toHaveBeenCalledOnce()", "Expected the mock function to be called once, but it was called 2 times."],
  ["expect(call([])).toHaveBeenCalledTimes(2)", "Expected the mock function to be called 2 times, but it was called once."],
  ["expect(call()).toHaveBeenCalledTimes(1)", "Expected the mock function to be called once, but it was not called."],
  ["expect(call([1])).not.toHaveBeenCalled()", "Expected the mock function not to be called, but it was called once."],
  ['expect(call([1, "a"])).toHaveBeenCalledWith(2, "a")', `Expected the mock function to be called with [ 2, 'a' ], but it was called with [ 1, "a" ].`],
  ["expect(call([1], [2])).toHaveBeenCalledWith(3)", "Expected the mock function to be called with [ 3 ], but none of its 2 calls was like this."],
  ["expect(call()).toHaveBeenCalledWith(3)", "Expected the mock function to be called with [ 3 ], but it was not called."],
  ["expect(call([1], [2])).toHaveBeenLastCalledWith(3)", "Expected the last call of the mock function to be with [ 3 ], but it was with [ 2 ]."],
  ["expect(call()).toHaveBeenLastCalledWith(3)", "Expected the last call of the mock function to be with [ 3 ], but it was not called."],
  ["expect(call([1])).toHaveBeenNthCalledWith(2, 3)", "Expected the 2nd call of the mock function to be with [ 3 ], but it was called once."],
  ["expect(() => same(1)).toThrow()", "Expected the code to throw an error, but it did not."],
  ['expect(() => same(1)).toThrow("Bad")', "Expected the code to throw an error, but it did not."],
  ['expect(() => fail()).toThrow("Bad")', "Expected the code to throw an error including 'Bad', but got 'Boom'."],
  ["expect(() => fail()).toThrow(RangeError)", "Expected the code to throw RangeError, but it threw another error."],
  ["expect(() => fail()).not.toThrow()", "Expected the code not to throw an error, but it threw 'Error: Boom'."],
  ["await expect(Promise.resolve(1)).rejects.toThrow()", 'Expected the promise to be rejected, but it resolved to "1".'],
  ['await expect(Promise.reject(new Error("No"))).resolves.toBe(1)', 'Expected the promise to resolve, but it was rejected with "Error: No".'],
  ["expect(same(0)).toBeTruthy()", "Expected a truthy value, but got +0."],
  ["expect(same(1)).toBeGreaterThan(3)", "Expected a value greater than 3, but got 1."],
  ["expect(same(0.5)).toBeCloseTo(0.9)", "Expected a value close to 0.9, but got 0.5."],
  ["expect(same([1, 2])).toHaveLength(3)", "Expected a length of 3, but got 2."],
  ["expect(same({ a: 1 })).toBe({ a: 1 })", "Expected the same object, but got another one that looks the same: { a: 1 }."],
  [`expect(same({ name: "Ann Smith", address: { street: "Long street 10", city: "Warsaw" }, tags: ["a", "b"] }))
      .toEqual({ name: "Ann", address: { street: "Long street 10", city: "Gdansk" }, tags: ["a", "b"] })`,
    'Expected "city": "Gdansk", "name": "Ann", but got "city": "Warsaw", "name": "Ann Smith".'],
  [`expect(same({ name: "Ann Smith", address: { street: "Long street 10" }, tags: ["a", "b"] }))
      .toEqual({ name: "Ann Smith", address: { street: "Long street 10" }, tags: ["a", "b"], city: "Gdansk" })`,
    'Expected "city": "Gdansk", but it is missing.'],
];

for (const [what, cases, setUp] of [["the page", PAGE, "render(<Counter max={1} />);"], ["values", VALUES, ""]]) {
  it(`says what a test about ${what} expected and what it saw`, async () => {
    const testCode = START + cases.map(([body], index) => `it("${index}", async () => { ${setUp} ${body} });`).join("\n");
    const result = await runTests({ sourceName: "Counter.jsx", sourceCode: SOURCE, otherFiles: [], testCode });
    assert.equal(result.status, "COMPLETED", result.detail);
    assert.deepEqual(
      result.tests.map(({ outcome, message }) => [outcome, message]),
      cases.map(([, message]) => ["FAILED", message]),
    );
  });
}
