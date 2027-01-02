import { act, fireEvent, render, screen, waitFor, within } from "@testing-library/react";
import userEvent from "@testing-library/user-event";
import { beforeEach, describe, expect, it, vi } from "vitest";
import * as api from "../api/client";
import type { TestRun } from "../api/types";
import { StudioPage } from "./StudioPage";

vi.mock("../api/client", async (original) => ({
  ...(await original<typeof api>()),
  listRuns: vi.fn(),
  getRun: vi.fn(),
  deleteRun: vi.fn(),
  fetchGithubFile: vi.fn(),
  fetchRelatedFiles: vi.fn(),
  generateTests: vi.fn(),
  runTests: vi.fn(),
  repairTests: vi.fn(),
}));

const RUN: TestRun = {
  id: "run-1",
  sourceName: "Basket.java",
  sourceUrl: null,
  framework: "JAVA_JUNIT5",
  sourceCode: "class Basket {}",
  otherFiles: [],
  generatedTestCode: "class BasketTest {\n    @Test\n    void emptyBasket() {\n    }\n}",
  modelUsed: "gemini",
  tokensUsed: 10,
  createdAt: new Date().toISOString(),
  edgeCases: [
    {
      id: "case-1",
      title: "Empty basket",
      category: "BOUNDARY",
      description: "The total is zero.",
      testName: "emptyBasket",
      failsIf: "Fails if an empty basket has a price.",
    },
  ],
  execution: null,
  repair: null,
};

const EXECUTED: TestRun = {
  ...RUN,
  execution: { status: "COMPLETED", detail: null, tests: [{ testName: "emptyBasket", outcome: "PASSED", message: null }] },
};

const source = () => screen.getByLabelText<HTMLTextAreaElement>("Source code");
const generateButton = () => screen.getByRole("button", { name: /Generat/ });
const type = (code: string) => fireEvent.change(source(), { target: { value: code } });
const drop = (...files: File[]) => fireEvent.drop(window, { dataTransfer: { types: ["Files"], files } });

beforeEach(() => {
  vi.resetAllMocks();
  vi.mocked(api.listRuns).mockResolvedValue([RUN]);
  vi.mocked(api.getRun).mockResolvedValue(RUN);
  vi.mocked(api.deleteRun).mockResolvedValue();
  vi.mocked(api.generateTests).mockResolvedValue(RUN);
  vi.mocked(api.runTests).mockResolvedValue(EXECUTED);
});

describe("generating", () => {
  it("sends the code and shows the tests and what they check", async () => {
    render(<StudioPage />);
    expect(generateButton()).toHaveProperty("disabled", true);
    type("public class Basket {}");
    await userEvent.click(generateButton());

    expect(api.generateTests).toHaveBeenCalledWith({
      sourceCode: "public class Basket {}",
      sourceName: "Basket.java",
      sourceUrl: null,
      framework: "JAVA_JUNIT5",
      otherFiles: [],
    });
    expect(await screen.findByLabelText("Generated tests", { selector: "textarea" })).toHaveProperty("value", RUN.generatedTestCode);

    await userEvent.click(screen.getByRole("tab", { name: /What is tested/ }));
    screen.getByText("Empty basket");
    screen.getByText("Fails if an empty basket has a price.");
  });

  it("shows the test in the code after a click on its explanation", async () => {
    render(<StudioPage />);
    type("class Basket {}");
    await userEvent.click(generateButton());
    await userEvent.click(await screen.findByRole("tab", { name: /What is tested/ }));
    await userEvent.click(screen.getByRole("button", { name: /Empty basket/ }));

    const tests = () => screen.getByLabelText("Generated tests", { selector: "textarea" });
    expect(tests().dataset.highlight).toBe("2-4");
    expect(document.activeElement).toBe(screen.getByRole("tab", { name: "BasketTest.java" }));

    await userEvent.click(screen.getByRole("tab", { name: "BasketTest.java" }));
    expect(tests().dataset.highlight).toBeUndefined();
  });

  it("shows explanations without a link when the run has no test names", async () => {
    const older = { ...RUN, edgeCases: [{ ...RUN.edgeCases[0], testName: null, failsIf: null }] };
    vi.mocked(api.generateTests).mockResolvedValue(older);
    vi.mocked(api.runTests).mockResolvedValue(older);
    render(<StudioPage />);
    type("class Basket {}");
    await userEvent.click(generateButton());
    await userEvent.click(await screen.findByRole("tab", { name: /What is tested/ }));
    screen.getByText("The total is zero.");
    expect(screen.queryByRole("button", { name: /Empty basket/ })).toBeNull();
  });

  it("starts with Ctrl+Enter, and only once", async () => {
    vi.mocked(api.generateTests).mockReturnValue(new Promise(() => {}));
    render(<StudioPage />);
    type("class Basket {}");
    fireEvent.keyDown(source(), { key: "Enter", ctrlKey: true });
    await screen.findByText(/Waiting for Gemini/);
    fireEvent.keyDown(source(), { key: "Enter", ctrlKey: true });
    expect(api.generateTests).toHaveBeenCalledTimes(1);
  });

  it("keeps the code and shows the reason after a failure", async () => {
    vi.mocked(api.generateTests).mockRejectedValue(new Error());
    render(<StudioPage />);
    type("class Basket {}");
    await userEvent.click(generateButton());
    expect((await screen.findByRole("alert")).textContent).toContain("Could not reach the backend");
    expect(source().value).toBe("class Basket {}");
  });

  it("refuses code over 15,000 characters without cutting it", () => {
    render(<StudioPage />);
    type("a".repeat(15_000));
    expect(generateButton()).toHaveProperty("disabled", false);
    type("a".repeat(15_001));
    expect(generateButton()).toHaveProperty("disabled", true);
    expect(screen.getByRole("alert").textContent).toContain("15,000");
    expect(source().value).toHaveLength(15_001);
  });

  it("waits for a file from GitHub, so the tests match the code on screen", async () => {
    let arrive = () => {};
    vi.mocked(api.fetchGithubFile).mockReturnValue(
      new Promise((resolve) => (arrive = () => resolve({ sourceName: "sum.ts", sourceCode: "export {}" }))),
    );
    render(<StudioPage />);
    type("class Basket {}");
    await userEvent.click(screen.getByRole("button", { name: "From GitHub" }));
    await userEvent.type(screen.getByLabelText(/Link to a file/), "https://github.com/a/b/blob/main/sum.ts{Enter}");
    expect(generateButton()).toHaveProperty("disabled", true);
    fireEvent.keyDown(source(), { key: "Enter", ctrlKey: true });
    expect(api.generateTests).not.toHaveBeenCalled();

    arrive();
    await screen.findByRole("heading", { name: "sum.ts" });
    expect(generateButton()).toHaveProperty("disabled", false);
  });

  it("does not fetch another file while generating", async () => {
    vi.mocked(api.generateTests).mockReturnValue(new Promise(() => {}));
    render(<StudioPage />);
    type("class Basket {}");
    await userEvent.click(screen.getByRole("button", { name: "From GitHub" }));
    const link = screen.getByLabelText(/Link to a file/);
    await userEvent.type(link, "https://github.com/a/b/blob/main/sum.ts");
    fireEvent.keyDown(link, { key: "Enter", ctrlKey: true });
    await screen.findByText(/Waiting for Gemini/);
    await userEvent.type(link, "{Enter}");
    expect(api.fetchGithubFile).not.toHaveBeenCalled();
  });

  it("says where the code goes before anything is sent", () => {
    render(<StudioPage />);
    screen.getByText(/sent to Google and saved in the history\. Do not paste secrets/);
  });
});

describe("running the tests", () => {
  async function generate() {
    render(<StudioPage />);
    type("class Basket {}");
    await userEvent.click(generateButton());
  }

  it("runs Java tests right after generating them and marks every test", async () => {
    let finish = () => {};
    vi.mocked(api.runTests).mockReturnValue(new Promise((resolve) => (finish = () => resolve(EXECUTED))));
    await generate();
    await screen.findByText("Running the tests…");
    expect(api.runTests).toHaveBeenCalledWith("run-1");
    await userEvent.click(screen.getByRole("tab", { name: /What is tested/ }));
    expect(screen.queryByRole("img", { name: "Passed" })).toBeNull();

    finish();
    const result = (await screen.findByText("1 of 1 test passed.")).closest("p")!;
    expect(result.classList.contains("pulse")).toBe(true);
    within(screen.getByRole("region", { name: "Boundary" })).getByRole("img", { name: "Passed" });
  });

  it("shows failed tests first, also one without an explanation", async () => {
    vi.mocked(api.runTests).mockResolvedValue({
      ...RUN,
      execution: {
        status: "COMPLETED",
        detail: null,
        tests: [
          { testName: "emptyBasket", outcome: "FAILED", message: "Expected 0, but got 5." },
          { testName: "forgotten", outcome: "FAILED", message: null },
          { testName: "other", outcome: "PASSED", message: null },
        ],
      },
    });
    await generate();
    await screen.findByText("2 of 3 tests failed.");
    await userEvent.click(screen.getByRole("tab", { name: /What is tested/ }));
    const failed = within(screen.getByRole("region", { name: "Failed" }));
    failed.getByText("Empty basket");
    failed.getByText("Expected 0, but got 5. This may be a bug in your code.");
    failed.getByText("forgotten");
    expect(screen.queryByRole("region", { name: "Boundary" })).toBeNull();
  });

  it("keeps the tests and says why they could not be run", async () => {
    vi.mocked(api.runTests).mockRejectedValue(new Error());
    await generate();
    await screen.findByText(/^Not run: Could not reach the backend/);
    screen.getByLabelText("Generated tests", { selector: "textarea" });
  });

  it("does not show the result with other code opened in the meantime", async () => {
    let finish = () => {};
    vi.mocked(api.runTests).mockReturnValue(new Promise((resolve) => (finish = () => resolve(EXECUTED))));
    await generate();
    await screen.findByText("Running the tests…");
    drop(new File(["class Other {}"], "Other.java"));
    await screen.findByRole("heading", { name: "Other.java" });
    await act(async () => finish());
    expect(screen.queryByText(/passed/)).toBeNull();
    screen.getByText(/Paste code on the left/);
  });

  describe("when the tests are written incorrectly", () => {
    const INCORRECT: TestRun = {
      ...RUN,
      execution: { status: "TEST_DOES_NOT_COMPILE", detail: "line 1: ';' expected", tests: [] },
      repair: "POSSIBLE",
    };

    it("repairs them once and shows the new tests", async () => {
      let finish = () => {};
      const repaired: TestRun = { ...EXECUTED, generatedTestCode: "class Repaired {}", repair: "REPAIRED" };
      vi.mocked(api.runTests).mockResolvedValue(INCORRECT);
      vi.mocked(api.repairTests).mockReturnValue(new Promise((resolve) => (finish = () => resolve(repaired))));
      await generate();
      await screen.findByText(/Fixing the tests…/);
      expect(screen.getByLabelText("Generated tests", { selector: "textarea" })).toHaveProperty("value", RUN.generatedTestCode);

      finish();
      await screen.findByText("1 of 1 test passed. Incorrect tests were fixed automatically.");
      expect(screen.getByLabelText("Generated tests", { selector: "textarea" })).toHaveProperty("value", "class Repaired {}");
      expect(api.repairTests).toHaveBeenCalledTimes(1);
    });

    it("keeps the first tests and the reason when the repair fails", async () => {
      vi.mocked(api.runTests).mockResolvedValue(INCORRECT);
      vi.mocked(api.repairTests).mockRejectedValue(new Error());
      await generate();
      await screen.findByText(/^Not run: the generated tests do not compile/);
      expect(screen.getByLabelText("Generated tests", { selector: "textarea" })).toHaveProperty("value", RUN.generatedTestCode);
    });

    it("does not repair a test that may show a bug", async () => {
      vi.mocked(api.runTests).mockResolvedValue({
        ...RUN,
        execution: { status: "COMPLETED", detail: null, tests: [{ testName: "emptyBasket", outcome: "FAILED", message: null }] },
      });
      await generate();
      await screen.findByText("1 of 1 test failed.");
      expect(api.repairTests).not.toHaveBeenCalled();
    });
  });

  it("runs TypeScript tests too", async () => {
    vi.mocked(api.generateTests).mockResolvedValue({ ...RUN, framework: "TS_VITEST" });
    vi.mocked(api.runTests).mockResolvedValue({ ...EXECUTED, framework: "TS_VITEST" });
    await generate();
    await screen.findByText("1 of 1 test passed.");
  });
});

it("does not pulse a result opened from the history", async () => {
  vi.mocked(api.getRun).mockResolvedValue(EXECUTED);
  render(<StudioPage />);
  await userEvent.click(screen.getByRole("button", { name: "History" }));
  await userEvent.click(await screen.findByRole("button", { name: /^Basket\.java/ }));
  const result = (await screen.findByText("1 of 1 test passed.")).closest("p")!;
  expect(result.classList.contains("pulse")).toBe(false);
});

describe("opening code", () => {
  it("opens a dropped file and chooses its framework", async () => {
    render(<StudioPage />);
    drop(new File(["export const a = 1;\r\n"], "a.ts"));
    await screen.findByRole("heading", { name: "a.ts" });
    expect(source().value).toBe("export const a = 1;\n");
    expect(screen.getByLabelText("Test framework")).toHaveProperty("value", "TS_VITEST");
  });

  it("rejects unsupported files", async () => {
    render(<StudioPage />);
    drop(new File(["a"], "a.txt"));
    await screen.findByText(/Only \.java/);
  });

  it("fetches a file from GitHub and sends its link with the code", async () => {
    const url = "https://github.com/a/b/blob/main/sum.ts";
    vi.mocked(api.fetchGithubFile).mockResolvedValue({ sourceName: "sum.ts", sourceCode: "export {}" });
    render(<StudioPage />);
    await userEvent.click(screen.getByRole("button", { name: "From GitHub" }));
    await userEvent.type(screen.getByLabelText(/Link to a file/), `${url}{Enter}`);
    await screen.findByRole("heading", { name: "sum.ts" });
    await userEvent.click(generateButton());
    expect(api.generateTests).toHaveBeenCalledWith(expect.objectContaining({ sourceName: "sum.ts", sourceUrl: url }));
  });
});

describe("other files", () => {
  const CART = 'import { Button } from "./ui/Button";\nimport { price } from "./price";\nexport function Cart() {}';
  const cart = () => new File([CART], "Cart.tsx");
  const button = (code = "export const Button = 1;") => new File([code], "Button.tsx");
  const sent = () => vi.mocked(api.generateTests).mock.calls[0][0].otherFiles;

  it("opens the main one of several dropped files and asks for the missing one", async () => {
    render(<StudioPage />);
    drop(button(), cart());
    await screen.findByRole("heading", { name: "Cart.tsx" });
    screen.getByText("ui/Button.tsx");
    screen.getByText("Missing price. Drop the file to add it.");

    drop(new File(["export const price = 1;"], "price.ts"));
    await screen.findByText("price.ts");
    expect(screen.queryByText(/Missing/)).toBeNull();
    screen.getByRole("heading", { name: "Cart.tsx" });

    await userEvent.click(generateButton());
    expect(sent()).toEqual([
      { name: "ui/Button.tsx", code: "export const Button = 1;" },
      { name: "price.ts", code: "export const price = 1;" },
    ]);
  });

  it("removes a file and says that it is missing", async () => {
    render(<StudioPage />);
    drop(cart(), button());
    await userEvent.click(await screen.findByRole("button", { name: "Remove ui/Button.tsx" }));
    screen.getByText("Missing Button and price. Drop the files to add them.");
  });

  it("replaces a file with its newer version", async () => {
    render(<StudioPage />);
    drop(cart(), button());
    await screen.findByText("ui/Button.tsx");
    drop(button("export const Button = 2;"));
    await act(async () => {});
    await userEvent.click(generateButton());
    expect(sent()).toEqual([{ name: "ui/Button.tsx", code: "export const Button = 2;" }]);
  });

  it("shows another file, and its changes are sent with the tested one", async () => {
    render(<StudioPage />);
    drop(cart(), button());
    await userEvent.click(await screen.findByRole("button", { name: "ui/Button.tsx" }));
    const other = screen.getByLabelText<HTMLTextAreaElement>("Source code of ui/Button.tsx");
    expect(other.value).toBe("export const Button = 1;");
    expect(screen.getByRole("button", { name: "ui/Button.tsx" }).getAttribute("aria-current")).toBe("true");
    fireEvent.change(other, { target: { value: "export const Button = 3;" } });

    await userEvent.click(screen.getByRole("button", { name: "Cart.tsx" }));
    expect(source().value).toBe(CART);
    await userEvent.click(generateButton());
    expect(vi.mocked(api.generateTests).mock.calls[0][0]).toMatchObject({
      sourceName: "Cart.tsx",
      sourceCode: CART,
      otherFiles: [{ name: "ui/Button.tsx", code: "export const Button = 3;" }],
    });
  });

  it("keeps another file when its code is cleared", async () => {
    render(<StudioPage />);
    drop(cart(), button());
    await userEvent.click(await screen.findByRole("button", { name: "ui/Button.tsx" }));
    fireEvent.change(screen.getByLabelText("Source code of ui/Button.tsx"), { target: { value: "" } });
    expect(screen.getByLabelText("Source code of ui/Button.tsx")).toHaveProperty("value", "");
    screen.getByRole("heading", { name: "Cart.tsx" });
  });

  it("returns to the tested file when the shown one is removed", async () => {
    render(<StudioPage />);
    drop(cart(), button());
    await userEvent.click(await screen.findByRole("button", { name: "ui/Button.tsx" }));
    await userEvent.click(screen.getByRole("button", { name: "Remove ui/Button.tsx" }));
    expect(source().value).toBe(CART);
  });

  it("does not allow changes in another file while more are arriving from GitHub", async () => {
    vi.mocked(api.fetchGithubFile).mockResolvedValue({ sourceName: "Cart.tsx", sourceCode: CART });
    vi.mocked(api.fetchRelatedFiles)
      .mockResolvedValueOnce([{ name: "ui/Button.tsx", code: 'import "./Icon"' }])
      .mockReturnValue(new Promise(() => {}));
    render(<StudioPage />);
    await userEvent.click(screen.getByRole("button", { name: "From GitHub" }));
    await userEvent.type(screen.getByLabelText(/Link to a file/), "https://github.com/a/b/blob/main/Cart.tsx{Enter}");
    await userEvent.click(await screen.findByRole("button", { name: "ui/Button.tsx" }));
    expect(screen.getByLabelText("Source code of ui/Button.tsx")).toHaveProperty("readOnly", true);
  });

  it("opens an unrelated file and names the ones that are not used", async () => {
    render(<StudioPage />);
    drop(cart(), button(), new File(["export {}"], "extra.ts"));
    expect((await screen.findByRole("alert")).textContent).toBe("Not added, because Cart.tsx does not use it: extra.ts.");
    drop(new File(["export {}"], "other.ts"));
    await screen.findByRole("heading", { name: "other.ts" });
    expect(screen.queryByText("Also uses")).toBeNull();
  });

  it("downloads the files used by the one from GitHub, also through other files", async () => {
    vi.mocked(api.fetchGithubFile).mockResolvedValue({ sourceName: "Cart.tsx", sourceCode: CART });
    vi.mocked(api.fetchRelatedFiles).mockImplementation(async (_, paths) =>
      paths.includes("ui/Button")
        ? [{ name: "ui/Button.tsx", code: 'import "./Icon"' }]
        : paths.includes("ui/Icon")
          ? [{ name: "ui/Icon.tsx", code: "" }]
          : [],
    );
    render(<StudioPage />);
    await userEvent.click(screen.getByRole("button", { name: "From GitHub" }));
    await userEvent.type(screen.getByLabelText(/Link to a file/), "https://github.com/a/b/blob/main/Cart.tsx{Enter}");
    await screen.findByText("ui/Icon.tsx");
    await screen.findByText("Missing price. Drop the file to add it.");
    expect(vi.mocked(api.fetchRelatedFiles).mock.calls.map(([, paths]) => paths)).toEqual([["ui/Button", "price"], ["ui/Icon"]]);
  });

  it("keeps the opened file when the others cannot be downloaded", async () => {
    vi.mocked(api.fetchGithubFile).mockResolvedValue({ sourceName: "Cart.tsx", sourceCode: CART });
    vi.mocked(api.fetchRelatedFiles).mockRejectedValue(new Error());
    render(<StudioPage />);
    await userEvent.click(screen.getByRole("button", { name: "From GitHub" }));
    await userEvent.type(screen.getByLabelText(/Link to a file/), "https://github.com/a/b/blob/main/Cart.tsx{Enter}");
    await screen.findByText(/Could not reach the backend/);
    screen.getByText("Missing Button and price. Drop the files to add them.");
    expect(source().value).toBe(CART);
  });

  it("opens them with a saved run", async () => {
    vi.mocked(api.getRun).mockResolvedValue({
      ...RUN,
      sourceCode: "class Basket { Price price; }",
      otherFiles: [{ name: "Price.java", code: "class Price {}" }],
    });
    render(<StudioPage />);
    await userEvent.click(screen.getByRole("button", { name: "History" }));
    await userEvent.click(await screen.findByRole("button", { name: /^Basket\.java/ }));
    await screen.findByText("Price.java");
  });
});

describe("history", () => {
  async function openHistory() {
    render(<StudioPage />);
    await userEvent.click(screen.getByRole("button", { name: "History" }));
    const dialog = screen.getByRole("dialog");
    await within(dialog).findByText("Basket.java");
    return within(dialog);
  }

  it("opens a saved run", async () => {
    const history = await openHistory();
    await userEvent.click(history.getByRole("button", { name: /^Basket\.java/ }));
    await waitFor(() => expect(source().value).toBe(RUN.sourceCode));
    expect(screen.queryByRole("dialog")).toBeNull();
  });

  it("deletes a run only after confirmation", async () => {
    const history = await openHistory();
    await userEvent.click(history.getByRole("button", { name: "Delete Basket.java" }));
    expect(api.deleteRun).not.toHaveBeenCalled();
    await userEvent.click(history.getByRole("button", { name: "Confirm: delete Basket.java" }));
    expect(api.deleteRun).toHaveBeenCalledWith("run-1");
    await history.findByText(/No runs yet/);
  });

  it("explains who sees the runs", async () => {
    const history = await openHistory();
    history.getByText(/Only this browser sees these runs/);
  });
});

it("starts dark and remembers the light theme", async () => {
  render(<StudioPage />);
  await userEvent.click(screen.getByRole("button", { name: "Switch to light theme" }));
  expect(document.documentElement.dataset.theme).toBe("light");
  expect(localStorage.getItem("theme")).toBe("light");
});
