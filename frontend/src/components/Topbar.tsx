import type { Theme } from "../lib/theme";
import { Button } from "./Button";

interface Props {
  theme: Theme;
  busy: boolean;
  onToggleTheme: () => void;
  onOpenSample: () => void;
  onOpenHistory: () => void;
}

export function Topbar({ theme, busy, onToggleTheme, onOpenSample, onOpenHistory }: Props) {
  const themeLabel = theme === "dark" ? "Switch to light theme" : "Switch to dark theme";
  return (
    <header className="flex h-[52px] shrink-0 items-center gap-1 border-b border-line bg-bg pr-3 pl-4 max-md:sticky max-md:top-0 max-md:z-10 max-md:pr-1">
      <h1 className="mr-auto flex items-center gap-2 text-sm whitespace-nowrap">
        <svg width="18" height="18" viewBox="0 0 24 24" className="icon" aria-hidden="true">
          <path d="M8 4H5v16h3M16 4h3v16h-3" />
          <path d="m8.5 12.5 2.5 2.5 4.5-5.5" />
        </svg>
        Unit Test Studio
      </h1>
      <Button aria-haspopup="dialog" disabled={busy} onClick={onOpenHistory}>
        History
      </Button>
      <Button disabled={busy} onClick={onOpenSample}>
        Sample file
      </Button>
      <Button className="w-[30px] px-0! max-md:w-11" aria-label={themeLabel} title={themeLabel} onClick={onToggleTheme}>
        <svg width="16" height="16" viewBox="0 0 24 24" className="icon" aria-hidden="true">
          {theme === "dark" ? (
            <>
              <circle cx="12" cy="12" r="4" />
              <path d="M12 3v2M12 19v2M3 12h2M19 12h2M5.6 5.6 7 7M17 17l1.4 1.4M18.4 5.6 17 7M7 17l-1.4 1.4" />
            </>
          ) : (
            <path d="M20 14.5A8.5 8.5 0 0 1 9.5 4a8.5 8.5 0 1 0 10.5 10.5z" />
          )}
        </svg>
      </Button>
    </header>
  );
}
