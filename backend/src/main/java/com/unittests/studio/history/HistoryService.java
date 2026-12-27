package com.unittests.studio.history;

import java.util.List;
import java.util.UUID;

import com.unittests.studio.common.NotFoundException;
import org.springframework.data.domain.Limit;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class HistoryService {

	private static final Limit LIST_LIMIT = Limit.of(50);

	private final TestRunRepository runs;

	HistoryService(TestRunRepository runs) {
		this.runs = runs;
	}

	@Transactional
	public TestRunDetails save(NewTestRun run) {
		return TestRunDetails.from(runs.save(new TestRun(run)));
	}

	@Transactional(readOnly = true)
	List<TestRunSummary> list(String browserIdHash) {
		return runs.findSummaries(browserIdHash, LIST_LIMIT);
	}

	@Transactional(readOnly = true)
	public TestRunDetails get(UUID id, String browserIdHash) {
		return runs.findOwned(id, browserIdHash).map(TestRunDetails::from).orElseThrow(HistoryService::notFound);
	}

	@Transactional
	public TestRunDetails saveExecution(UUID id, String browserIdHash, NewExecution execution) {
		boolean first = runs.markExecuted(id, browserIdHash, execution.status(), execution.detail()) == 1;
		TestRun run = runs.findOwned(id, browserIdHash).orElseThrow(HistoryService::notFound);
		if (first) {
			execution.tests().forEach(test -> run.getTestResults().add(new TestResult(test)));
		}
		return TestRunDetails.from(run);
	}

	/** Returns false when a repair has been tried before. */
	@Transactional
	public boolean startRepair(UUID id, String browserIdHash) {
		return runs.startRepair(id, browserIdHash) == 1;
	}

	/** Replaces the tests, their explanations and results. Works only after {@link #startRepair}. */
	@Transactional
	public TestRunDetails saveRepair(UUID id, String browserIdHash, String testCode,
			List<NewTestRun.NewEdgeCase> edgeCases, Integer tokensUsed, NewExecution execution) {
		if (runs.finishRepair(id, browserIdHash, testCode, tokensUsed, execution.status(), execution.detail()) == 0) {
			throw notFound();
		}
		runs.deleteEdgeCases(id);
		runs.deleteTestResults(id);
		TestRun run = runs.findOwned(id, browserIdHash).orElseThrow(HistoryService::notFound);
		edgeCases.forEach(edge -> run.getEdgeCases().add(new EdgeCase(edge)));
		execution.tests().forEach(test -> run.getTestResults().add(new TestResult(test)));
		// Gives the new explanations their ids
		runs.flush();
		return TestRunDetails.from(run);
	}

	@Transactional
	public TestRunDetails failRepair(UUID id, String browserIdHash) {
		runs.failRepair(id, browserIdHash);
		return get(id, browserIdHash);
	}

	@Transactional
	void delete(UUID id, String browserIdHash) {
		if (runs.deleteOwned(id, browserIdHash) == 0) {
			throw notFound();
		}
	}

	/** The same answer for a missing and a foreign run, so nobody can check which ids exist. */
	private static NotFoundException notFound() {
		return new NotFoundException("This run was not found in this browser's history.");
	}

}
