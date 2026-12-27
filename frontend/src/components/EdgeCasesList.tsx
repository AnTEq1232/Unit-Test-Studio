import type { EdgeCase, EdgeCaseCategory } from "../api/types";

const CATEGORIES: [EdgeCaseCategory, string][] = [
  ["HAPPY_PATH", "Happy path"],
  ["BOUNDARY", "Boundary"],
  ["NULL_CHECK", "Null check"],
  ["EXCEPTION", "Exception"],
];

export function EdgeCasesList({ edgeCases }: { edgeCases: EdgeCase[] }) {
  return (
    <div className="px-4 pt-1 pb-4">
      {CATEGORIES.map(([category, label]) => {
        const group = edgeCases.filter((edgeCase) => edgeCase.category === category);
        return (
          group.length > 0 && (
            <section key={category} aria-label={label}>
              <h3 className="flex justify-between pt-4 pb-1.5">
                {label}
                <span className="font-normal text-muted">{group.length}</span>
              </h3>
              <ul>
                {group.map((edgeCase) => (
                  <li key={edgeCase.id} className="grid gap-x-5 gap-y-1 border-t border-line py-2 wrap-anywhere md:grid-cols-[2fr_3fr]">
                    <span className="font-medium">{edgeCase.title}</span>
                    <p className="text-muted">{edgeCase.description}</p>
                  </li>
                ))}
              </ul>
            </section>
          )
        );
      })}
    </div>
  );
}
