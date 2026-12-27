import { useEffect, useRef, useState } from "react";
import type { KeyboardEvent } from "react";
import type { TestRun } from "../api/types";
import { NOT_RUN, summarize, type ExecutionSummary } from "../lib/execution";
import { downloadText, testFileName } from "../lib/files";
import { findTest, type LineRange } from "../lib/findTest";
import type { Theme } from "../lib/theme";
import { Button, SwapLabel } from "./Button";
import { CodeEditor } from "./CodeEditor";
import { EdgeCasesList } from "./EdgeCasesList";
import { ResultMark } from "./ResultMark";

type Tab = "tests" | "explanations";

interface Props {
  run: TestRun | null;
  /** What the application is doing with the tests right now. */
  activity: "running" | "repairing" | null;
  /** Why the tests could not be run. */
  runProblem: string | null;
  busy: boolean;
  theme: Theme;
}

export function ResultPanel({ run, activity, runProblem, busy, theme }: Props) {
  return (
    <section className="panel" aria-label="Generated tests" aria-busy={busy}>
      {run && !busy ? (
        <Result key={run.id} run={run} summary={summaryOf(run, activity, runProblem)} theme={theme} />
      ) : (
        <>
          <div className="flex h-11 shrink-0 items-center border-b border-line px-4 max-md:h-[52px]">
            <h2>Tests</h2>
          </div>
          <div className="relative min-h-0 flex-1">{busy ? <Loading /> : <Empty />}</div>
        </>
      )}
    </section>
  );
}

function summaryOf(run: TestRun, activity: Props["activity"], runProblem: string | null): ExecutionSummary {
  if (activity === "repairing") {
    return { text: "Some tests are written incorrectly. Fixing the tests… This can take a few minutes." };
  }
  if (run.execution) return summarize(run.execution, run.repair);
  if (activity === "running") return { text: "Running the tests…" };
  return { text: runProblem ? `Not run: ${runProblem}` : NOT_RUN };
}

function Result({ run, summary, theme }: { run: TestRun; summary: ExecutionSummary; theme: Theme }) {
  const [tab, setTab] = useState<Tab>("tests");
  const [highlight, setHighlight] = useState<{ code: string; lines: LineRange } | null>(null);
  const [copy, setCopy] = useState<"idle" | "copied" | "failed">("idle");
  // A result that arrives while the person is waiting gets attention, and one from the history does not
  const [openedBeforeResult] = useState(run.execution === null);
  const timer = useRef<ReturnType<typeof setTimeout>>(undefined);
  const fileName = testFileName(run);
  // After a repair the same lines may hold another test
  const shownHighlight = highlight?.code === run.generatedTestCode ? highlight.lines : null;

  useEffect(() => () => clearTimeout(timer.current), []);

  async function copyCode() {
    try {
      await navigator.clipboard.writeText(run.generatedTestCode);
      setCopy("copied");
    } catch {
      setCopy("failed");
    }
    clearTimeout(timer.current);
    timer.current = setTimeout(() => setCopy("idle"), 1600);
  }

  function openTab(next: Tab) {
    setTab(next);
    setHighlight(null);
  }

  function showTest(lines: LineRange) {
    setTab("tests");
    setHighlight({ code: run.generatedTestCode, lines });
    // The clicked explanation disappears, so the focus moves to the tab that replaced it
    document.getElementById("tab-tests")?.focus();
  }

  function onTabKey(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key !== "ArrowLeft" && event.key !== "ArrowRight") return;
    const next: Tab = tab === "tests" ? "explanations" : "tests";
    openTab(next);
    document.getElementById(`tab-${next}`)?.focus();
  }

  const tabProps = (id: Tab) => ({
    id: `tab-${id}`,
    type: "button" as const,
    role: "tab",
    "aria-selected": tab === id,
    "aria-controls": "result-view",
    tabIndex: tab === id ? 0 : -1,
    onClick: () => openTab(id),
    className: `${id === "tests" ? "min-w-0" : "shrink-0"} border-b-2 font-medium whitespace-nowrap -outline-offset-2 ${tab === id ? "border-accent text-ink" : "border-transparent text-muted hover:text-ink"}`,
  });

  return (
    <>
      <div className="flex min-h-11 shrink-0 flex-wrap items-stretch gap-x-1 border-b border-line pr-2 pl-4 lg:flex-nowrap">
        <div role="tablist" aria-label="Result" onKeyDown={onTabKey} className="mr-auto flex min-w-0 gap-4 max-lg:h-11 max-lg:basis-full">
          <button {...tabProps("tests")}>
            <span className="block truncate font-mono text-[12.5px]">{fileName}</span>
          </button>
          <button {...tabProps("explanations")}>
            What is tested <span className="ml-0.5 text-muted tabular-nums">{run.edgeCases.length}</span>
          </button>
        </div>
        <Button className="self-center max-lg:mb-1.5 max-lg:-ml-2.5" onClick={copyCode}>
          <SwapLabel first="Copy code" second={copy === "failed" ? "Copy failed" : "Copied!"} swapped={copy !== "idle"} />
        </Button>
        <Button className="self-center max-lg:mb-1.5" onClick={() => downloadText(fileName, run.generatedTestCode)}>
          Download
        </Button>
        <span role="status" className="sr-only">
          {copy === "copied" ? "Copied" : copy === "failed" ? "The browser did not allow copying" : ""}
        </span>
      </div>
      <div id="result-view" role="tabpanel" aria-labelledby={`tab-${tab}`} className="min-h-0 flex-1 overflow-auto">
        {tab === "tests" ? (
          <CodeEditor label="Generated tests" value={run.generatedTestCode} framework={run.framework} theme={theme} highlight={shownHighlight} readOnly />
        ) : (
          <EdgeCasesList
            edgeCases={run.edgeCases}
            results={run.execution?.tests ?? []}
            linesOf={(testName) => findTest(run.generatedTestCode, testName, run.framework)}
            onShowTest={showTest}
          />
        )}
      </div>
      <p
        role="status"
        className={`relative flex min-h-[54px] shrink-0 items-center gap-2 border-t border-line px-4 py-2 text-xs ${summary.passed ? "text-ink" : "text-muted"} ${summary.passed && openedBeforeResult ? "pulse" : ""}`}
      >
        {summary.passed && <ResultMark passed />}
        <span className="min-w-0 wrap-anywhere">
          {summary.problem && <span className="text-danger">{summary.problem} </span>}
          {summary.text}
        </span>
      </p>
    </>
  );
}

function Empty() {
  return (
    <div className="grid h-full place-content-center justify-items-center gap-3.5 p-6 text-center text-muted">
      <svg width="28" height="28" viewBox="0 0 24 24" className="icon" aria-hidden="true">
        <path d="M4 6h9M4 10h14M8 14h9M8 18h6" />
      </svg>
      <p className="max-w-[34ch] text-sm text-balance">Paste code on the left or drop a file to generate tests.</p>
    </div>
  );
}

const LINE_WIDTHS = [34, 48, 0, 58, 44, 52, 0, 30, 66, 51, 57, 26, 0, 40, 62, 46, 33, 0, 54, 39, 60, 45, 0, 37, 55, 49, 28, 0, 43, 58, 36, 50, 0, 47, 31, 56];

function Loading() {
  const [seconds, setSeconds] = useState(0);
  useEffect(() => {
    const started = Date.now();
    const timer = setInterval(() => setSeconds(Math.floor((Date.now() - started) / 1000)), 500);
    return () => clearInterval(timer);
  }, []);

  return (
    <div className="absolute inset-0 overflow-hidden">
      <div aria-hidden="true" className="pt-3.5 pr-6 pl-14">
        {LINE_WIDTHS.map((width, index) => (
          <div key={index} className="mb-[12.8px] h-2 rounded-xs bg-raised" style={{ width: `${width}%` }} />
        ))}
      </div>
      <div aria-hidden="true" className="scan absolute inset-0 border-t border-accent/55" />
      <div className="absolute inset-0 grid place-items-center p-4">
        <p className="rounded-lg border border-line bg-surface px-3.5 py-2.5 text-center text-muted">
          <span className="block font-medium text-ink tabular-nums">
            Waiting for Gemini, {Math.floor(seconds / 60)}:{String(seconds % 60).padStart(2, "0")}
          </span>
          On the free plan this can take up to 5 minutes.
        </p>
      </div>
    </div>
  );
}
