package com.unittests.studio.history;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import com.unittests.studio.common.CodeFile;

/** A whole run as returned by the API. The browser hash is deliberately left out. */
public record TestRunDetails(UUID id, String sourceName, String sourceUrl, Framework framework, String sourceCode,
		List<CodeFile> otherFiles, String generatedTestCode, String modelUsed, Integer tokensUsed, Instant createdAt,
		List<EdgeCaseDetails> edgeCases, ExecutionDetails execution, RepairStatus repair) {

	/** The test name and the reason to fail are null in runs saved before they existed. */
	public record EdgeCaseDetails(UUID id, String title, EdgeCaseCategory category, String description, String testName,
			String failsIf) {
	}

	/** Null when the tests have not been run. */
	public record ExecutionDetails(ExecutionStatus status, String detail, List<TestResultDetails> tests) {
	}

	public record TestResultDetails(String testName, TestOutcome outcome, String message) {
	}

	/** Sorted here and not in SQL, so a run looks the same right after saving and when read later. */
	private static final Comparator<EdgeCase> EDGE_CASE_ORDER = Comparator
		.comparing((EdgeCase edge) -> edge.getCategory().name())
		.thenComparing(EdgeCase::getTitle);

	static TestRunDetails from(TestRun run) {
		List<EdgeCaseDetails> edgeCases = run.getEdgeCases()
			.stream()
			.sorted(EDGE_CASE_ORDER)
			.map(edge -> new EdgeCaseDetails(edge.getId(), edge.getTitle(), edge.getCategory(), edge.getDescription(),
					edge.getTestName(), edge.getFailsIf()))
			.toList();
		List<CodeFile> otherFiles = run.getOtherFiles()
			.stream()
			.sorted(Comparator.comparing(OtherFile::getName))
			.map(OtherFile::toCodeFile)
			.toList();
		return new TestRunDetails(run.getId(), run.getSourceName(), run.getSourceUrl(), run.getFramework(),
				run.getSourceCode(), otherFiles, run.getGeneratedTestCode(), run.getModelUsed(), run.getTokensUsed(),
				run.getCreatedAt(), edgeCases, execution(run), repair(run));
	}

	/** Null when the tests do not need a repair. A failed test does not: it may show a bug in the code. */
	private static RepairStatus repair(TestRun run) {
		if (run.getRepairStatus() != null || run.getExecutionStatus() == null) {
			return run.getRepairStatus();
		}
		boolean needed = switch (run.getExecutionStatus()) {
			case TEST_DOES_NOT_COMPILE, NO_TESTS -> true;
			case COMPLETED -> run.getTestResults().stream().anyMatch(test -> test.getOutcome() == TestOutcome.BROKEN);
			case NEEDS_OTHER_CODE, CODE_DOES_NOT_COMPILE, TIMED_OUT, CRASHED -> false;
		};
		return needed ? RepairStatus.POSSIBLE : null;
	}

	private static ExecutionDetails execution(TestRun run) {
		if (run.getExecutionStatus() == null) {
			return null;
		}
		List<TestResultDetails> tests = run.getTestResults()
			.stream()
			.map(test -> new TestResultDetails(test.getTestName(), test.getOutcome(), test.getMessage()))
			.sorted(Comparator.comparing(TestResultDetails::testName))
			.toList();
		return new ExecutionDetails(run.getExecutionStatus(), run.getExecutionDetail(), tests);
	}

}
