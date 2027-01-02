package com.unittests.runner;

import java.util.List;
import java.util.function.Function;
import java.util.regex.MatchResult;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.unittests.runner.RunResult.Outcome;
import com.unittests.runner.RunResult.TestResult;
import org.mockito.exceptions.base.MockitoException;
import org.opentest4j.AssertionFailedError;
import org.opentest4j.MultipleFailuresError;
import org.opentest4j.ValueWrapper;

/** Turns an exception into one sentence for a person: what the test expected and what it saw. */
final class FailureText {

	private static final String NO_MESSAGE = "The test failed without a message.";

	/** A name with its package, for example java.lang.IllegalStateException. */
	private static final String PACKAGES = "(?:\\w+\\.)+(?=[A-Z])";

	/** A message written in the test, which JUnit puts before an arrow and AssertJ in brackets. */
	private static final Pattern DESCRIBED = Pattern.compile("(?:(.*?) ==> |\\[(.*?)]\\s+(?=[Ee]xpect))(.*)", Pattern.DOTALL);

	/** The messages of JUnit, Mockito and AssertJ that are hard to read. Others are shown as they are. */
	private static final List<Rule> RULES = List.of(
			rule("expected: not <null>", found -> "Expected a value, but got null."),
			rule("expected: not equal but was: <(.*)>",
					found -> "Expected anything except " + found.group(1) + ", but got " + found.group(1) + "."),
			rule("Expected (\\S+) to be thrown, but nothing was thrown\\.",
					found -> "Expected " + withoutPackages(found.group(1)) + ", but nothing was thrown."),
			rule("\\w+ contents differ at index (\\[.*?]), expected: <(.*)> but was: <(.*)>",
					found -> "Expected " + found.group(2) + " at position " + found.group(1) + ", but got " + found.group(3) + "."),
			rule("\\w+ lengths differ, expected: <(\\d+)> but was: <(\\d+)>",
					found -> "Expected a length of " + found.group(1) + ", but got " + found.group(2) + "."),

			rule("Wanted but not invoked:\\s+(.*?);?\\s+-> at .*",
					found -> "Expected the call " + found.group(1) + ", but it was never made."),
			rule("(.*?);?\\s+Wanted (\\d+ times?):.*?But was (\\d+ times?):.*",
					found -> "Expected the call " + found.group(1) + " " + found.group(2) + ", but it was made " + found.group(3) + "."),
			rule("(.*?);?\\s+Never wanted here:.*", found -> "Expected no call " + found.group(1) + ", but it was made."),
			rule("No interactions wanted here:.*? on mock ('.*?'):.*",
					found -> "The code used " + found.group(1) + " in a way that the test did not expect."),

			rule("Argument\\(s\\) are different! Wanted:\\s+(.*?);?\\s+-> at .*?Actual invocations have different arguments[^:]*:\\s+(.*?);?\\s+-> at .*",
					found -> "Expected the call " + found.group(1) + ", but got " + found.group(2) + "."),

			// AssertJ already puts texts in quotes
			rule("expected: (.*)\\R\\s*but was: (.*)", found -> "Expected " + found.group(1) + ", but got " + found.group(2) + "."),
			rule("Expecting actual not to be null", found -> "Expected a value, but got null."),
			rule("Expecting actual not to be empty", found -> "Expected a value that is not empty, but it is empty."),
			rule("Expecting empty but was: (.*)", found -> "Expected an empty value, but got " + found.group(1) + "."),
			rule("Expected size: (\\d+) but was: (\\d+) in:\\s+(.*)",
					found -> "Expected a size of " + found.group(1) + ", but got " + found.group(2) + ": " + found.group(3) + "."),
			rule("Expecting code to raise a throwable\\.", found -> "Expected the code to throw an exception, but it did not."),
			rule("Expecting code not to raise a throwable but caught\\s+\"(.*?)(?:\\R\\s*at .*|\")",
					found -> "Expected no exception, but the code threw " + withoutPackages(found.group(1)) + "."),
			rule("Expecting actual throwable to be an instance of:\\s+(\\S+)\\s+but was:\\s+(.*?)(?:\\R\\s*at .*)?",
					found -> "Expected " + withoutPackages(found.group(1)) + ", but got " + withoutPackages(found.group(2)) + "."),
			rule("Expecting throwable message:\\s+(\".*\")\\s+to contain:\\s+(\".*?\")\\s+but did not\\..*",
					found -> "Expected the message " + found.group(1) + " to contain " + found.group(2) + "."),
			rule("Expecting (?:actual|[A-Z]\\w*):\\s+(.*)",
					found -> "Expected " + found.group(1).replaceAll(":\\R\\s*", " ") + "."));

	private FailureText() {
	}

	static TestResult describe(String testName, Throwable failure) {
		if (failure instanceof MockitoException) {
			return new TestResult(testName, Outcome.BROKEN, oneLine(failure.getMessage()));
		}
		return new TestResult(testName, Outcome.FAILED, message(failure));
	}

	private static String message(Throwable failure) {
		if (failure == null) {
			return NO_MESSAGE;
		}
		if (failure instanceof MultipleFailuresError several && !several.getFailures().isEmpty()) {
			int others = several.getFailures().size() - 1;
			String first = message(several.getFailures().getFirst());
			return others == 0 ? first : first + " " + others + (others == 1 ? " more check failed." : " more checks failed.");
		}
		if (!(failure instanceof AssertionError)) {
			return "The code threw " + describe(failure);
		}
		String text = failure.getMessage() == null ? "" : failure.getMessage().strip();
		Matcher described = DESCRIBED.matcher(text);
		if (!described.matches()) {
			return assertion(failure, text);
		}
		String description = described.group(1) != null ? described.group(1) : described.group(2);
		return sentence(oneLine(description)) + " " + assertion(failure, described.group(3).strip());
	}

	private static String assertion(Throwable failure, String text) {
		if (text.startsWith("Unexpected exception thrown: ") && failure.getCause() != null) {
			return "Expected no exception, but the code threw " + sentence(describe(failure.getCause()));
		}
		for (Rule rule : RULES) {
			Matcher matcher = rule.pattern().matcher(text);
			if (matcher.matches()) {
				return oneLine(rule.sentence().apply(matcher));
			}
		}
		if (failure instanceof AssertionFailedError compared && compared.isExpectedDefined() && compared.isActualDefined()) {
			return compare(compared.getExpected(), compared.getActual(), failure.getCause());
		}
		return text.isEmpty() ? NO_MESSAGE : oneLine(text);
	}

	private static String compare(ValueWrapper expected, ValueWrapper actual, Throwable cause) {
		if (expected.getValue() instanceof Class<?> type && actual.getValue() instanceof Class<?> other) {
			return "Expected " + type.getSimpleName() + ", but got "
					+ (other.isInstance(cause) ? sentence(describe(cause)) : other.getSimpleName() + ".");
		}
		String wanted = show(expected);
		String got = show(actual);
		if (!wanted.equals(got)) {
			return "Expected " + wanted + ", but got " + got + ".";
		}
		if (expected.getType() != actual.getType()) {
			return "Expected " + wanted + " (" + expected.getType().getSimpleName() + "), but got " + got + " ("
					+ actual.getType().getSimpleName() + ").";
		}
		return "Expected the same object, but got another one that looks the same: " + got + ".";
	}

	private static String show(ValueWrapper value) {
		String text = oneLine(value.getStringRepresentation());
		return value.getValue() instanceof String ? "\"" + text + "\"" : text;
	}

	private static String describe(Throwable failure) {
		String text = oneLine(failure.getMessage());
		return failure.getClass().getSimpleName() + (text.isEmpty() ? "." : ": " + text);
	}

	private static String withoutPackages(String text) {
		return text.replaceFirst("^" + PACKAGES, "");
	}

	private static String sentence(String text) {
		return text.matches(".*[.!?]") ? text : text + ".";
	}

	private static String oneLine(String text) {
		return text == null ? "" : text.strip().replaceAll("\\s+", " ");
	}

	private static Rule rule(String pattern, Function<MatchResult, String> sentence) {
		return new Rule(Pattern.compile(pattern, Pattern.DOTALL), sentence);
	}

	private record Rule(Pattern pattern, Function<MatchResult, String> sentence) {
	}

}
