package com.unittests.studio.execution;

import java.io.IOException;
import java.net.UnixDomainSocketAddress;
import java.nio.channels.Channels;
import java.nio.channels.SocketChannel;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.TimeUnit;

import com.unittests.studio.common.ApiException;
import com.unittests.studio.common.CodeFile;
import com.unittests.studio.history.Framework;
import com.unittests.studio.history.NewExecution;
import com.unittests.studio.history.NewExecution.NewTestResult;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * Talks to the runner containers through socket files on shared volumes, because those containers have
 * no network. Their answers are checked like any other input: the tests run there could forge them.
 */
@Component
class SocketTestRunnerClient implements TestRunnerClient {

	private static final Logger log = LoggerFactory.getLogger(SocketTestRunnerClient.class);

	/** The runner stops the tests after 20 seconds, and may first have to finish another run. */
	private static final Duration TIMEOUT = Duration.ofSeconds(60);

	private static final int MAX_ANSWER_BYTES = 1_000_000;

	private static final int MAX_TESTS = 200;

	private static final int MAX_TEXT = 500;

	private final Map<Framework, String> sockets;

	private final JsonMapper json;

	private final Duration timeout;

	@Autowired
	SocketTestRunnerClient(@Value("${studio.runner.java-socket}") String javaSocket,
			@Value("${studio.runner.js-socket}") String jsSocket, JsonMapper json) {
		this(Map.of(Framework.JAVA_JUNIT5, javaSocket, Framework.TS_VITEST, jsSocket), json, TIMEOUT);
	}

	SocketTestRunnerClient(Map<Framework, String> sockets, JsonMapper json, Duration timeout) {
		this.sockets = sockets;
		this.json = json;
		this.timeout = timeout;
	}

	@Override
	public NewExecution run(Framework framework, String sourceName, String sourceCode, List<CodeFile> otherFiles,
			String testCode) {
		String socket = sockets.get(framework);
		if (socket.isBlank()) {
			throw unavailable("Tests are run only when the whole application is started with Docker Compose.");
		}
		byte[] answer = exchange(socket, json.writeValueAsBytes(
				Map.of("sourceName", sourceName, "sourceCode", sourceCode, "otherFiles", otherFiles,
						"testCode", testCode)));
		NewExecution execution = null;
		try {
			execution = json.readValue(answer, NewExecution.class);
		}
		catch (JacksonException ex) {
			// Reported below. The exception is dropped, because it may quote the code.
		}
		if (execution == null || !isValid(execution)) {
			log.warn("The runner gave an unreadable answer");
			throw unavailable("The tests could not be run this time.");
		}
		return execution;
	}

	private byte[] exchange(String socket, byte[] request) {
		try (SocketChannel channel = SocketChannel.open(UnixDomainSocketAddress.of(socket))) {
			// Such a socket has no timeout of its own. Closing it ends the waiting.
			CompletableFuture<Void> alarm = CompletableFuture.runAsync(() -> close(channel),
					CompletableFuture.delayedExecutor(timeout.toMillis(), TimeUnit.MILLISECONDS));
			try {
				Channels.newOutputStream(channel).write(request);
				channel.shutdownOutput();
				return Channels.newInputStream(channel).readNBytes(MAX_ANSWER_BYTES);
			}
			finally {
				alarm.cancel(false);
			}
		}
		catch (IOException ex) {
			log.warn("The runner did not answer: {}", ex.getClass().getSimpleName());
			throw unavailable("The part of the application that runs tests did not answer.");
		}
	}

	private static void close(SocketChannel channel) {
		try {
			channel.close();
		}
		catch (IOException ex) {
			throw new CompletionException(ex);
		}
	}

	private static boolean isValid(NewExecution execution) {
		return execution.status() != null && isText(execution.detail()) && execution.tests() != null
				&& execution.tests().size() <= MAX_TESTS && execution.tests().stream().allMatch(SocketTestRunnerClient::isValid);
	}

	private static boolean isValid(NewTestResult test) {
		return test != null && test.testName() != null && isText(test.testName()) && test.outcome() != null
				&& isText(test.message());
	}

	/** PostgreSQL cannot store the null character. */
	private static boolean isText(String value) {
		return value == null || (value.length() <= MAX_TEXT && value.indexOf('\0') < 0);
	}

	private static ApiException unavailable(String message) {
		return new ApiException(HttpStatus.SERVICE_UNAVAILABLE, message);
	}

}
