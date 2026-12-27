package com.unittests.runner;

import com.unittests.runner.RunResult.Outcome;
import com.unittests.runner.RunResult.TestResult;
import org.mockito.exceptions.base.MockitoException;
import org.opentest4j.AssertionFailedError;

/** Turns an exception into one sentence for a person. */
final class FailureText {

	private FailureText() {
	}

	static TestResult describe(String testName, Throwable failure) {
		if (failure instanceof MockitoException) {
			return new TestResult(testName, Outcome.BROKEN, oneLine(failure.getMessage()));
		}
		return new TestResult(testName, Outcome.FAILED, message(failure));
	}

	private static String message(Throwable failure) {
		if (failure instanceof AssertionFailedError assertion && assertion.isExpectedDefined()
				&& assertion.isActualDefined()) {
			String expected = assertion.getExpected().getStringRepresentation();
			String actual = assertion.getActual().getStringRepresentation();
			// When both look the same, only the full message says what is different
			if (!expected.equals(actual)) {
				return "Expected " + oneLine(expected) + ", but got " + oneLine(actual) + ".";
			}
		}
		if (failure == null) {
			return "The test failed without a message.";
		}
		String text = oneLine(failure.getMessage());
		if (failure instanceof AssertionError) {
			return text.isEmpty() ? "The test failed without a message." : text;
		}
		return "The code threw " + failure.getClass().getSimpleName() + (text.isEmpty() ? "." : ": " + text);
	}

	private static String oneLine(String text) {
		return text == null ? "" : text.strip().replaceAll("\\s+", " ");
	}

}
