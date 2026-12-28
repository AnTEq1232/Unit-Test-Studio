import { useEffect, useRef, useState } from "react";
import type { SubmitEvent } from "react";
import { errorMessage, fetchGithubFile } from "../api/client";
import type { GithubFile } from "../api/types";
import { Button, SwapLabel } from "./Button";

interface Props {
  disabled: boolean;
  onLoadingChange: (loading: boolean) => void;
  /** The form stays open until this ends. */
  onFetched: (file: GithubFile, url: string) => Promise<void>;
}

export function GithubImportBar({ disabled, onLoadingChange, onFetched }: Props) {
  const [open, setOpen] = useState(false);
  const [url, setUrl] = useState("");
  const [error, setError] = useState("");
  const [loading, setLoading] = useState(false);
  const box = useRef<HTMLDivElement>(null);
  const opener = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    if (!open) return;
    const onPointerDown = (event: PointerEvent) => {
      if (!box.current?.contains(event.target as Node)) setOpen(false);
    };
    document.addEventListener("pointerdown", onPointerDown);
    return () => document.removeEventListener("pointerdown", onPointerDown);
  }, [open]);

  async function submit(event: SubmitEvent) {
    event.preventDefault();
    // The form can still be open when the shortcut starts a generation
    if (loading || disabled) return;
    setLoading(true);
    onLoadingChange(true);
    setError("");
    try {
      const link = url.trim();
      await onFetched(await fetchGithubFile(link), link);
      setOpen(false);
      setUrl("");
    } catch (failure) {
      setError(errorMessage(failure));
    } finally {
      setLoading(false);
      onLoadingChange(false);
    }
  }

  return (
    <div
      ref={box}
      onKeyDown={(event) => {
        if (event.key === "Escape" && open) {
          setOpen(false);
          opener.current?.focus();
        }
      }}
    >
      <Button ref={opener} aria-expanded={open} disabled={disabled} onClick={() => setOpen(!open)}>
        From GitHub
      </Button>
      {open && (
        <form
          onSubmit={submit}
          className="absolute top-10 right-2 z-10 w-[min(400px,calc(100%-16px))] origin-top-right rounded-lg border border-line bg-raised p-3 transition duration-150 ease-out-strong motion-reduce:transition-none max-md:top-12 starting:scale-[0.97] starting:opacity-0"
        >
          <label htmlFor="github-link" className="mb-1.5 block text-muted">
            Link to a file in a public repository
          </label>
          <div className="flex gap-1.5">
            <input
              id="github-link"
              autoFocus
              value={url}
              onChange={(event) => setUrl(event.target.value)}
              inputMode="url"
              autoComplete="off"
              spellCheck={false}
              placeholder="https://github.com/…"
              className="h-[30px] min-w-0 flex-1 rounded-md border border-line bg-surface px-2.5 placeholder:text-muted max-md:h-11 max-md:text-base"
            />
            <Button look="outline" type="submit" disabled={loading || disabled}>
              <SwapLabel first="Fetch" second="Fetching" swapped={loading} />
            </Button>
          </div>
          {error && (
            <p role="alert" className="mt-2 text-danger">
              {error}
            </p>
          )}
        </form>
      )}
    </div>
  );
}
