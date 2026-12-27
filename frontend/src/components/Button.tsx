import type { ComponentProps } from "react";

const LOOK = {
  quiet: "h-[30px] border-transparent px-2.5 text-muted enabled:hover:bg-raised enabled:hover:text-ink aria-expanded:bg-raised aria-expanded:text-ink disabled:opacity-60",
  outline: "h-[30px] border-line px-2.5 enabled:hover:bg-raised disabled:text-muted",
  primary:
    "h-[34px] border-accent bg-accent pr-2 pl-3.5 text-white enabled:hover:bg-[color-mix(in_srgb,var(--accent)_90%,#000)] disabled:border-line disabled:bg-raised disabled:text-muted",
};

interface Props extends ComponentProps<"button"> {
  look?: keyof typeof LOOK;
}

export function Button({ look = "quiet", className = "", type = "button", ...rest }: Props) {
  return (
    <button
      type={type}
      className={`inline-flex shrink-0 items-center justify-center gap-2 rounded-md border font-medium whitespace-nowrap transition-transform duration-150 ease-out-strong enabled:active:scale-[0.97] disabled:cursor-not-allowed motion-reduce:transition-none max-md:h-11 ${LOOK[look]} ${className}`}
      {...rest}
    />
  );
}

/** Both texts share one cell, so the button keeps its width when the text changes. */
export function SwapLabel({ first, second, swapped }: { first: string; second: string; swapped: boolean }) {
  return (
    <span className="grid *:[grid-area:1/1]">
      <span className={swapped ? "invisible" : ""}>{first}</span>
      <span className={swapped ? "" : "invisible"}>{second}</span>
    </span>
  );
}
