import type { EdgeCase, EdgeCaseCategory } from "../api/types";
import type { LineRange } from "../lib/findTest";

const CATEGORIES: [EdgeCaseCategory, string][] = [
  ["HAPPY_PATH", "Happy path"],
  ["BOUNDARY", "Boundary"],
  ["NULL_CHECK", "Null check"],
  ["EXCEPTION", "Exception"],
];

interface Props {
  edgeCases: EdgeCase[];
  /** Returns null when the test cannot be found in the generated code. */
  linesOf: (testName: string) => LineRange | null;
  onShowTest: (lines: LineRange) => void;
}

export function EdgeCasesList({ edgeCases, linesOf, onShowTest }: Props) {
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
                {group.map((edgeCase) => {
                  const lines = edgeCase.testName ? linesOf(edgeCase.testName) : null;
                  return (
                    <li key={edgeCase.id} className="border-t border-line py-1 wrap-anywhere">
                      {lines ? (
                        <button
                          type="button"
                          title="Show this test in the code"
                          onClick={() => onShowTest(lines)}
                          className={`${ROW} -mx-2 w-[calc(100%+16px)] rounded-md px-2 text-left hover:bg-raised`}
                        >
                          <Explanation edgeCase={edgeCase} />
                        </button>
                      ) : (
                        <div className={ROW}>
                          <Explanation edgeCase={edgeCase} />
                        </div>
                      )}
                    </li>
                  );
                })}
              </ul>
            </section>
          )
        );
      })}
    </div>
  );
}

const ROW = "grid gap-x-5 gap-y-1 py-1.5 md:grid-cols-[2fr_3fr]";

function Explanation({ edgeCase }: { edgeCase: EdgeCase }) {
  return (
    <>
      <span className="font-medium">{edgeCase.title}</span>
      <span className="grid gap-1">
        <span>{edgeCase.description}</span>
        {edgeCase.failsIf && <span className="text-muted">{edgeCase.failsIf}</span>}
      </span>
    </>
  );
}
