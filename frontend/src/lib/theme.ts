import { useState } from "react";

export type Theme = "dark" | "light";

const KEY = "theme";
const FADE_MS = 220;

/** Called before the first render, so the page does not flash in the other theme. */
export function applySavedTheme(): void {
  document.documentElement.dataset.theme = savedTheme();
}

function savedTheme(): Theme {
  try {
    return localStorage.getItem(KEY) === "light" ? "light" : "dark";
  } catch {
    return "dark";
  }
}

export function useTheme(): [Theme, () => void] {
  const [theme, setTheme] = useState(savedTheme);
  function toggle() {
    const next = theme === "dark" ? "light" : "dark";
    const root = document.documentElement;
    // Colours fade only while the theme changes, and never on hover or typing
    root.classList.add("theme-fade");
    root.dataset.theme = next;
    setTimeout(() => root.classList.remove("theme-fade"), FADE_MS + 40);
    setTheme(next);
    try {
      localStorage.setItem(KEY, next);
    } catch {
      // Without storage the choice lasts until the page is closed
    }
  }
  return [theme, toggle];
}
