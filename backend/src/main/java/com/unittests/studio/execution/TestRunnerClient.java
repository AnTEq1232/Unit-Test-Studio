package com.unittests.studio.execution;

import com.unittests.studio.history.Framework;
import com.unittests.studio.history.NewExecution;

/** The only way the application runs generated tests. It never runs them in its own process. */
public interface TestRunnerClient {

	/**
	 * Compiles and runs the tests away from the application.
	 * @throws com.unittests.studio.common.ApiException when the runner is not available
	 */
	NewExecution run(Framework framework, String sourceName, String sourceCode, String testCode);

}
