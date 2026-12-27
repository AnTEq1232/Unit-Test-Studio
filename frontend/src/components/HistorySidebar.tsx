import { useEffect, useRef, useState } from "react";
import { deleteRun, errorMessage, getRun, isNotFound, listRuns } from "../api/client";
import type { TestRun, TestRunSummary } from "../api/types";
import { Button } from "./Button";

interface Props {
  currentId: string | null;
  onOpenRun: (run: TestRun) => void;
  onDeleted: (id: string) => void;
  onClose: () => void;
}

/** Rendered only while open, so the list is always loaded afresh. */
export function HistorySidebar({ currentId, onOpenRun, onDeleted, onClose }: Props) {
  const dialog = useRef<HTMLDialogElement>(null);
  const [runs, setRuns] = useState<TestRunSummary[] | null>(null);
  const [error, setError] = useState("");
  const [confirming, setConfirming] = useState<string | null>(null);

  useEffect(() => {
    dialog.current?.showModal();
    let ignore = false;
    listRuns().then(
      (loaded) => !ignore && setRuns(loaded),
      (failure) => !ignore && setError(errorMessage(failure)),
    );
    return () => {
      ignore = true;
    };
  }, []);

  function remove(id: string) {
    setRuns((list) => list?.filter((run) => run.id !== id) ?? null);
    onDeleted(id);
  }

  async function open(id: string) {
    setError("");
    try {
      onOpenRun(await getRun(id));
      dialog.current?.close();
    } catch (failure) {
      setError(errorMessage(failure));
    }
  }

  async function onDelete(id: string) {
    if (confirming !== id) {
      setConfirming(id);
      return;
    }
    setConfirming(null);
    setError("");
    try {
      await deleteRun(id);
      remove(id);
    } catch (failure) {
      // It may have been deleted in another tab
      if (isNotFound(failure)) remove(id);
      else setError(errorMessage(failure));
    }
  }

  return (
    <dialog
      ref={dialog}
      aria-labelledby="history-title"
      onClose={onClose}
      onClick={(event) => event.target === dialog.current && dialog.current.close()}
      className="drawer fixed inset-y-0 right-0 left-auto m-0 h-dvh max-h-none w-[min(340px,100%)] flex-col border-l border-line bg-surface p-0 text-ink"
    >
      <div className="flex h-[52px] shrink-0 items-center justify-between border-b border-line pr-2 pl-4">
        <h2 id="history-title">History</h2>
        <Button onClick={() => dialog.current?.close()}>Close</Button>
      </div>
      {error && (
        <p role="alert" className="border-b border-line px-4 py-2.5 text-danger">
          {error}
        </p>
      )}
      <div className="min-h-0 flex-1 overflow-auto p-2">
        {runs?.length === 0 && (
          <p className="p-2 text-muted">No runs yet. Each time you generate tests, the run is saved here.</p>
        )}
        <ul>
          {runs?.map((run) => (
            <li key={run.id} className={`group flex items-center rounded-md hover:bg-raised ${run.id === currentId ? "bg-raised" : ""}`}>
              <button type="button" onClick={() => open(run.id)} aria-current={run.id === currentId || undefined} className="min-w-0 flex-1 rounded-md p-2 text-left">
                <span className="block truncate font-mono text-[12.5px] font-medium">{run.sourceName}</span>
                <span className={`text-xs group-hover:text-ink ${run.id === currentId ? "" : "text-muted"}`}>{formatDate(run.createdAt)}</span>
              </button>
              <Button
                className={confirming === run.id ? "text-danger! " : ""}
                aria-label={`${confirming === run.id ? "Confirm: delete" : "Delete"} ${run.sourceName}`}
                onClick={() => onDelete(run.id)}
              >
                {confirming === run.id ? "Confirm" : "Delete"}
              </Button>
            </li>
          ))}
        </ul>
      </div>
      <p className="border-t border-line px-4 py-3.5 text-xs text-muted">
        Only this browser sees these runs. They are deleted after 30 days, and clearing cookies removes your access.
      </p>
    </dialog>
  );
}

function formatDate(iso: string): string {
  const date = new Date(iso);
  const time = date.toLocaleTimeString("en-GB", { hour: "2-digit", minute: "2-digit" });
  const yesterday = new Date();
  yesterday.setDate(yesterday.getDate() - 1);
  if (date.toDateString() === new Date().toDateString()) return `Today, ${time}`;
  if (date.toDateString() === yesterday.toDateString()) return `Yesterday, ${time}`;
  return `${date.toLocaleDateString("en-GB", { day: "numeric", month: "long" })}, ${time}`;
}
