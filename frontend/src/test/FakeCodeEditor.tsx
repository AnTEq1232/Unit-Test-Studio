interface Props {
  label: string;
  value: string;
  readOnly?: boolean;
  onChange?: (value: string, replaced: boolean) => void;
}

export function CodeEditor({ label, value, readOnly, onChange }: Props) {
  return (
    <textarea aria-label={label} value={value} readOnly={readOnly} onChange={(event) => onChange?.(event.target.value, false)} />
  );
}
