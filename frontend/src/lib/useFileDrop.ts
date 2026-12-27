import { useEffect, useEffectEvent, useState } from "react";

/** Lets the user drop files anywhere in the window. Returns true while a file is being dragged over it. */
export function useFileDrop(onDrop: (files: File[]) => void): boolean {
  const [dragging, setDragging] = useState(false);
  const drop = useEffectEvent(onDrop);

  useEffect(() => {
    // Moving between elements fires enter and leave in pairs, so they are counted
    let depth = 0;
    const listen = (type: "dragenter" | "dragleave" | "dragover" | "drop", react: (event: DragEvent) => void) => {
      const handler = (event: DragEvent) => {
        if (!event.dataTransfer?.types.includes("Files")) return;
        event.preventDefault();
        react(event);
      };
      window.addEventListener(type, handler, true);
      return () => window.removeEventListener(type, handler, true);
    };
    const stop = [
      listen("dragenter", () => {
        depth++;
        setDragging(true);
      }),
      listen("dragleave", () => {
        depth = Math.max(0, depth - 1);
        if (depth === 0) setDragging(false);
      }),
      listen("dragover", () => {}),
      listen("drop", (event) => {
        event.stopPropagation();
        depth = 0;
        setDragging(false);
        drop([...(event.dataTransfer?.files ?? [])]);
      }),
    ];
    return () => stop.forEach((remove) => remove());
  }, []);

  return dragging;
}
