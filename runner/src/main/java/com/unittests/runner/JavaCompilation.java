package com.unittests.runner;

import java.io.IOException;
import java.io.Writer;
import java.net.URI;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import com.unittests.runner.RunResult.Status;
import javax.tools.Diagnostic;
import javax.tools.DiagnosticCollector;
import javax.tools.JavaCompiler;
import javax.tools.JavaFileManager;
import javax.tools.JavaFileObject;
import javax.tools.SimpleJavaFileObject;
import javax.tools.ToolProvider;

/** Compiles the pasted code with the files it uses first and the test after it, so it is known which of them has a problem. */
final class JavaCompilation {

	/** In "Prices.first()" the compiler calls a missing class a variable, so the name has to look like a class. */
	private static final Pattern MISSING_CLASS = Pattern.compile("symbol:\\s+(?:class (\\S+)|variable ([A-Z]+[a-z]\\w*))");

	private static final Pattern MISSING_PACKAGE = Pattern.compile("package (\\S+) does not exist");

	private static final int MAX_NAMES = 3;

	private JavaCompilation() {
	}

	/** Returns null when everything compiled, or the reason why the tests cannot run. */
	static RunResult compile(RunRequest request, Path classes) throws IOException {
		List<Diagnostic<? extends JavaFileObject>> errors = compile(sources(request), classes);
		if (!errors.isEmpty()) {
			String missing = missingNames(errors);
			return missing.isEmpty() ? RunResult.notRun(Status.CODE_DOES_NOT_COMPILE, describe(errors.getFirst()))
					: RunResult.notRun(Status.NEEDS_OTHER_CODE, missing);
		}
		errors = compile(List.of(new CodeInMemory("", request.testCode())), classes);
		return errors.isEmpty() ? null
				: RunResult.notRun(Status.TEST_DOES_NOT_COMPILE, describe(errors.getFirst()));
	}

	private static List<CodeInMemory> sources(RunRequest request) {
		List<CodeInMemory> sources = new ArrayList<>();
		sources.add(new CodeInMemory("", request.sourceCode()));
		request.otherFiles().forEach(file -> sources.add(new CodeInMemory(file.name(), file.code())));
		return sources;
	}

	private static List<Diagnostic<? extends JavaFileObject>> compile(List<CodeInMemory> sources, Path classes) throws IOException {
		JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
		DiagnosticCollector<JavaFileObject> problems = new DiagnosticCollector<>();
		try (JavaFileManager files = compiler.getStandardFileManager(problems, Locale.ENGLISH, null)) {
			// Annotation processors would run code while compiling
			List<String> options = List.of("-proc:none", "-nowarn", "-parameters", "-g", "-d", classes.toString());
			compiler.getTask(Writer.nullWriter(), files, problems, options, null, sources)
				.call();
		}
		return problems.getDiagnostics().stream().filter(problem -> problem.getKind() == Diagnostic.Kind.ERROR).toList();
	}

	/** Names the missing classes, or the missing packages when no class is named. */
	private static String missingNames(List<Diagnostic<? extends JavaFileObject>> errors) {
		Set<String> classes = new LinkedHashSet<>();
		Set<String> packages = new LinkedHashSet<>();
		for (Diagnostic<?> error : errors) {
			String message = error.getMessage(Locale.ENGLISH);
			addMatch(MISSING_CLASS, message, classes);
			addMatch(MISSING_PACKAGE, message, packages);
		}
		return String.join(", ", (classes.isEmpty() ? packages : classes).stream().limit(MAX_NAMES).toList());
	}

	private static void addMatch(Pattern pattern, String message, Set<String> names) {
		Matcher matcher = pattern.matcher(message);
		if (matcher.find()) {
			names.add(matcher.group(matcher.groupCount() == 2 && matcher.group(1) == null ? 2 : 1));
		}
	}

	private static String describe(Diagnostic<?> error) {
		String file = error.getSource() instanceof CodeInMemory source ? source.label : "";
		return file + "line " + error.getLineNumber() + ": " + error.getMessage(Locale.ENGLISH).lines().findFirst().orElse("");
	}

	/** Pasted code has no reliable file name, so any class name is accepted. */
	private static final class CodeInMemory extends SimpleJavaFileObject {

		private final String code;

		/** Says in which file a problem is. Empty for the pasted code and the test. */
		private final String label;

		CodeInMemory(String name, String code) {
			super(URI.create("string:///Code.java"), Kind.SOURCE);
			this.label = name.isEmpty() ? "" : name.substring(name.lastIndexOf('/') + 1) + ", ";
			this.code = code;
		}

		@Override
		public CharSequence getCharContent(boolean ignoreEncodingErrors) {
			return code;
		}

		@Override
		public boolean isNameCompatible(String simpleName, Kind kind) {
			return kind == Kind.SOURCE;
		}

	}

}
