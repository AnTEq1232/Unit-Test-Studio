import { useEffect, useEffectEvent, useState } from "react";
import { errorMessage, generateTests, listRuns, repairTests, runTests } from "../api/client";
import type { Framework, TestRun } from "../api/types";
import { HistorySidebar } from "../components/HistorySidebar";
import { ResultPanel } from "../components/ResultPanel";
import { SourcePanel } from "../components/SourcePanel";
import { Topbar } from "../components/Topbar";
import { frameworkFor, MAX_CHARACTERS, nameForPastedCode, readCodeFile, TOO_LONG } from "../lib/files";
import { SAMPLES } from "../lib/samples";
import { useTheme } from "../lib/theme";
import { useFileDrop } from "../lib/useFileDrop";

/** The name is empty for pasted code, and the link is set only for files from GitHub. */
interface Source {
  code: string;
  name: string;
  url: string | null;
}

/** What happens to the tests of one run, or the reason why they could not be run. */
interface ExecutionState {
  runId: string;
  activity: "running" | "repairing" | null;
  problem: string | null;
}

const NOTHING: Source = { code: "", name: "", url: null };

export function StudioPage() {
  const [theme, toggleTheme] = useTheme();
  const [source, setSource] = useState(NOTHING);
  const [framework, setFramework] = useState<Framework>("JAVA_JUNIT5");
  const [run, setRun] = useState<TestRun | null>(null);
  const [execution, setExecution] = useState<ExecutionState | null>(null);
  const [busy, setBusy] = useState(false);
  const [fetching, setFetching] = useState(false);
  const [error, setError] = useState("");
  const [historyOpen, setHistoryOpen] = useState(false);

  const tooLong = source.code.length > MAX_CHARACTERS;
  // A file from GitHub replaces the code when it arrives, so it has to arrive before generating
  const canGenerate = !busy && !fetching && !tooLong && source.code.trim() !== "";

  // The first answer sets the CSRF cookie. If it fails, the next action reports the problem.
  useEffect(() => {
    listRuns().catch(() => {});
  }, []);

  function openSource(next: Source, nextFramework: Framework, nextRun: TestRun | null = null) {
    setSource({ ...next, code: next.code.replace(/\r\n?/g, "\n") });
    setFramework(nextFramework);
    setRun(nextRun);
    setError("");
  }

  async function openDropped(files: File[]) {
    if (busy || historyOpen || files.length === 0) return;
    if (files.length > 1) {
      setError("Drop one file at a time.");
      return;
    }
    try {
      const code = await readCodeFile(files[0]);
      openSource({ code, name: files[0].name, url: null }, frameworkFor(files[0].name));
    } catch (failure) {
      setError((failure as Error).message);
    }
  }

  async function generate() {
    if (!canGenerate) return;
    const sourceName = source.name || nameForPastedCode(source.code, framework);
    setBusy(true);
    setError("");
    setRun(null);
    try {
      const generated = await generateTests({ sourceCode: source.code, sourceName, sourceUrl: source.url, framework });
      setRun(generated);
      if (generated.framework === "JAVA_JUNIT5") void execute(generated.id);
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setBusy(false);
    }
  }

  /** The person can open other code in the meantime, so the result is shown only with its own run. */
  async function execute(runId: string) {
    const update = (executed: TestRun) => setRun((current) => (current?.id === runId ? executed : current));
    const report = (activity: ExecutionState["activity"], problem: string | null = null) =>
      setExecution((current) => (current?.runId === runId ? { runId, activity, problem } : current));

    setExecution({ runId, activity: "running", problem: null });
    let executed: TestRun;
    try {
      executed = await runTests(runId);
      update(executed);
    } catch (failure) {
      report(null, errorMessage(failure));
      return;
    }
    if (executed.repair === "POSSIBLE") {
      report("repairing");
      // The first tests stay on the screen, so a failure needs no message of its own
      await repairTests(runId).then(update, () => {});
    }
    report(null);
  }

  const dragging = useFileDrop(openDropped);

  const onShortcut = useEffectEvent((event: KeyboardEvent) => {
    if (event.key !== "Enter" || !(event.ctrlKey || event.metaKey) || historyOpen) return;
    event.preventDefault();
    event.stopPropagation();
    if (!event.repeat) void generate();
  });
  // In the capture phase, before the editor uses the same keys to add a line
  useEffect(() => {
    const listener = (event: KeyboardEvent) => onShortcut(event);
    window.addEventListener("keydown", listener, true);
    return () => window.removeEventListener("keydown", listener, true);
  }, []);

  return (
    <div className="flex h-dvh flex-col max-md:h-auto max-md:min-h-dvh">
      <Topbar
        theme={theme}
        busy={busy}
        onToggleTheme={toggleTheme}
        onOpenSample={() => openSource({ ...SAMPLES[framework], url: null }, framework)}
        onOpenHistory={() => setHistoryOpen(true)}
      />
      <main className="grid min-h-0 flex-1 gap-2 p-2 max-md:auto-rows-[max(420px,calc(100dvh-90px))] md:grid-cols-2 md:grid-rows-[minmax(0,1fr)]">
        <SourcePanel
          name={source.name}
          code={source.code}
          framework={framework}
          theme={theme}
          error={tooLong ? TOO_LONG : error}
          busy={busy}
          canGenerate={canGenerate}
          dragging={dragging && !busy && !historyOpen}
          onCodeChange={(code, replaced) => {
            // Code pasted over a file no longer belongs to that file
            setSource(replaced || code === "" ? { ...NOTHING, code } : { ...source, code });
            setError("");
          }}
          onFrameworkChange={setFramework}
          onFetchingChange={setFetching}
          onFetched={(file, url) =>
            openSource({ code: file.sourceCode, name: file.sourceName, url }, frameworkFor(file.sourceName))
          }
          onGenerate={generate}
        />
        <ResultPanel
          run={run}
          activity={execution?.runId === run?.id ? (execution?.activity ?? null) : null}
          runProblem={execution?.runId === run?.id ? (execution?.problem ?? null) : null}
          busy={busy}
          theme={theme}
        />
      </main>
      <p role="status" className="sr-only">
        {busy ? "Generating tests" : run ? "Tests are ready" : ""}
      </p>
      {historyOpen && (
        <HistorySidebar
          currentId={run?.id ?? null}
          onOpenRun={(opened) =>
            openSource({ code: opened.sourceCode, name: opened.sourceName, url: opened.sourceUrl }, opened.framework, opened)
          }
          onDeleted={(id) => id === run?.id && setRun(null)}
          onClose={() => setHistoryOpen(false)}
        />
      )}
    </div>
  );
}
