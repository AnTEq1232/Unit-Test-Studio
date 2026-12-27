package com.unittests.studio.execution;

import java.util.HashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Finds the test methods in Java code, to check that a repair left them alone. Comments and white
 * space do not count. It only splits the code and does not check that it is correct.
 */
final class JavaMethods {

	/** Comments, and literals in which braces and spaces mean nothing. */
	private static final Pattern SKIPPED = Pattern.compile("//[^\\n]*|/\\*.*?\\*/"
			+ "|(\"\"\"(?:\\\\.|[^\\\\])*?\"\"\"|\"(?:\\\\.|[^\"\\\\\\n])*\"|'(?:\\\\.|[^'\\\\\\n])*')", Pattern.DOTALL);

	private static final Pattern HEADER = Pattern.compile("\\bvoid\\s+([\\w$]+)\\s*\\([^{]*$");

	private JavaMethods() {
	}

	/** Every void method with its annotations, by name. Methods with the same name are joined. */
	static Map<String, String> of(String code) {
		Map<String, String> methods = new HashMap<>();
		StringBuilder member = new StringBuilder();
		Matcher skipped = SKIPPED.matcher(code);
		int brackets = 0;
		int braces = 0;
		String method = null;
		for (int i = 0; i < code.length(); i++) {
			char c = code.charAt(i);
			if ((c == '/' || c == '"' || c == '\'') && skipped.region(i, code.length()).lookingAt()) {
				member.append(skipped.group(1) == null ? " " : skipped.group(1));
				i = skipped.end() - 1;
				continue;
			}
			member.append(c);
			if (c == '(') {
				brackets++;
			}
			else if (c == ')') {
				brackets--;
			}
			if (method != null) {
				braces += c == '{' ? 1 : c == '}' ? -1 : 0;
				if (braces == 0) {
					methods.merge(method, withoutSpaces(member.toString()), String::concat);
					method = null;
					member.setLength(0);
				}
			}
			else if (brackets == 0 && (c == '{' || c == '}' || c == ';')) {
				Matcher header = HEADER.matcher(member.substring(0, member.length() - 1));
				if (c == '{' && header.find()) {
					method = header.group(1);
					braces = 1;
				}
				else {
					member.setLength(0);
				}
			}
		}
		return methods;
	}

	private static String withoutSpaces(String member) {
		StringBuilder text = new StringBuilder();
		Matcher skipped = SKIPPED.matcher(member);
		int from = 0;
		while (skipped.find()) {
			text.append(member.substring(from, skipped.start()).replaceAll("\\s+", "")).append(skipped.group());
			from = skipped.end();
		}
		return text.append(member.substring(from).replaceAll("\\s+", "")).toString();
	}

}
