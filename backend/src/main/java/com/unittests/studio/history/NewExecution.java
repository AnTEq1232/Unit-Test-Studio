package com.unittests.studio.history;

import java.util.List;

/** The result of running the tests, ready to be saved. The detail and the message may be null. */
public record NewExecution(ExecutionStatus status, String detail, List<NewTestResult> tests) {

	public record NewTestResult(String testName, TestOutcome outcome, String message) {
	}

}
