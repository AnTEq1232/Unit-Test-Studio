package com.unittests.runner;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.unittests.runner.RunResult.Outcome;
import com.unittests.runner.RunResult.Status;
import com.unittests.runner.RunResult.TestResult;
import org.junit.platform.engine.TestExecutionResult;
import org.junit.platform.engine.discovery.DiscoverySelectors;
import org.junit.platform.engine.support.descriptor.MethodSource;
import org.junit.platform.launcher.TestExecutionListener;
import org.junit.platform.launcher.TestIdentifier;
import org.junit.platform.launcher.TestPlan;
import org.junit.platform.launcher.core.LauncherDiscoveryRequestBuilder;
import org.junit.platform.launcher.core.LauncherFactory;

/**
 * Started by {@link JavaTestRunner} as a separate process for every run. It compiles and runs
 * untrusted code, so it may hang, use all its memory or exit, and the server survives that.
 */
final class TestProcess {

	private TestProcess() {
	}

	/** Arguments: the file with the code, the file with the test, the folder for classes, the result file. */
	public static void main(String[] args) throws Exception {
		RunRequest request = new RunRequest(Files.readString(Path.of(args[0])), Files.readString(Path.of(args[1])));
		Path classes = Path.of(args[2]);
		RunResult problem = JavaCompilation.compile(request, classes);
		ResultFile.write(Path.of(args[3]), problem != null ? problem : run(classes));
		// Threads left by the tests must not keep the process alive
		Runtime.getRuntime().halt(0);
	}

	private static RunResult run(Path classes) {
		Results results = new Results();
		LauncherFactory.create()
			.execute(LauncherDiscoveryRequestBuilder.request()
				.selectors(DiscoverySelectors.selectClasspathRoots(Set.of(classes)))
				.build(), results);
		List<TestResult> tests = List.copyOf(results.byMethod.values());
		return tests.isEmpty() ? RunResult.notRun(Status.NO_TESTS, null) : new RunResult(Status.COMPLETED, null, tests);
	}

	/** A test with several inputs is one result, which fails when any of them fails. */
	private static final class Results implements TestExecutionListener {

		private final Map<String, TestResult> byMethod = new LinkedHashMap<>();

		private TestPlan plan;

		@Override
		public void testPlanExecutionStarted(TestPlan plan) {
			this.plan = plan;
		}

		@Override
		public synchronized void executionFinished(TestIdentifier test, TestExecutionResult result) {
			boolean passed = result.getStatus() == TestExecutionResult.Status.SUCCESSFUL;
			if (test.isTest()) {
				add(test, passed ? null : result.getThrowable().orElse(null), passed);
			}
			else if (!passed) {
				// For example a failed @BeforeAll: none of the tests inside could run
				add(test, result.getThrowable().orElse(null), false);
				plan.getDescendants(test).forEach(inside -> add(inside, result.getThrowable().orElse(null), false));
			}
		}

		private void add(TestIdentifier test, Throwable failure, boolean passed) {
			if (!(test.getSource().orElse(null) instanceof MethodSource method)) {
				return;
			}
			String name = method.getMethodName();
			TestResult earlier = byMethod.get(name);
			if (earlier == null || earlier.outcome() == Outcome.PASSED) {
				byMethod.put(name, passed ? new TestResult(name, Outcome.PASSED, null) : FailureText.describe(name, failure));
			}
		}

	}

}
