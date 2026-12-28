package com.unittests.runner;

import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.unittests.runner.RunRequest.OtherFile;

/** Passes the code from the server to the process with the tests, without any library the tests could see. */
final class RequestFile {

	private RequestFile() {
	}

	static void write(Path file, RunRequest request) throws IOException {
		try (DataOutputStream out = new DataOutputStream(Files.newOutputStream(file))) {
			writeText(out, request.sourceCode());
			writeText(out, request.testCode());
			out.writeInt(request.otherFiles().size());
			for (OtherFile other : request.otherFiles()) {
				writeText(out, other.name());
				writeText(out, other.code());
			}
		}
	}

	static RunRequest read(Path file) throws IOException {
		try (DataInputStream in = new DataInputStream(Files.newInputStream(file))) {
			String sourceCode = readText(in);
			String testCode = readText(in);
			List<OtherFile> others = new ArrayList<>();
			for (int left = in.readInt(); left > 0; left--) {
				others.add(new OtherFile(readText(in), readText(in)));
			}
			return new RunRequest(sourceCode, others, testCode);
		}
	}

	/** Not writeUTF, which is limited to 65,535 bytes. */
	private static void writeText(DataOutputStream out, String text) throws IOException {
		byte[] bytes = text.getBytes(StandardCharsets.UTF_8);
		out.writeInt(bytes.length);
		out.write(bytes);
	}

	private static String readText(DataInputStream in) throws IOException {
		return new String(in.readNBytes(in.readInt()), StandardCharsets.UTF_8);
	}

}
