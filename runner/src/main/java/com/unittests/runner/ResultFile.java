package com.unittests.runner;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.unittests.runner.RunResult.Outcome;
import com.unittests.runner.RunResult.Status;
import com.unittests.runner.RunResult.TestResult;

/** Passes the result from the process with the tests to the server, without any library the tests could see. */
final class ResultFile {

	private static final int MAX_TESTS = 200;

	private static final int MAX_TEXT = 500;

	private ResultFile() {
	}

	static void write(Path file, RunResult result) throws IOException {
		Path unfinished = file.resolveSibling(file.getFileName() + ".part");
		try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(unfinished))) {
			out.writeUTF(result.status().name());
			writeText(out, result.detail());
			List<TestResult> tests = result.tests().subList(0, Math.min(result.tests().size(), MAX_TESTS));
			out.writeInt(tests.size());
			for (TestResult test : tests) {
				writeText(out, test.testName());
				out.writeUTF(test.outcome().name());
				writeText(out, test.message());
			}
		}
		Files.move(unfinished, file);
	}

	/** The tests could have written this file themselves, so anything unexpected is an exception. */
	static RunResult read(Path file) throws IOException {
		try (DataInputStream in = new DataInputStream(Files.newInputStream(file))) {
			Status status = Status.valueOf(in.readUTF());
			String detail = readText(in);
			int count = in.readInt();
			if (count < 0 || count > MAX_TESTS) {
				throw new IOException("Unexpected number of tests");
			}
			List<TestResult> tests = new ArrayList<>();
			for (int i = 0; i < count; i++) {
				tests.add(new TestResult(readText(in), Outcome.valueOf(in.readUTF()), readText(in)));
			}
			return new RunResult(status, detail, tests);
		}
		catch (IllegalArgumentException ex) {
			throw new IOException("Unexpected value", ex);
		}
	}

	private static void writeText(DataOutputStream out, String text) throws IOException {
		out.writeBoolean(text != null);
		if (text != null) {
			out.writeUTF(shorten(text));
		}
	}

	private static String readText(DataInputStream in) throws IOException {
		return in.readBoolean() ? shorten(in.readUTF()) : null;
	}

	private static String shorten(String text) {
		return text.length() <= MAX_TEXT ? text : text.substring(0, MAX_TEXT - 1) + "…";
	}

}
