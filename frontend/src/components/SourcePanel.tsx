import type { CodeFile, Framework, GithubFile } from "../api/types";
import { MAX_CHARACTERS } from "../lib/files";
import type { Theme } from "../lib/theme";
import { Button, SwapLabel } from "./Button";
import { CodeEditor } from "./CodeEditor";
import { GithubImportBar } from "./GithubImportBar";
import { FileName, OtherFiles } from "./OtherFiles";

const SHORTCUT = /Mac|iPhone|iPad/.test(navigator.platform) ? "⌘ Enter" : "Ctrl Enter";

interface Props {
  name: string;
  code: string;
  others: CodeFile[];
  /** The other file shown in the editor, or null for the tested one. */
  openFile: CodeFile | null;
  missing: string[];
  framework: Framework;
  theme: Theme;
  error: string;
  busy: boolean;
  fetching: boolean;
  canGenerate: boolean;
  dragging: boolean;
  onCodeChange: (code: string, replaced: boolean) => void;
  onFrameworkChange: (framework: Framework) => void;
  onFetchingChange: (fetching: boolean) => void;
  onFetched: (file: GithubFile, url: string) => Promise<void>;
  /** Gets null for the tested file. */
  onOpenFile: (file: CodeFile | null) => void;
  onRemoveOther: (file: CodeFile) => void;
  onGenerate: () => void;
}

export function SourcePanel(props: Props) {
  const { name, others, openFile, missing, framework, theme, error, busy, fetching, canGenerate, dragging } = props;
  const code = openFile?.code ?? props.code;
  return (
    <section className="panel" aria-label="Your code">
      <div className="flex h-11 shrink-0 items-center gap-1 border-b border-line pr-2 pl-4 max-md:h-[52px]">
        <h2
          className={`mr-auto ${others.length > 0 ? "flex min-w-0 self-stretch" : "truncate"} ${name ? "font-mono text-[12.5px] font-medium tracking-normal" : ""}`}
        >
          {others.length > 0 ? (
            <FileName name={name || "Your code"} open={!openFile} onOpen={() => props.onOpenFile(null)} />
          ) : (
            name || "Your code"
          )}
        </h2>
        <GithubImportBar disabled={busy} onLoadingChange={props.onFetchingChange} onFetched={props.onFetched} />
        <label className="relative shrink-0">
          <span className="sr-only">Test framework</span>
          <select
            value={framework}
            disabled={busy}
            onChange={(event) => props.onFrameworkChange(event.target.value as Framework)}
            className="h-[30px] appearance-none rounded-md border border-line bg-surface pr-7 pl-2.5 font-medium max-md:h-11 max-md:text-base"
          >
            <option value="JAVA_JUNIT5">JUnit 5</option>
            <option value="TS_VITEST">Vitest</option>
          </select>
          <svg width="14" height="14" viewBox="0 0 24 24" aria-hidden="true" className="icon pointer-events-none absolute top-1/2 right-2 -translate-y-1/2 text-muted">
            <path d="m6 9 6 6 6-6" />
          </svg>
        </label>
      </div>

      <OtherFiles
        files={others}
        missing={missing}
        searching={fetching}
        disabled={busy || fetching}
        openName={openFile?.name ?? null}
        onOpen={props.onOpenFile}
        onRemove={props.onRemoveOther}
      />

      <div className="min-h-0 flex-1">
        <CodeEditor
          label={openFile ? `Source code of ${openFile.name}` : "Source code"}
          path={openFile ? `other/${encodeURIComponent(openFile.name)}` : "tested"}
          value={code}
          framework={framework}
          theme={theme}
          // The files that are still arriving from GitHub would replace the changes
          readOnly={busy || (fetching && openFile !== null)}
          placeholder="Paste Java or TypeScript, or drop a file"
          onChange={props.onCodeChange}
        />
      </div>

      {error && (
        <p role="alert" className="border-t border-line px-4 py-2.5 text-danger">
          {error}
        </p>
      )}
      <div className="flex min-h-[54px] shrink-0 items-center gap-x-4 gap-y-2 border-t border-line py-2 pr-2.5 pl-4 text-xs leading-snug text-muted max-lg:flex-wrap">
        <p className="max-w-[52ch] flex-1 text-pretty max-lg:max-w-none max-lg:basis-full">
          {others.length > 0 ? "All these files are" : "Your code is"} sent to Google and saved in the history. Do not paste secrets or confidential code.
        </p>
        <span className={`ml-auto font-mono whitespace-nowrap ${code.length > MAX_CHARACTERS ? "text-danger" : ""}`}>
          {code.length.toLocaleString("en")} / {MAX_CHARACTERS.toLocaleString("en")}
        </span>
        <Button look="primary" className="text-[13px]" disabled={!canGenerate} onClick={props.onGenerate}>
          <SwapLabel first="Generate tests" second="Generating" swapped={busy} />
          <kbd className="rounded bg-black/20 px-1.5 font-sans text-[11px] leading-[18px] pointer-coarse:hidden">{SHORTCUT}</kbd>
        </Button>
      </div>

      {dragging && (
        <div className="pointer-events-none absolute inset-0 z-20 grid place-items-center bg-[color-mix(in_srgb,var(--surface)_88%,transparent)] p-2 text-sm font-medium">
          <span className="grid size-full place-items-center rounded-md border border-dashed border-accent">
            {missing.length > 0 ? "Drop the missing files to add them" : "Drop a file, or a few that belong together"}
          </span>
        </div>
      )}
    </section>
  );
}
