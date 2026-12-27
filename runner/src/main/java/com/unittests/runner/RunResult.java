package com.unittests.runner;

import java.util.List;

/** What the backend receives. The detail explains why the tests did not run, and may be null. */
record RunResult(Status status, String detail, List<TestResult> tests) {

	enum Status {

		/** The tests ran. Some of them may have failed. */
		COMPLETED,
		/** The code uses classes or libraries that are not in the file. The detail names them. */
		NEEDS_OTHER_CODE,
		/** The detail names the line and the problem, also in the next one. */
		CODE_DOES_NOT_COMPILE, TEST_DOES_NOT_COMPILE,
		NO_TESTS, TIMED_OUT,
		/** The process ended without a result, for example after System.exit or without memory. */
		CRASHED

	}

	/** One test method. The message is null when it passed. */
	record TestResult(String testName, Outcome outcome, String message) {
	}

	enum Outcome {

		PASSED,
		/** The code did something else than the test expected. */
		FAILED,
		/** The test uses Mockito in a wrong way, so it says nothing about the code. */
		BROKEN

	}

	static RunResult notRun(Status status, String detail) {
		return new RunResult(status, detail, List.of());
	}

}
