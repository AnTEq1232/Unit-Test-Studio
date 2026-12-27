package com.unittests.studio.execution;

import java.util.UUID;

import com.unittests.studio.common.ApiException;
import com.unittests.studio.history.Framework;
import com.unittests.studio.history.HistoryService;
import com.unittests.studio.history.TestRunDetails;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

/** Runs saved tests once and keeps the result. Not transactional, because the tests may take a while. */
@Service
class TestExecutionService {

	private final HistoryService history;

	private final TestRunnerClient runner;

	TestExecutionService(HistoryService history, TestRunnerClient runner) {
		this.history = history;
		this.runner = runner;
	}

	TestRunDetails execute(UUID id, String browserIdHash) {
		TestRunDetails run = history.get(id, browserIdHash);
		if (run.execution() != null) {
			return run;
		}
		if (run.framework() != Framework.JAVA_JUNIT5) {
			throw new ApiException(HttpStatus.BAD_REQUEST, "Only Java tests can be run for now.");
		}
		return history.saveExecution(id, browserIdHash, runner.run(run.sourceCode(), run.generatedTestCode()));
	}

}
