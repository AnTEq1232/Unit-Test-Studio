import type { EdgeCase, EdgeCaseCategory, TestResult } from "../api/types";
import { explainFailure } from "../lib/execution";
import type { LineRange } from "../lib/findTest";
import { ResultMark } from "./ResultMark";

const CATEGORIES: [EdgeCaseCategory, string][] = [
  ["HAPPY_PATH", "Happy path"],
  ["BOUNDARY", "Boundary"],
  ["NULL_CHECK", "Null check"],
  ["EXCEPTION", "Exception"],
];

interface Props {
  edgeCases: EdgeCase[];
  /** Empty when the tests have not been run. */
  results: TestResult[];
  /** Returns null when the test cannot be found in the generated code. */
  linesOf: (testName: string) => LineRange | null;
  onShowTest: (lines: LineRange) => void;
}

/** One test. Either the explanation or the result may be missing. */
interface Row {
  key: string;
  testName: string | null;
  edgeCase?: EdgeCase;
  result?: TestResult;
}

export function EdgeCasesList({ edgeCases, results, linesOf, onShowTest }: Props) {
  const explained: Row[] = edgeCases.map((edgeCase) => ({
    key: edgeCase.id,
    testName: edgeCase.testName,
    edgeCase,
    result: results.find((result) => result.testName === edgeCase.testName),
  }));
  const unexplained: Row[] = results
    .filter((result) => !edgeCases.some((edgeCase) => edgeCase.testName === result.testName))
    .map((result) => ({ key: result.testName, testName: result.testName, result }));

  // Failed tests come first, also those that the model forgot to explain
  const groups: [string, Row[]][] = [
    ["Failed", [...explained, ...unexplained].filter(hasFailed)],
    ...CATEGORIES.map(([category, label]): [string, Row[]] => [
      label,
      explained.filter((row) => row.edgeCase?.category === category && !hasFailed(row)),
    ]),
  ];

  return (
    <div className="px-4 pt-1 pb-4">
      {groups.map(
        ([label, rows]) =>
          rows.length > 0 && (
            <section key={label} aria-label={label}>
              <h3 className="flex justify-between pt-4 pb-1.5">
                {label}
                <span className="font-normal text-muted">{rows.length}</span>
              </h3>
              <ul>
                {rows.map((row) => {
                  const lines = row.testName ? linesOf(row.testName) : null;
                  return (
                    <li key={row.key} className="border-t border-line py-1 wrap-anywhere">
                      {lines ? (
                        <button
                          type="button"
                          title="Show this test in the code"
                          onClick={() => onShowTest(lines)}
                          className={`${ROW} -mx-2 w-[calc(100%+16px)] rounded-md px-2 text-left hover:bg-raised`}
                        >
                          <Explanation {...row} />
                        </button>
                      ) : (
                        <div className={ROW}>
                          <Explanation {...row} />
                        </div>
                      )}
                    </li>
                  );
                })}
              </ul>
            </section>
          ),
      )}
    </div>
  );
}

const ROW = "grid gap-x-5 gap-y-1 py-1.5 md:grid-cols-[2fr_3fr]";

function hasFailed({ result }: Row): boolean {
  return result !== undefined && result.outcome !== "PASSED";
}

function Explanation({ testName, edgeCase, result }: Row) {
  return (
    <>
      <span className="flex gap-2 font-medium">
        {result && (
          <span className="mt-[3px]">
            <ResultMark passed={result.outcome === "PASSED"} label={result.outcome === "PASSED" ? "Passed" : "Failed"} />
          </span>
        )}
        <span className="min-w-0">{edgeCase?.title ?? testName}</span>
      </span>
      <span className="grid gap-1">
        {edgeCase && <span>{edgeCase.description}</span>}
        {edgeCase?.failsIf && <span className="text-muted">{edgeCase.failsIf}</span>}
        {result && result.outcome !== "PASSED" && <span className="text-danger">{explainFailure(result)}</span>}
      </span>
    </>
  );
}
