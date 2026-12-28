package com.unittests.studio.execution;

import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

import com.unittests.studio.ai.AiResultDto;
import com.unittests.studio.ai.AiTestGeneratorClient;
import com.unittests.studio.common.ApiException;
import com.unittests.studio.generator.DailyUsageLimit;
import com.unittests.studio.history.ExecutionStatus;
import com.unittests.studio.history.Framework;
import com.unittests.studio.history.HistoryService;
import com.unittests.studio.history.NewExecution;
import com.unittests.studio.history.NewExecution.NewTestResult;
import com.unittests.studio.history.RepairStatus;
import com.unittests.studio.history.TestOutcome;
import com.unittests.studio.history.TestRunDetails;
import com.unittests.studio.history.TestRunDetails.ExecutionDetails;
import com.unittests.studio.history.TestRunDetails.TestResultDetails;
import org.springframework.stereotype.Service;

/**
 * Asks the model once to repair tests that are written incorrectly. A test that already said
 * something about the code must stay as it was, so a possible bug is never hidden by a repair. Not
 * transactional, because the model may answer for minutes.
 */
@Service
class TestRepairService {

	private final HistoryService history;

	private final DailyUsageLimit dailyLimit;

	private final AiTestGeneratorClient ai;

	private final TestRunnerClient runner;

	TestRepairService(HistoryService history, DailyUsageLimit dailyLimit, AiTestGeneratorClient ai,
			TestRunnerClient runner) {
		this.history = history;
		this.dailyLimit = dailyLimit;
		this.ai = ai;
		this.runner = runner;
	}

	/** Returns the run with new tests, or with the first ones when the repair was not possible. */
	TestRunDetails repair(UUID id, String browserIdHash) {
		TestRunDetails run = history.get(id, browserIdHash);
		if (run.repair() != RepairStatus.POSSIBLE || !history.startRepair(id, browserIdHash)) {
			return run;
		}
		try {
			dailyLimit.use();
			AiResultDto repaired = ai.repair(run.sourceName(), run.sourceCode(), run.otherFiles(),
					run.generatedTestCode(), problems(run.execution()), run.framework());
			if (keepsCorrectTests(run, repaired.testCode())) {
				NewExecution execution = runner.run(run.framework(), run.sourceName(), run.sourceCode(),
						run.otherFiles(), repaired.testCode());
				if (isBetter(run.execution(), execution)) {
					return history.saveRepair(id, browserIdHash, repaired.testCode(), repaired.newEdgeCases(),
							repaired.tokensUsed(), execution);
				}
			}
		}
		catch (ApiException ex) {
			// The first tests are still useful, so a used up limit or a silent model is not an error here
		}
		return history.failRepair(id, browserIdHash);
	}

	private static String problems(ExecutionDetails execution) {
		return switch (execution.status()) {
			case NO_TESTS -> "No tests were found in the file.";
			case COMPLETED -> execution.tests()
				.stream()
				.filter(test -> test.outcome() == TestOutcome.BROKEN)
				.map(test -> test.testName() + ": " + test.message())
				.collect(Collectors.joining("\n"));
			default -> "The test file does not compile. The first error: " + execution.detail();
		};
	}

	/** Compares the tests that ran correctly, whether they passed or not. */
	private static boolean keepsCorrectTests(TestRunDetails run, String repairedCode) {
		Map<String, String> before = tests(run.framework(), run.generatedTestCode());
		Map<String, String> after = tests(run.framework(), repairedCode);
		return run.execution()
			.tests()
			.stream()
			.filter(test -> test.outcome() != TestOutcome.BROKEN)
			.map(TestResultDetails::testName)
			.allMatch(name -> before.containsKey(name) && before.get(name).equals(after.get(name)));
	}

	private static Map<String, String> tests(Framework framework, String code) {
		return switch (framework) {
			case JAVA_JUNIT5 -> JavaMethods.of(code);
			case TS_VITEST -> TypeScriptTests.of(code);
		};
	}

	/** The results of correct tests must not change either: the shared part of the file could alter them. */
	private static boolean isBetter(ExecutionDetails before, NewExecution after) {
		if (after.status() != ExecutionStatus.COMPLETED) {
			return false;
		}
		Map<String, TestOutcome> outcomes = after.tests()
			.stream()
			.collect(Collectors.toMap(NewTestResult::testName, NewTestResult::outcome, (first, second) -> first));
		boolean sameResults = before.tests()
			.stream()
			.filter(test -> test.outcome() != TestOutcome.BROKEN)
			.allMatch(test -> outcomes.get(test.testName()) == test.outcome());
		long brokenBefore = before.tests().stream().filter(test -> test.outcome() == TestOutcome.BROKEN).count();
		long brokenAfter = after.tests().stream().filter(test -> test.outcome() == TestOutcome.BROKEN).count();
		return sameResults && (before.status() != ExecutionStatus.COMPLETED || brokenAfter < brokenBefore);
	}

}
