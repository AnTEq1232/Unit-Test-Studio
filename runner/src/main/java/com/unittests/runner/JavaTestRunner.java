package com.unittests.runner;

import java.io.File;
import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.unittests.runner.RunResult.Status;

/** Runs one pair of code and test in a new process, with a limit of time and memory. */
final class JavaTestRunner {

	private final Duration limit;

	JavaTestRunner(Duration limit) {
		this.limit = limit;
	}

	RunResult run(RunRequest request) throws IOException, InterruptedException {
		Path folder = Files.createTempDirectory("run");
		try {
			Path classes = Files.createDirectory(folder.resolve("classes"));
			Path source = Files.writeString(folder.resolve("source"), request.sourceCode());
			Path test = Files.writeString(folder.resolve("test"), request.testCode());
			Path result = folder.resolve("result");
			Process process = new ProcessBuilder(command(source, test, classes, result)).directory(folder.toFile())
				.redirectErrorStream(true)
				.redirectOutput(ProcessBuilder.Redirect.DISCARD)
				.start();
			boolean finished;
			try {
				finished = process.waitFor(limit.toMillis(), TimeUnit.MILLISECONDS);
			}
			finally {
				stop(process);
			}
			if (!finished) {
				return RunResult.notRun(Status.TIMED_OUT, null);
			}
			return readResult(result);
		}
		finally {
			delete(folder);
		}
	}

	private static RunResult readResult(Path file) {
		try {
			return ResultFile.read(file);
		}
		catch (IOException ex) {
			return RunResult.notRun(Status.CRASHED, null);
		}
	}

	private static List<String> command(Path source, Path test, Path classes, Path result) {
		String libraries = Stream.of(System.getProperty("java.class.path").split(File.pathSeparator))
			.filter(path -> !Path.of(path).getFileName().toString().startsWith("jackson"))
			.collect(Collectors.joining(File.pathSeparator));
		String mockito = Stream.of(libraries.split(File.pathSeparator))
			.filter(path -> Path.of(path).getFileName().toString().startsWith("mockito-core"))
			.findFirst()
			.orElseThrow();
		return List.of(ProcessHandle.current().info().command().orElse("java"), "-Xmx256m", "-XX:+UseSerialGC",
				"-XX:TieredStopAtLevel=1", "-Xshare:auto", "-Djava.awt.headless=true",
				// Mockito needs this to replace final classes
				"-javaagent:" + mockito, "-cp", classes + File.pathSeparator + libraries, TestProcess.class.getName(),
				source.toString(), test.toString(), classes.toString(), result.toString());
	}

	private static void stop(Process process) throws InterruptedException {
		process.descendants().forEach(ProcessHandle::destroyForcibly);
		process.destroyForcibly().waitFor();
		// In the container this server is the first process and all others were started by the tests
		if (ProcessHandle.current().pid() == 1) {
			ProcessHandle.allProcesses().filter(other -> other.pid() != 1).forEach(ProcessHandle::destroyForcibly);
		}
	}

	private static void delete(Path folder) throws IOException {
		Files.walkFileTree(folder, new SimpleFileVisitor<>() {
			@Override
			public FileVisitResult visitFile(Path file, BasicFileAttributes attributes) throws IOException {
				Files.delete(file);
				return FileVisitResult.CONTINUE;
			}

			@Override
			public FileVisitResult postVisitDirectory(Path visited, IOException problem) throws IOException {
				Files.delete(visited);
				return FileVisitResult.CONTINUE;
			}
		});
	}

}
