import { describe, expect, it } from "vitest";
import { findTest } from "./findTest";

const JAVA = `class BasketTest {

    private final Basket basket = new Basket();

    // An empty basket costs nothing.
    @Test
    void emptyBasket() {
        if (basket.isEmpty()) {
            assertEquals(0, basket.total());
        }
    }

    // Every amount below one is rejected.
    @ParameterizedTest
    @CsvSource({
            "0",
            "-1"
    })
    void rejectsAmount(int amount) throws Exception {
        assertThrows(IllegalArgumentException.class, () -> basket.add(amount));
    }
}`;

const TYPESCRIPT = `describe("sum", () => {
  const list = [1, 2];
  // Adds every number.
  it("adds (all) numbers", () => {
    expect(sum(list)).toBe(3);
  });

  it('is zero for an empty list', () => expect(sum([])).toBe(0));

  it.each([1, 2])("accepts %i", (value) => {
    expect(sum([value])).toBe(value);
  });
});`;

/** The first and the last line of what was found. */
function found(code: string, name: string, framework: "JAVA_JUNIT5" | "TS_VITEST") {
  const range = findTest(code, name, framework);
  const lines = code.split("\n");
  return range && [lines[range.first - 1].trim(), lines[range.last - 1].trim(), range.last - range.first + 1];
}

describe("findTest", () => {
  it("finds a Java test with its comment and annotation", () => {
    expect(found(JAVA, "emptyBasket", "JAVA_JUNIT5")).toEqual(["// An empty basket costs nothing.", "}", 7]);
  });

  it("includes an annotation written in several lines", () => {
    expect(found(JAVA, "rejectsAmount", "JAVA_JUNIT5")).toEqual(["// Every amount below one is rejected.", "}", 9]);
  });

  it("finds a Vitest test, without the line of code above its comment", () => {
    expect(found(TYPESCRIPT, "adds (all) numbers", "TS_VITEST")).toEqual(["// Adds every number.", "});", 4]);
  });

  it("finds a test written in one line", () => {
    expect(found(TYPESCRIPT, "is zero for an empty list", "TS_VITEST")?.[2]).toBe(1);
  });

  it("finds a test with several inputs", () => {
    expect(found(TYPESCRIPT, "accepts %i", "TS_VITEST")?.[2]).toBe(3);
  });

  it("gives nothing for an unknown test or a part of a name", () => {
    expect(findTest(JAVA, "empty", "JAVA_JUNIT5")).toBeNull();
    expect(findTest(TYPESCRIPT, "adds", "TS_VITEST")).toBeNull();
  });
});
