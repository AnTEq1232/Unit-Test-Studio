import { describe, expect, it } from "vitest";
import type { Framework } from "../api/types";
import { aliasRootFor, asDropped, chooseMain, limitProblem, linkFiles } from "./projectFiles";

const file = (name: string, code = "") => ({ name, code });
const names = (files: { name: string }[]) => files.map(({ name }) => name);
const missing = (code: string, framework: Framework = "TS_VITEST") =>
  linkFiles(file(framework === "TS_VITEST" ? "Cart.tsx" : "Cart.java", code), [], framework).missing;

describe("TypeScript and JavaScript", () => {
  it("finds every kind of import, but not libraries, styles, types and comments", () => {
    expect(
      missing(`import React, { useState } from "react";
import { Button } from "./ui/Button";
import {
  formatPrice,
  type Price,
} from '../lib/formatPrice.js';
import "./setup";
import * as all from "@/shared/all";
export { a } from "./a";
import lib from "@scope/lib"; import b from "./b";
const lazy = () => import("./Lazy");
const old = require("./old");
import folder from ".";
import "./cart.css";
import logo from "./logo.svg?url";
import type { T } from "./types";
import { type U } from "./types2";
// import x from "./x";
/* import y from "./y"; */
const link = "https://example.com"; import c from "./c";`),
    ).toEqual(["Button", "formatPrice", "setup", "all", "a", "b", "index", "c", "Lazy", "old"]);
  });

  it("follows imports of other files and names them from the folder of the tested one", () => {
    const linked = linkFiles(
      file("Cart.tsx", `import "./ui/Button"; import "../lib"`),
      [file("ui/Button.tsx", `import "./Icon"; import "../Cart"`), file("ui/Icon.tsx"), file("../lib/index.ts"), file("other.ts")],
      "TS_VITEST",
    );
    expect(names(linked.used)).toEqual(["ui/Button.tsx", "../lib/index.ts", "ui/Icon.tsx"]);
    expect(linked.missing).toEqual([]);
  });

  it("puts dropped files where the imports expect them", () => {
    const linked = linkFiles(
      file("Cart.tsx", `import "./ui/Button"; import "./lib"; import "@/a/Box"; import "./util.js"`),
      asDropped([file("index.ts"), file("Button.tsx", `import "./Icon"; import "../a/Box"`), file("Icon.tsx"), file("Box.tsx"), file("util.ts")]),
      "TS_VITEST",
    );
    expect(names(linked.used)).toEqual(["ui/Button.tsx", "a/Box.tsx", "util.ts", "ui/Icon.tsx", "lib/index.ts"]);
    expect(linked.missing).toEqual([]);
  });

  it("does not guess which import an index file is for", () => {
    const main = file("Cart.tsx", `import "./VatInfo"; import "./lib"`);
    expect(linkFiles(main, asDropped([file("index.ts")]), "TS_VITEST")).toMatchObject({ used: [], missing: ["VatInfo", "lib"] });
    const linked = linkFiles(main, asDropped([file("index.ts"), file("VatInfo.tsx")]), "TS_VITEST");
    expect(names(linked.used)).toEqual(["VatInfo.tsx", "lib/index.ts"]);
  });

  it("looks for @/ in the closest src folder", () => {
    const root = aliasRootFor("https://github.com/a/b/blob/main/web/src/pages/cart/Cart.tsx");
    expect(root).toBe("../../");
    expect(aliasRootFor("https://raw.githubusercontent.com/a/b/refs/heads/main/app/Cart.tsx")).toBe("../");
    expect(aliasRootFor("https://github.com/a/b/blob/main/Cart.tsx")).toBe("");
    expect(linkFiles(file("Cart.tsx", `import "@/ui/Button"`), [], "TS_VITEST", root).wanted).toEqual(["../../ui/Button"]);
    expect(linkFiles(file("Cart.tsx", `import "@/ui/Button"`), [file("../../ui/Button.tsx")], "TS_VITEST").missing).toEqual([]);
  });
});

describe("Java", () => {
  it("finds classes of the project, but not of Java and libraries", () => {
    const code = `package com.shop.cart;
import java.util.List;
import com.shop.tax.Vat;
import static com.shop.tax.Rates.DEFAULT;
import org.lib.Tool;
/** See {@link Nothing}. */
@Service
public class Cart<Item extends Product> {
  private static final int MAX_ITEMS = 5;
  enum Kind { SMALL }
  <Other> Money total(List<Item> items, Other other, Kind kind) {
    String text = "Not A Class";
    if (items == null) throw new IllegalArgumentException("No Items");
    return new Money(Vat.of(MAX_ITEMS), Status.ACTIVE, Tool.Part.X);
  }
}`;
    const linked = linkFiles(file("Cart.java", code), [], "JAVA_JUNIT5");
    expect(linked.missing).toEqual(["Vat", "Rates", "Service", "Product", "Money", "Status"]);
    expect(linked.wanted).toContain("../tax/Vat.java");
    expect(linked.wanted).toContain("Money.java");
  });

  it("does not call a class missing when it may come from a library", () => {
    const linked = linkFiles(file("A.java", "import java.util.*;\nclass A { List<Price> prices; }"), [], "JAVA_JUNIT5");
    expect(linked.missing).toEqual([]);
    expect(linked.wanted).toEqual(["List.java", "Price.java"]);
  });

  it("follows classes in other packages", () => {
    const linked = linkFiles(
      file("Cart.java", "package com.shop.cart;\nimport com.shop.tax.*;\nclass Cart { Vat vat; }"),
      [file("../tax/Vat.java", "package com.shop.tax;\nclass Vat { Rate rate; }"), ...asDropped([file("Rate.java", "class Rate {}")])],
      "JAVA_JUNIT5",
    );
    expect(names(linked.used)).toEqual(["../tax/Vat.java", "../tax/Rate.java"]);
    expect(linked.missing).toEqual([]);
  });

  it("knows Spring from a project that starts with its name", () => {
    const code = `package org.springframework.samples.petclinic.owner;
import org.springframework.util.Assert;
import org.springframework.samples.petclinic.model.Person;
class Owner extends Person {}`;
    expect(linkFiles(file("Owner.java", code), [], "JAVA_JUNIT5").wanted).toEqual(["../model/Person.java"]);
  });

  it("needs nothing for a complete file", () => {
    expect(missing("interface Repo { Customer find(long id); }\nrecord Customer(String name) {}\nclass A<T> { Repo repo; T t; }", "JAVA_JUNIT5")).toEqual([]);
  });
});

it("tests the file that uses the others", () => {
  const files = [
    file("Button.tsx", `import "./Icon"`),
    file("Cart.test.tsx", `import "./Cart"; import "./Button"; import "./Icon"`),
    file("Cart.tsx", `import "./Button"`),
    file("Icon.tsx"),
  ];
  expect(chooseMain(files).name).toBe("Cart.tsx");
});

it("has limits for all files together", () => {
  const files = (count: number, length: number) => Array.from({ length: count }, (_, i) => file(`${i}.ts`, "a".repeat(length)));
  expect(limitProblem("", files(10, 6_000))).toBe("");
  expect(limitProblem("a", files(10, 6_000))).toContain("60,000");
  expect(limitProblem("", files(11, 1))).toContain("limit is 10");
  expect(limitProblem("", files(1, 15_001))).toContain("0.ts is too long");
});
