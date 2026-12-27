/** Without a label it is only a decoration, for places where the text already gives the result. */
export function ResultMark({ passed, label }: { passed: boolean; label?: string }) {
  return (
    <svg
      width="14"
      height="14"
      viewBox="0 0 24 24"
      role={label ? "img" : undefined}
      aria-label={label}
      aria-hidden={label ? undefined : true}
      className={`icon ${passed ? "text-muted" : "text-danger"}`}
    >
      <path d={passed ? "m5 12.5 4.5 4.5L19 7.5" : "M6 6l12 12M18 6 6 18"} />
    </svg>
  );
}
