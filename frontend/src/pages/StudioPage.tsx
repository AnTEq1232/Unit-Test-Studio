import { useEffect, useEffectEvent, useMemo, useState } from "react";
import { errorMessage, fetchRelatedFiles, generateTests, listRuns, repairTests, runTests } from "../api/client";
import type { CodeFile, Framework, GithubFile, TestRun } from "../api/types";
import { HistorySidebar } from "../components/HistorySidebar";
import { ResultPanel } from "../components/ResultPanel";
import { SourcePanel } from "../components/SourcePanel";
import { Topbar } from "../components/Topbar";
import { frameworkFor, MAX_CHARACTERS, nameForPastedCode, readCodeFile, TOO_LONG } from "../lib/files";
import { aliasRootFor, asDropped, chooseMain, isIndex, limitProblem, linkFiles, MAX_FILES } from "../lib/projectFiles";
import type { ProjectFile } from "../lib/projectFiles";
import { SAMPLES } from "../lib/samples";
import { useTheme } from "../lib/theme";
import { useFileDrop } from "../lib/useFileDrop";

/** The name is empty for pasted code, and the link is set only for files from GitHub. */
interface Source {
  code: string;
  name: string;
  url: string | null;
  /** Files that the code may use. The ones it does not use now are neither shown nor sent. */
  others: ProjectFile[];
}

/** What happens to the tests of one run, or the reason why they could not be run. */
interface ExecutionState {
  runId: string;
  activity: "running" | "repairing" | null;
  problem: string | null;
}

const NOTHING: Source = { code: "", name: "", url: null, others: [] };

/** A file rarely leads to another one through more steps. */
const MAX_SEARCHES = 8;

export function StudioPage() {
  const [theme, toggleTheme] = useTheme();
  const [source, setSource] = useState(NOTHING);
  const [openName, setOpenName] = useState<string | null>(null);
  const [framework, setFramework] = useState<Framework>("JAVA_JUNIT5");
  const [run, setRun] = useState<TestRun | null>(null);
  const [execution, setExecution] = useState<ExecutionState | null>(null);
  const [busy, setBusy] = useState(false);
  const [fetching, setFetching] = useState(false);
  const [error, setError] = useState("");
  const [historyOpen, setHistoryOpen] = useState(false);

  const sourceName = source.name || nameForPastedCode(source.code, framework);
  const { used, origins, missing } = useMemo(
    () => linkFiles({ name: sourceName, code: source.code }, source.others, framework, aliasRootFor(source.url)),
    [sourceName, source, framework],
  );
  // A file that the code no longer uses gives way to the tested one
  const openFile = used.find((file) => file.name === openName) ?? null;
  const problem = source.code.length > MAX_CHARACTERS ? TOO_LONG : limitProblem(source.code, used);
  // A file from GitHub replaces the code when it arrives, so it has to arrive before generating
  const canGenerate = !busy && !fetching && !problem && source.code.trim() !== "";

  // The first answer sets the CSRF cookie. If it fails, the next action reports the problem.
  useEffect(() => {
    listRuns().catch(() => {});
  }, []);

  function openSource(next: Source, nextFramework: Framework, nextRun: TestRun | null = null) {
    setSource({ ...next, code: withSimpleLines(next.code) });
    setOpenName(null);
    setFramework(nextFramework);
    setRun(nextRun);
    setError("");
  }

  function changeCode(code: string, replaced: boolean) {
    if (openFile) {
      const origin = origins[used.indexOf(openFile)];
      setSource({ ...source, others: source.others.map((other) => (other === origin ? { ...other, code } : other)) });
    } else {
      // Code pasted over a file no longer belongs to that file
      setSource(replaced || code === "" ? { ...NOTHING, code } : { ...source, code });
    }
    setError("");
  }

  async function openDropped(files: File[]) {
    if (busy || historyOpen || files.length === 0) return;
    let dropped: CodeFile[];
    try {
      dropped = await Promise.all(files.map(async (file) => ({ name: file.name, code: withSimpleLines(await readCodeFile(file)) })));
    } catch (failure) {
      setError((failure as Error).message);
      return;
    }
    if (addToSource(dropped)) return;
    const main = chooseMain(dropped);
    const others = asDropped(dropped.filter((file) => file !== main));
    openSource({ ...main, url: null, others }, frameworkFor(main.name));
    reportUnused(main, others, linkFiles(main, others, frameworkFor(main.name)).origins);
  }

  /** Returns false when the open code uses none of the files, so they are something new. */
  function addToSource(dropped: CodeFile[]): boolean {
    const main = { name: sourceName, code: source.code };
    if (main.code.trim() === "" || dropped.some((file) => file.name === main.name)) return false;
    const added = asDropped(dropped);
    const isDropped = (name: string) => dropped.some((file) => name === file.name || name.endsWith(`/${file.name}`));
    // Either a missing file, or a newer version of one that is already there
    for (const kept of [source.others, source.others.filter((file) => !isDropped(file.name))]) {
      const others = [...kept, ...added];
      const linked = linkFiles(main, others, framework, aliasRootFor(source.url)).origins;
      if (added.some((file) => linked.includes(file))) {
        setSource({ ...source, others: others.filter((file) => !added.includes(file) || linked.includes(file) || isIndex(file.name)) });
        setError("");
        reportUnused(main, added, linked);
        return true;
      }
    }
    return false;
  }

  function reportUnused(main: CodeFile, added: ProjectFile[], linked: ProjectFile[]) {
    const unused = added.filter((file) => !linked.includes(file) && !isIndex(file.name)).map((file) => file.name);
    if (unused.length > 0) {
      setError(`Not added, because ${main.name} does not use ${unused.length === 1 ? "it" : "them"}: ${unused.join(", ")}.`);
    }
  }

  async function openFetched(file: GithubFile, url: string) {
    const main = { name: file.sourceName, code: file.sourceCode };
    const nextFramework = frameworkFor(main.name);
    openSource({ ...main, url, others: [] }, nextFramework);
    let others: CodeFile[] = [];
    const tried = new Set<string>();
    try {
      for (let search = 0; search < MAX_SEARCHES && others.length < MAX_FILES; search++) {
        const { wanted } = linkFiles(main, others, nextFramework, aliasRootFor(url));
        const paths = wanted.filter((path) => !tried.has(path)).slice(0, MAX_FILES);
        if (paths.length === 0) break;
        paths.forEach((path) => tried.add(path));
        const found = await fetchRelatedFiles(url, paths);
        others = [...others, ...found.map(({ name, code }) => ({ name, code: withSimpleLines(code) }))].slice(0, MAX_FILES);
        // Other code may have been opened in the meantime
        setSource((current) => (current.url === url ? { ...current, others } : current));
      }
    } catch (failure) {
      setError(errorMessage(failure));
    }
  }

  async function generate() {
    if (!canGenerate) return;
    setBusy(true);
    setError("");
    setRun(null);
    try {
      const generated = await generateTests({
        sourceCode: source.code,
        sourceName,
        sourceUrl: source.url,
        framework,
        otherFiles: used,
      });
      setRun(generated);
      void execute(generated.id);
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
        onOpenSample={() => openSource({ ...SAMPLES[framework], url: null, others: [] }, framework)}
        onOpenHistory={() => setHistoryOpen(true)}
      />
      <main className="grid min-h-0 flex-1 gap-2 p-2 max-md:auto-rows-[max(420px,calc(100dvh-90px))] md:grid-cols-2 md:grid-rows-[minmax(0,1fr)]">
        <SourcePanel
          name={source.name}
          code={source.code}
          others={used}
          openFile={openFile}
          missing={missing}
          framework={framework}
          theme={theme}
          error={problem || error}
          busy={busy}
          fetching={fetching}
          canGenerate={canGenerate}
          dragging={dragging && !busy && !historyOpen}
          onCodeChange={changeCode}
          onFrameworkChange={setFramework}
          onFetchingChange={setFetching}
          onFetched={openFetched}
          onOpenFile={(file) => setOpenName(file?.name ?? null)}
          onRemoveOther={(file) => {
            if (file === openFile) setOpenName(null);
            const removed = origins[used.indexOf(file)];
            setSource({ ...source, others: source.others.filter((other) => other !== removed) });
            setError("");
          }}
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
            openSource(
              { code: opened.sourceCode, name: opened.sourceName, url: opened.sourceUrl, others: opened.otherFiles },
              opened.framework,
              opened,
            )
          }
          onDeleted={(id) => id === run?.id && setRun(null)}
          onClose={() => setHistoryOpen(false)}
        />
      )}
    </div>
  );
}

function withSimpleLines(code: string): string {
  return code.replace(/\r\n?/g, "\n");
}
