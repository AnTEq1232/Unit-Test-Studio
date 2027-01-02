import Editor, { loader } from "@monaco-editor/react";
import * as monaco from "monaco-editor/editor";
import EditorWorker from "monaco-editor/editor/editor.worker?worker";
import "monaco-editor/features/bracketMatching/register";
import "monaco-editor/features/clipboard/register";
import "monaco-editor/features/comment/register";
import "monaco-editor/features/find/register";
import "monaco-editor/features/linesOperations/register";
import "monaco-editor/features/placeholderText/register";
import "monaco-editor/features/wordOperations/register";
import "monaco-editor/languages/definitions/java/register";
import "monaco-editor/languages/definitions/typescript/register";
import { useRef } from "react";
import type { Framework } from "../api/types";
import type { LineRange } from "../lib/findTest";
import type { Theme } from "../lib/theme";

// Served with the application. By default the wrapper would load the editor from a public CDN.
self.MonacoEnvironment = { getWorker: () => new EditorWorker() };
loader.config({ monaco });

defineTheme("studio-dark", "vs-dark", {
  surface: "#121216", ink: "#f4f4f6", muted: "#80808b", raised: "#1b1b21", line: "#232329",
  keyword: "a5aef0", string: "8fcbaa", type: "7cc4d8", number: "e0a87a", comment: "80808b", annotation: "d6c58f",
});
defineTheme("studio-light", "vs", {
  surface: "#ffffff", ink: "#18181b", muted: "#71717a", raised: "#f1f1f4", line: "#e4e4e7",
  keyword: "4a55b8", string: "1f7a4d", type: "17708a", number: "a8541a", comment: "71717a", annotation: "7a5f10",
});

// The editor measures characters once, so it has to do it again when its font arrives
void document.fonts.load("13px 'JetBrains Mono Variable'").then(() => monaco.editor.remeasureFonts());

const OPTIONS: monaco.editor.IStandaloneEditorConstructionOptions = {
  fontFamily: "'JetBrains Mono Variable', ui-monospace, monospace",
  fontLigatures: true,
  fontSize: 13,
  lineHeight: 1.6,
  padding: { top: 12, bottom: 12 },
  minimap: { enabled: false },
  scrollBeyondLastLine: false,
  automaticLayout: true,
  lineNumbersMinChars: 4,
  lineDecorationsWidth: 16,
  glyphMargin: false,
  folding: false,
  renderLineHighlight: "none",
  overviewRulerLanes: 0,
  overviewRulerBorder: false,
  hideCursorInOverviewRuler: true,
  occurrencesHighlight: "off",
  guides: { indentation: false },
  stickyScroll: { enabled: false },
  scrollbar: { verticalScrollbarSize: 10, horizontalScrollbarSize: 10, useShadows: false, alwaysConsumeMouseWheel: false },
  contextmenu: false,
  // Plain typing: nothing in this editor knows the user's project
  quickSuggestions: false,
  suggestOnTriggerCharacters: false,
  wordBasedSuggestions: "off",
  links: false,
  // The page handles dropped files itself
  dropIntoEditor: { enabled: false },
};

interface Props {
  label: string;
  /** Tells files shown in the same editor apart, so each keeps its own undo history and scroll position. */
  path?: string;
  value: string;
  framework: Framework;
  theme: Theme;
  readOnly?: boolean;
  placeholder?: string;
  /** Marked and scrolled into view when the editor opens. */
  highlight?: LineRange | null;
  /** `replaced` is true when the whole previous text was replaced at once, for example by pasting over it. */
  onChange?: (value: string, replaced: boolean) => void;
}

export function CodeEditor({ label, path, value, framework, theme, readOnly = false, placeholder, highlight, onChange }: Props) {
  const shown = useRef(value);
  shown.current = value;

  return (
    <Editor
      path={path}
      value={value}
      language={framework === "JAVA_JUNIT5" ? "java" : "typescript"}
      theme={`studio-${theme}`}
      loading={null}
      options={{ ...OPTIONS, ariaLabel: label, readOnly, domReadOnly: readOnly, placeholder }}
      onMount={(editor) => {
        if (!highlight) return;
        editor.revealLineNearTop(highlight.first);
        editor.createDecorationsCollection([
          {
            range: new monaco.Range(highlight.first, 1, highlight.last, 1),
            options: { isWholeLine: true, className: "highlighted-test" },
          },
        ]);
      }}
      onChange={(next = "", event) => {
        // A read-only editor also reports text that the page itself has put there
        if (next === shown.current) return;
        const replaced = event.changes.some((change) => change.rangeLength > 0 && change.rangeLength >= shown.current.length);
        // The next change can come before the page is drawn again
        shown.current = next;
        onChange?.(next, replaced);
      }}
    />
  );
}

type Colour = "surface" | "ink" | "muted" | "raised" | "line";
type Token = "keyword" | "string" | "type" | "number" | "comment" | "annotation";

function defineTheme(name: string, base: "vs" | "vs-dark", colours: Record<Colour | Token, string>) {
  monaco.editor.defineTheme(name, {
    base,
    inherit: true,
    rules: [
      { token: "", foreground: colours.ink.slice(1) },
      { token: "delimiter", foreground: colours.ink.slice(1) },
      { token: "keyword", foreground: colours.keyword },
      { token: "string", foreground: colours.string },
      { token: "regexp", foreground: colours.string },
      { token: "type", foreground: colours.type },
      { token: "number", foreground: colours.number },
      { token: "comment", foreground: colours.comment },
      { token: "annotation", foreground: colours.annotation },
    ],
    colors: {
      "editor.background": colours.surface,
      "editor.foreground": colours.ink,
      "editorLineNumber.foreground": colours.muted,
      "editorLineNumber.activeForeground": colours.muted,
      "editor.placeholder.foreground": colours.muted,
      "editor.selectionBackground": "#5e6ad260",
      "editor.inactiveSelectionBackground": "#5e6ad230",
      "editorCursor.foreground": colours.ink,
      // Brackets look like the rest of the code, instead of the editor's rainbow
      ...Object.fromEntries([1, 2, 3, 4, 5, 6].map((level) => [`editorBracketHighlight.foreground${level}`, colours.ink])),
      "editorBracketMatch.background": "#5e6ad230",
      "editorBracketMatch.border": "#5e6ad200",
      "editorWidget.background": colours.raised,
      "editorWidget.border": colours.line,
      "scrollbarSlider.background": `${colours.muted}40`,
      "scrollbarSlider.hoverBackground": `${colours.muted}66`,
      "scrollbarSlider.activeBackground": `${colours.muted}80`,
      focusBorder: "#00000000",
    },
  });
}
