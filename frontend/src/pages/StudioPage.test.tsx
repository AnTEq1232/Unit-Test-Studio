import { fireEvent, render, screen, waitFor, within } from "@testing-library/react";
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
  generateTests: vi.fn(),
}));

const RUN: TestRun = {
  id: "run-1",
  sourceName: "Basket.java",
  sourceUrl: null,
  framework: "JAVA_JUNIT5",
  sourceCode: "class Basket {}",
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
    });
    expect(await screen.findByLabelText("Generated tests", { selector: "textarea" })).toHaveProperty("value", RUN.generatedTestCode);
    screen.getByText("These tests have not been run. Check them in your project.");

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

describe("opening code", () => {
  it("opens a dropped file and chooses its framework", async () => {
    render(<StudioPage />);
    drop(new File(["export const a = 1;\r\n"], "a.ts"));
    await screen.findByRole("heading", { name: "a.ts" });
    expect(source().value).toBe("export const a = 1;\n");
    expect(screen.getByLabelText("Test framework")).toHaveProperty("value", "TS_VITEST");
  });

  it("rejects several files and unsupported files", async () => {
    render(<StudioPage />);
    drop(new File(["a"], "a.ts"), new File(["b"], "b.ts"));
    expect((await screen.findByRole("alert")).textContent).toContain("one file");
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
