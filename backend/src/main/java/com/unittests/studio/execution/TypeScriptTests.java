package com.unittests.studio.execution;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the tests in TypeScript code, to check that a repair left them alone. Comments and white
 * space do not count. It only splits the code and does not check that it is correct.
 */
final class TypeScriptTests {

	private static final Pattern TEST = Pattern.compile("(?<![\\w$.])(?:it|test)(?:\\s*\\.\\s*\\w+)*\\s*(?=[(`])");

	private static final Pattern COMMENT = Pattern.compile("//[^\\n]*|/\\*.*?\\*/", Pattern.DOTALL);

	private static final Pattern TEXT = Pattern.compile("\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*'");

	private static final Pattern REGEX = Pattern
		.compile("/(?:\\\\.|\\[(?:\\\\.|[^\\]\\\\\\n])*\\]|[^/\\\\\\[\\n])+/\\w*");

	private final String code;

	private TypeScriptTests(String code) {
		this.code = code;
	}

	/** Every call of it or test with all its arguments, by name. Tests with the same name are joined. */
	static Map<String, String> of(String code) {
		return new TypeScriptTests(code).find();
	}

	private Map<String, String> find() {
		Map<String, String> tests = new HashMap<>();
		Matcher test = TEST.matcher(code).useTransparentBounds(true);
		int i = 0;
		while (i < code.length()) {
			int next = skip(i);
			if (next == i && test.region(i, code.length()).lookingAt()) {
				int open = lastArguments(test.end());
				int end = open < 0 ? -1 : closing(open);
				if (end < 0) {
					return tests;
				}
				String name = name(open + 1);
				if (name != null) {
					tests.merge(name, withoutSpaces(i, end), String::concat);
				}
				next = end;
			}
			i = Math.max(next, i + 1);
		}
		return tests;
	}

	/** In it.each(inputs)(name, body) the name is in the last brackets. Returns -1 when there are none. */
	private int lastArguments(int start) {
		int open = start;
		while (open < code.length()) {
			int end = code.charAt(open) == '(' ? closing(open) : skip(open);
			int next = end < 0 ? code.length() : skipSpaces(end);
			if (next == code.length() || code.charAt(next) != '(') {
				return code.charAt(open) == '(' ? open : -1;
			}
			open = next;
		}
		return -1;
	}

	private String name(int start) {
		int from = skipSpaces(start);
		int end = skip(from);
		if (end - from < 2 || "\"'`".indexOf(code.charAt(from)) < 0) {
			return null;
		}
		String name = code.substring(from + 1, end - 1);
		return code.charAt(from) == '`' ? name : name.replaceAll("\\\\(.)", "$1");
	}

	private int skipSpaces(int start) {
		int i = start;
		while (i < code.length()) {
			int end = Character.isWhitespace(code.charAt(i)) ? i + 1 : match(COMMENT, i);
			if (end == i) {
				return i;
			}
			i = end;
		}
		return i;
	}

	/** Returns the place after the bracket that closes the given one, or -1. */
	private int closing(int open) {
		int depth = 0;
		int i = open;
		while (i < code.length()) {
			int next = skip(i);
			if (next > i) {
				i = next;
				continue;
			}
			char c = code.charAt(i++);
			if (c == '(' || c == '[' || c == '{') {
				depth++;
			}
			else if ((c == ')' || c == ']' || c == '}') && --depth == 0) {
				return i;
			}
		}
		return -1;
	}

	/** Returns the place after the comment or literal that starts here, or the same place when none does. */
	private int skip(int i) {
		if (i >= code.length()) {
			return i;
		}
		return switch (code.charAt(i)) {
			case '"', '\'' -> match(TEXT, i);
			case '`' -> template(i);
			case '/' -> {
				int end = match(COMMENT, i);
				yield end == i && startsRegex(i) ? match(REGEX, i) : end;
			}
			default -> i;
		};
	}

	private int template(int start) {
		int i = start + 1;
		while (i < code.length()) {
			if (code.charAt(i) == '`') {
				return i + 1;
			}
			if (code.startsWith("${", i)) {
				i = closing(i + 1);
				if (i < 0) {
					return code.length();
				}
			}
			else {
				i += code.charAt(i) == '\\' ? 2 : 1;
			}
		}
		return code.length();
	}

	/** Anywhere else a slash divides numbers or closes an element. */
	private boolean startsRegex(int slash) {
		int before = slash - 1;
		while (before >= 0 && Character.isWhitespace(code.charAt(before))) {
			before--;
		}
		return before < 0 || "(,=:[!&|?{;".indexOf(code.charAt(before)) >= 0 || code.startsWith("=>", before - 1);
	}

	private int match(Pattern pattern, int start) {
		Matcher matcher = pattern.matcher(code).region(start, code.length());
		return matcher.lookingAt() ? matcher.end() : start;
	}

	private String withoutSpaces(int start, int end) {
		StringBuilder text = new StringBuilder();
		int i = start;
		while (i < end) {
			int next = Math.max(skipSpaces(i), i);
			if (next == i) {
				next = Math.max(skip(i), i + 1);
				text.append(code, i, next);
			}
			i = next;
		}
		return text.toString();
	}

}
