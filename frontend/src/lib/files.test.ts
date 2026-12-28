import { describe, expect, it } from "vitest";
import { frameworkFor, nameForPastedCode, readCodeFile, testFileName } from "./files";

describe("readCodeFile", () => {
  it("returns the text of a supported file", async () => {
    await expect(readCodeFile(new File(["class Żółw {}"], "Turtle.java"))).resolves.toBe("class Żółw {}");
  });

  it("rejects other extensions", async () => {
    await expect(readCodeFile(new File(["x"], "notes.txt"))).rejects.toThrow("Only .java");
  });

  it("accepts 45,000 bytes and rejects one more", async () => {
    await expect(readCodeFile(new File(["a".repeat(45_000)], "a.ts"))).resolves.toHaveLength(45_000);
    await expect(readCodeFile(new File(["a".repeat(45_001)], "a.ts"))).rejects.toThrow("too large");
  });

  it("rejects a file that is not UTF-8", async () => {
    await expect(readCodeFile(new File([new Uint8Array([0xff, 0xfe, 0x41])], "a.ts"))).rejects.toThrow("UTF-8");
  });
});

describe("nameForPastedCode", () => {
  it.each([
    ["package a;\n\npublic final class Basket {}", "JAVA_JUNIT5", "Basket.java"],
    ["// class of its own\npublic record Price(int cents) {}", "JAVA_JUNIT5", "Price.java"],
    ["int x = 1;", "JAVA_JUNIT5", "PastedCode.java"],
    ["export async function load() {}", "TS_VITEST", "load.ts"],
    ["export default function Card() { return <p>Hi</p>; }", "TS_VITEST", "Card.tsx"],
    ["export function first<T>(list: Array<T>): T { return list[0]; }", "TS_VITEST", "first.ts"],
    ["const a = 1;", "TS_VITEST", "pastedCode.ts"],
  ] as const)("names %j", (code, framework, expected) => {
    expect(nameForPastedCode(code, framework)).toBe(expected);
  });
});

describe("testFileName", () => {
  it.each([
    ["Basket.java", "JAVA_JUNIT5", "class BasketTest {}", "BasketTest.java"],
    ["Basket.java", "JAVA_JUNIT5", "public class ShoppingBasketTest {}", "ShoppingBasketTest.java"],
    ["Basket.java", "JAVA_JUNIT5", "", "BasketTest.java"],
    ["price.ts", "TS_VITEST", "", "price.test.ts"],
    ["price.js", "TS_VITEST", "", "price.test.ts"],
    ["Card.js", "TS_VITEST", 'import { render } from "@testing-library/react";', "Card.test.tsx"],
    ["Card.tsx", "TS_VITEST", "", "Card.test.tsx"],
    ["Card.jsx", "TS_VITEST", "", "Card.test.tsx"],
  ] as const)("names the tests of %s", (sourceName, framework, generatedTestCode, expected) => {
    expect(testFileName({ sourceName, framework, generatedTestCode })).toBe(expected);
  });
});

it("chooses the framework from the extension", () => {
  expect(frameworkFor("A.JAVA")).toBe("JAVA_JUNIT5");
  expect(frameworkFor("a.jsx")).toBe("TS_VITEST");
});
