import type { CodeFile } from "../api/types";

interface Props {
  files: CodeFile[];
  missing: string[];
  /** The missing files are being looked for on GitHub. */
  searching: boolean;
  disabled: boolean;
  onRemove: (file: CodeFile) => void;
}

/** The files that the tested one uses, and the names of those that still have to be added. */
export function OtherFiles({ files, missing, searching, disabled, onRemove }: Props) {
  if (files.length === 0 && missing.length === 0) return null;
  return (
    <div className="flex max-h-40 min-h-9 shrink-0 flex-wrap items-center gap-x-3 overflow-y-auto border-b border-line px-4 py-1 text-xs text-muted">
      {files.length > 0 && (
        <>
          <span id="other-files">Also uses</span>
          <ul aria-labelledby="other-files" className="contents">
            {files.map((file) => (
              <li key={file.name} className="flex min-w-0 items-center font-mono text-ink">
                <span className="truncate" title={file.name}>
                  {file.name}
                </span>
                <button
                  type="button"
                  aria-label={`Remove ${file.name}`}
                  disabled={disabled}
                  onClick={() => onRemove(file)}
                  className="grid size-7 shrink-0 place-items-center rounded-md text-muted transition-colors duration-150 hover:text-ink disabled:opacity-50 max-md:size-11"
                >
                  <svg width="12" height="12" viewBox="0 0 24 24" aria-hidden="true" className="icon">
                    <path d="M6 6l12 12M18 6 6 18" />
                  </svg>
                </button>
              </li>
            ))}
          </ul>
        </>
      )}
      <p role="status" className={`ml-auto py-1 empty:hidden max-md:order-first max-md:w-full ${searching ? "" : "text-danger"}`}>
        {missing.length > 0 && (searching ? "Looking for the other files" : describeMissing(missing))}
      </p>
    </div>
  );
}

function describeMissing(names: string[]): string {
  const shown = names.length > 4 ? [...names.slice(0, 3), `${names.length - 3} more files`] : names;
  const list = shown.length === 1 ? shown[0] : `${shown.slice(0, -1).join(", ")} and ${shown.at(-1)}`;
  return `Missing ${list}. ${names.length === 1 ? "Drop the file to add it." : "Drop the files to add them."}`;
}
