import assert from "node:assert/strict";
import { existsSync } from "node:fs";
import { tmpdir } from "node:os";
import path from "node:path";
import { describe, it } from "node:test";
import { runTests } from "../src/runner.js";

const IMPORTS = `import { afterEach, beforeAll, describe, expect, it, vi } from "vitest";
import { render, screen } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import "@testing-library/jest-dom/vitest";
`;

function run(sourceName, sourceCode, testCode, limit, otherFiles) {
  return runTests({ sourceName, sourceCode, otherFiles, testCode: IMPORTS + testCode }, limit);
}

async function outcomes(...args) {
  const result = await run(...args);
  assert.equal(result.status, "COMPLETED", result.detail);
  return Object.fromEntries(result.tests.map(({ testName, outcome, message }) => [testName, [outcome, message]]));
}

const PASSED = ["PASSED", null];

describe("running tests", { concurrency: 2 }, () => {
  it("runs a component with styles and pictures, and finds a bug", async () => {
    const source = `import { useState } from "react";
      import "./Counter.css";
      import styles from "./Counter.module.css";
      import logo, { ReactComponent as Logo } from "./logo.svg";
      import type { Props } from "./types";
      export function Counter({ max }: Props) {
        const [count, setCount] = useState(0);
        return <button className={styles.button} disabled={count > max} onClick={() => setCount(count + 1)}>
          <img src={logo} alt="" /><Logo />Count {count}
        </button>;
      }`;
    const result = await outcomes("Counter.tsx", source, `import { Counter } from "./Counter";
      it("starts at zero", () => {
        render(<Counter max={2} />);
        expect(screen.getByRole("button")).toHaveTextContent("Count 0");
      });
      it("stops at the maximum", async () => {
        render(<Counter max={1} />);
        const button = screen.getByRole("button");
        await userEvent.click(button);
        await userEvent.click(button);
        expect(button.textContent).toBe("Count 1");
      });`);
    assert.deepEqual(result, {
      "starts at zero": PASSED,
      "stops at the maximum": ["FAILED", "Expected 'Count 1', but got 'Count 2'."],
    });
  });

  it("reads JSX in a .js file", async () => {
    const result = await outcomes("App.js", "export default () => <p>Hello</p>;", `import App from "./App";
      it("says hello", () => {
        render(<App />);
        expect(screen.getByText("Hello")).toBeInTheDocument();
      });`);
    assert.deepEqual(result, { "says hello": PASSED });
  });

  it("runs a component that uses other files of its project", async () => {
    const source = `import { Button } from "./ui/Button";
      import { total } from "../lib/total.js";
      import { currency } from "@/settings/currency";
      export const Cart = () => <Button>{total([1, 2])} {currency}</Button>;`;
    const result = await outcomes("Cart.tsx", source, `import { Cart } from "./Cart";
      import { total } from "../lib/total";
      vi.mock("../lib/total", { spy: true });
      it("shows the total", () => {
        render(<Cart />);
        expect(screen.getByRole("button")).toHaveTextContent("3 zl");
        expect(total).toHaveBeenCalledOnce();
      });`, undefined, [
      { name: "ui/Button.js", code: 'import { Icon } from "."; export const Button = ({ children }) => <button><Icon />{children}</button>;' },
      { name: "ui/index.jsx", code: 'export const Icon = () => <i />; export { Button } from "./Button";' },
      { name: "../lib/total.ts", code: "export const total = (items: number[]) => items.reduce((a, b) => a + b, 0);" },
      { name: "../settings/currency.ts", code: 'export const currency = "zl";' },
    ]);
    assert.deepEqual(result, { "shows the total": PASSED });
  });

  it("names the other file with a problem", async () => {
    const run1 = (code) => run("a.ts", 'import { b } from "./b"; export const a = b;', "", undefined, [{ name: "b.ts", code }]);
    assert.match((await run1("export const b = ;")).detail, /^b\.ts, line 1: /);
    assert.equal((await run1('import c from "./c"; export const b = c;')).detail, "./c");
  });

  it("does not write outside its folder", async () => {
    await assert.rejects(run("a.ts", "", "", undefined, [{ name: "node_modules/react/x.js", code: "" }]));
    const result = await outcomes("a.ts", 'import { x } from "../../../../x"; export const a = x;', `import { a } from "./a";
      it("is one", () => expect(a).toBe(1));`, undefined, [{ name: "../../../../x.ts", code: "export const x = 1;" }]);
    assert.deepEqual(result, { "is one": PASSED });
  });

  it("keeps an unusual file name inside its own folder", async () => {
    const result = await outcomes("../../[id].ts", "export const one = 1;", `import { one } from "./[id]";
      it("is one", () => expect(one).toBe(1));`);
    assert.deepEqual(result, { "is one": PASSED });
  });

  it("explains failures in one sentence", async () => {
    const source = `export const same = (value: any) => value;
      export function fail() { throw new RangeError("Too much"); }`;
    const result = await outcomes("code.ts", source, `import { fail, same } from "./code";
      it("object", () => expect(same({ a: 1 })).toEqual({ a: 2 }));
      it("not", () => expect(same(1)).not.toBe(1));
      it("greater", () => expect(same(1)).toBeGreaterThan(3));
      it("thrown", () => fail());
      it("page", () => {
        render(<p>Hi</p>);
        expect(screen.getByText("Hi")).toHaveTextContent("Bye");
      });
      it("missing", () => {
        render(<p>Hi</p>);
        screen.getByRole("button");
      });
      it("waits", async () => { await new Promise(() => {}); }, 50);`);
    assert.deepEqual(result, {
      object: ["FAILED", "Expected { a: 2 }, but got { a: 1 }."],
      not: ["FAILED", "Expected 1 not to be 1"],
      greater: ["FAILED", "Expected a value greater than 3, but got 1."],
      thrown: ["FAILED", "The code threw RangeError: Too much"],
      page: ["FAILED", 'Expected the element to have the text "Bye", but got "Hi".'],
      missing: ["FAILED", 'Expected an element with the role "button" on the page, but there is no visible one.'],
      waits: ["FAILED", "Test timed out in 50ms"],
    });
  });

  it("tells an incorrect test from a possible bug", async () => {
    const result = await outcomes("code.ts", "export const one = () => 1;", `import { one } from "./code";
      it("unknown name", () => expect(two()).toBe(2));
      it("no spy", () => expect(one).toHaveBeenCalled());
      it("no matcher", () => expect(one()).toBeOne());
      it("mock", () => {
        const mock = vi.fn(one);
        mock();
        expect(mock).toHaveBeenCalledOnce();
      });`);
    assert.deepEqual(
      Object.entries(result).map(([name, [outcome]]) => [name, outcome]),
      [["unknown name", "BROKEN"], ["no spy", "BROKEN"], ["no matcher", "BROKEN"], ["mock", "PASSED"]],
    );
    assert.equal(result["unknown name"][1], "two is not defined");
  });

  it("joins a test with several inputs under its written name", async () => {
    const result = await outcomes("code.ts", "export const one = 1;", `import { one } from "./code";
      it.each([[1, 1], [2, 3]])("compares %i", (a, b) => {
        expect(a).toBe(b);
      });
      describe("group", () => {
        beforeAll(() => { throw new Error("Not ready"); });
        it("inside", () => expect(one).toBe(1));
      });
      it.skip("skipped", () => {});`);
    assert.deepEqual(result, {
      "compares %i": ["FAILED", "Expected 3, but got 2."],
      inside: ["FAILED", "The code threw Error: Not ready"],
    });
  });

  for (const [what, name, source, test, status, detail] of [
    ["other files and libraries", "Card.jsx", 'import { Button } from "./Button"; import axios from "axios"; import x from "@/x"; export const Card = () => <Button x={x} on={axios} />;', "", "NEEDS_OTHER_CODE", "./Button, axios, @/x"],
    ["no export", "code.ts", "function one() { return 1; }", "", "NEEDS_OTHER_CODE", "an export"],
    ["incorrect code", "code.ts", "export const a = 1;\nexport function f( {", "", "CODE_DOES_NOT_COMPILE", /^line 2: /],
    ["code that fails while loading", "code.ts", 'export const a = 1; throw new Error("No settings");', 'import { a } from "./code"; it("a", () => { expect(a).toBe(1); });', "CODE_DOES_NOT_COMPILE", "No settings"],
    ["an incorrect test", "code.ts", "export const a = 1;", 'it("a", () => {', "TEST_DOES_NOT_COMPILE", /^line 5: /],
    ["a wrong import", "Card.tsx", "export default () => <p />;", 'import { Card } from "./Card"; it("a", () => { render(<Card />); });', "TEST_DOES_NOT_COMPILE", "Card.tsx does not have an export named Card"],
    ["a library missing in the test", "code.ts", "export const a = 1;", 'import { rest } from "msw"; it("a", () => { rest(); });', "TEST_DOES_NOT_COMPILE", "msw is not available"],
    ["no tests", "code.ts", "export const a = 1;", "", "NO_TESTS", null],
    ["no memory", "code.ts", "export const f = () => { const all = []; while (true) all.push(new Array(1e5).fill(1.5)); };", 'import { f } from "./code"; it("a", () => f());', "CRASHED", null],
  ]) {
    it(`reports ${what}`, async () => {
      const result = await run(name, source, test);
      assert.equal(result.status, status);
      if (detail instanceof RegExp) assert.match(result.detail, detail);
      else assert.equal(result.detail, detail);
      assert.deepEqual(result.tests, []);
    });
  }

  it("stops an endless loop and deletes its files", async () => {
    const marker = path.join(tmpdir(), `marker-${process.pid}`);
    const result = await run("code.ts", "export const f = () => { while (true); };", `import { f } from "./code";
      import { spawn } from "node:child_process";
      it("loops", () => {
        spawn("sh", ["-c", "sleep 4; touch ${marker}"]);
        f();
      });`, 3_000);
    assert.equal(result.status, "TIMED_OUT");
    await new Promise((resolve) => setTimeout(resolve, 4_500));
    assert.equal(existsSync(marker), false);
  });
});
