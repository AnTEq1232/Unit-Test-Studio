package com.unittests.studio.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import java.io.IOException;
import java.net.StandardProtocolFamily;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.ServerSocketChannel;
import java.nio.channels.SocketChannel;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import com.unittests.studio.common.ApiException;
import com.unittests.studio.common.CodeFile;
import com.unittests.studio.history.ExecutionStatus;
import com.unittests.studio.history.Framework;
import com.unittests.studio.history.NewExecution;
import com.unittests.studio.history.NewExecution.NewTestResult;
import com.unittests.studio.history.TestOutcome;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;
import tools.jackson.databind.json.JsonMapper;

/** Uses a real socket file with a small server in place of the runner. */
class SocketTestRunnerClientTests {

	private final JsonMapper json = JsonMapper.builder().build();

	@TempDir
	private Path folder;

	private Path socket;

	private ServerSocketChannel server;

	@BeforeEach
	void startServer() throws IOException {
		socket = folder.resolve("runner.sock");
		server = ServerSocketChannel.open(StandardProtocolFamily.UNIX).bind(UnixDomainSocketAddress.of(socket));
	}

	@AfterEach
	void stopServer() throws IOException {
		server.close();
	}

	@Test
	void sendsTheCodeAndReturnsTheResult() {
		CompletableFuture<String> request = runnerAnswers("""
				{"status": "COMPLETED", "detail": null,
				 "tests": [{"testName": "adds", "outcome": "FAILED", "message": "Expected 2, but got 1."}]}""");

		NewExecution result = client().run(Framework.JAVA_JUNIT5, "A.java", "class A {}",
				List.of(new CodeFile("B.java", "class B {}")), "class ATest {}");

		assertThat(result).isEqualTo(new NewExecution(ExecutionStatus.COMPLETED, null,
				List.of(new NewTestResult("adds", TestOutcome.FAILED, "Expected 2, but got 1."))));
		assertThat(json.readTree(request.join()))
			.isEqualTo(json.readTree("""
					{"sourceName": "A.java", "sourceCode": "class A {}",
					 "otherFiles": [{"name": "B.java", "code": "class B {}"}], "testCode": "class ATest {}"}"""));
	}

	@Test
	void sendsTypeScriptToItsOwnRunner() {
		runnerAnswers("{\"status\": \"NO_TESTS\", \"tests\": []}");

		NewExecution result = new SocketTestRunnerClient("", socket.toString(), json).run(Framework.TS_VITEST, "a.ts", "",
				List.of(), "");

		assertThat(result.status()).isEqualTo(ExecutionStatus.NO_TESTS);
	}

	/** The tests share the container with the runner, so its answer may be forged. */
	@ParameterizedTest
	@ValueSource(strings = { "", "null", "{}", "{\"status\": \"HACKED\", \"tests\": []}", "{\"status\": \"COMPLETED\"}",
			"{\"status\": \"COMPLETED\", \"tests\": [null]}",
			"{\"status\": \"COMPLETED\", \"tests\": [{\"outcome\": \"PASSED\"}]}",
			"{\"status\": \"COMPLETED\", \"tests\": [{\"testName\": \"a\"}]}",
			"{\"status\": \"CRASHED\", \"detail\": \"\\u0000\", \"tests\": []}" })
	void unexpectedAnswerIsAnError(String answer) {
		runnerAnswers(answer);

		assertUnavailable(client());
	}

	@Test
	void silentRunnerIsAnError() {
		assertUnavailable(new SocketTestRunnerClient(Map.of(Framework.JAVA_JUNIT5, socket.toString()), json,
				Duration.ofMillis(300)));
	}

	@Test
	void missingRunnerIsAnError() {
		assertUnavailable(new SocketTestRunnerClient(folder.resolve("other.sock").toString(), socket.toString(), json));
	}

	@Test
	void withoutDockerComposeSaysWhyTestsAreNotRun() {
		assertThat(assertUnavailable(new SocketTestRunnerClient("", socket.toString(), json))).contains("Docker Compose");
	}

	private SocketTestRunnerClient client() {
		return new SocketTestRunnerClient(socket.toString(), "", json);
	}

	private static String assertUnavailable(SocketTestRunnerClient client) {
		String[] message = new String[1];
		assertThatExceptionOfType(ApiException.class).isThrownBy(() -> client.run(Framework.JAVA_JUNIT5, "A.java", "class A {}", List.of(), "class ATest {}"))
			.satisfies(ex -> {
				assertThat(ex.getStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
				message[0] = ex.getMessage();
			});
		return message[0];
	}

	private CompletableFuture<String> runnerAnswers(String answer) {
		return CompletableFuture.supplyAsync(() -> {
			try (SocketChannel client = server.accept()) {
				String request = new String(Channels.newInputStream(client).readAllBytes(), StandardCharsets.UTF_8);
				Channels.newOutputStream(client).write(answer.getBytes(StandardCharsets.UTF_8));
				return request;
			}
			catch (IOException ex) {
				throw new IllegalStateException(ex);
			}
		});
	}

}
