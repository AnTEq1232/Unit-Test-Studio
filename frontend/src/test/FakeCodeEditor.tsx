import type { LineRange } from "../lib/findTest";

interface Props {
  label: string;
  value: string;
  readOnly?: boolean;
  highlight?: LineRange | null;
  onChange?: (value: string, replaced: boolean) => void;
}

export function CodeEditor({ label, value, readOnly, highlight, onChange }: Props) {
  return (
    <textarea
      aria-label={label}
      value={value}
      readOnly={readOnly}
      data-highlight={highlight ? `${highlight.first}-${highlight.last}` : undefined}
      onChange={(event) => onChange?.(event.target.value, false)}
    />
  );
}
