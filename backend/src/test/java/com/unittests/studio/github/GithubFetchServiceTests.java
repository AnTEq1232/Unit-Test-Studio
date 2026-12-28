package com.unittests.studio.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;
import com.unittests.studio.common.ApiException;
import com.unittests.studio.common.CodeFile;
import com.unittests.studio.config.RestClientConfig;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpRequest;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.support.HttpRequestWrapper;
import org.springframework.web.client.RestClient;

/**
 * Uses the real HTTP client settings, but sends every request to a small local server that plays
 * the role of GitHub.
 */
class GithubFetchServiceTests {

	private static final String LINK = "https://github.com/owner/repo/blob/main/Cart.java";

	private final List<URI> requested = new CopyOnWriteArrayList<>();

	private final ExecutorService serverThreads = Executors.newCachedThreadPool();

	private HttpServer server;

	private GithubFetchService service;

	@BeforeEach
	void startServer() throws IOException {
		server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
		server.setExecutor(serverThreads);
		server.start();
		RestClient client = new RestClientConfig().githubRestClient()
			.mutate()
			.requestInterceptor((request, body, execution) -> {
				requested.add(request.getURI());
				return execution.execute(redirectedToLocalServer(request), body);
			})
			.build();
		service = new GithubFetchService(client);
	}

	@AfterEach
	void stopServer() {
		server.stop(0);
		serverThreads.shutdownNow();
	}

	@Test
	void returnsNameAndCodeFromTheRawAddress() {
		githubAnswers(200, "class Cart { String name = \"Żółw\"; }\r\n");

		assertThat(service.fetch(LINK))
			.isEqualTo(new GithubFile("Cart.java", "class Cart { String name = \"Żółw\"; }\r\n"));
		assertThat(requested)
			.containsExactly(URI.create("https://raw.githubusercontent.com/owner/repo/main/Cart.java"));
	}

	@Test
	void invalidLinkIsNeverRequested() {
		assertFails("https://localhost/owner/repo/main/Cart.java", HttpStatus.BAD_REQUEST);

		assertThat(requested).isEmpty();
	}

	@Test
	void missingOrPrivateFileGivesReadableError() {
		githubAnswers(404, "404: Not Found");

		assertThat(assertFails(LINK, HttpStatus.NOT_FOUND)).contains("not found", "public");
	}

	@Test
	void redirectIsNotFollowed() {
		List<String> visited = new CopyOnWriteArrayList<>();
		server.createContext("/internal", exchange -> {
			visited.add("internal");
			respond(exchange, 200, "class Internal {}".getBytes(StandardCharsets.UTF_8));
		});
		githubHandles(exchange -> {
			exchange.getResponseHeaders().add("Location", "/internal");
			respond(exchange, 302, new byte[0]);
		});

		assertFails(LINK, HttpStatus.BAD_GATEWAY);

		assertThat(visited).isEmpty();
	}

	@Test
	void githubFailureGivesReadableError() {
		githubAnswers(500, "internal details");

		assertThat(assertFails(LINK, HttpStatus.BAD_GATEWAY)).doesNotContain("internal details");
	}

	@Test
	void githubLimitSaysWhenToTryAgain() {
		githubHandles(exchange -> {
			exchange.getResponseHeaders().add("Retry-After", "90");
			respond(exchange, 429, new byte[0]);
		});

		assertThat(assertFails(LINK, HttpStatus.TOO_MANY_REQUESTS)).contains("90 seconds");
	}

	@Test
	void githubLimitWithoutTimeIsStillReadable() {
		githubAnswers(429, "");

		assertThat(assertFails(LINK, HttpStatus.TOO_MANY_REQUESTS)).contains("later");
	}

	@Test
	void acceptsFileExactlyAtBothLimits() {
		// 15,000 characters of 3 bytes each: 45,000 bytes
		String code = "€".repeat(15_000);
		githubAnswers(200, code);

		assertThat(service.fetch(LINK).sourceCode()).isEqualTo(code);
	}

	@Test
	void rejectsOneCharacterTooMany() {
		githubAnswers(200, "a".repeat(15_001));

		assertThat(assertFails(LINK, HttpStatus.CONTENT_TOO_LARGE)).contains("15,000 characters");
	}

	@Test
	void rejectsOneByteTooMany() {
		githubAnswers(200, "€".repeat(15_000) + "a");

		assertThat(assertFails(LINK, HttpStatus.CONTENT_TOO_LARGE)).contains("45,000 bytes");
	}

	@Test
	void stopsDownloadingOnceTheFileIsTooLarge() throws InterruptedException {
		CountDownLatch connectionClosed = new CountDownLatch(1);
		githubHandles(exchange -> {
			exchange.sendResponseHeaders(200, 0);
			byte[] chunk = "a".repeat(8_192).getBytes(StandardCharsets.UTF_8);
			try {
				while (true) {
					exchange.getResponseBody().write(chunk);
				}
			}
			catch (IOException ex) {
				connectionClosed.countDown();
			}
		});

		assertTimeoutPreemptively(Duration.ofSeconds(3), () -> assertFails(LINK, HttpStatus.CONTENT_TOO_LARGE));
		assertThat(connectionClosed.await(3, TimeUnit.SECONDS)).isTrue();
	}

	@Test
	void givesUpWhenTheDownloadStalls() {
		githubHandles(exchange -> {
			exchange.sendResponseHeaders(200, 0);
			exchange.getResponseBody().write('a');
			exchange.getResponseBody().flush();
			waitUntilInterrupted();
		});

		assertTimeoutPreemptively(Duration.ofSeconds(8), () -> assertFails(LINK, HttpStatus.BAD_GATEWAY));
	}

	@Test
	void givesUpWhenGithubDoesNotAnswer() {
		githubHandles(exchange -> waitUntilInterrupted());

		assertTimeoutPreemptively(Duration.ofSeconds(8), () -> assertFails(LINK, HttpStatus.BAD_GATEWAY));
	}

	@Test
	void unreachableGithubGivesReadableError() {
		server.stop(0);

		assertFails(LINK, HttpStatus.BAD_GATEWAY);
	}

	@Test
	void rejectsContentThatIsNotText() {
		githubHandles(exchange -> respond(exchange, 200, new byte[] { 'a', (byte) 0xff, 'b' }));

		assertThat(assertFails(LINK, HttpStatus.UNPROCESSABLE_CONTENT)).contains("UTF-8");
	}

	/** PostgreSQL cannot store this character, so such a file could never be saved in the history. */
	@Test
	void rejectsNullCharacter() {
		githubAnswers(200, "class\0Cart");

		assertFails(LINK, HttpStatus.UNPROCESSABLE_CONTENT);
	}

	@Test
	void removesInvisibleByteOrderMark() {
		githubAnswers(200, "\uFEFFclass Cart {}");

		assertThat(service.fetch(LINK).sourceCode()).isEqualTo("class Cart {}");
	}

	@Test
	void findsRelatedFilesByTheirImports() {
		serves("ui/Button.tsx", "button");
		serves("lib/index.ts", "lib");
		serves("util.ts", "util");

		assertThat(service.fetchRelated(LINK, List.of("ui/Button", "lib", "missing", "util.js", "Price.java", "../x")))
			.containsExactly(new CodeFile("ui/Button.tsx", "button"), new CodeFile("lib/index.ts", "lib"),
					new CodeFile("util.ts", "util"));
		assertThat(requested).allSatisfy(uri -> assertThat(uri.toString())
			.startsWith("https://raw.githubusercontent.com/owner/repo/main/"));
	}

	@Test
	void relatedFileThatCannotBeUsedIsLeftOut() {
		serves("Big.java", "a".repeat(15_001));

		assertThat(service.fetchRelated(LINK, List.of("Big.java"))).isEmpty();
	}

	@Test
	void githubLimitAlsoStopsRelatedFiles() {
		server.createContext("/owner/repo/main/Price.java", exchange -> respond(exchange, 429, new byte[0]));

		assertThatExceptionOfType(ApiException.class)
			.isThrownBy(() -> service.fetchRelated(LINK, List.of("Price.java")))
			.satisfies(ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS));
	}

	private void serves(String path, String code) {
		String address = "/owner/repo/main/" + path;
		// The server also sends longer addresses here, such as index.tsx for index.ts
		server.createContext(address, exchange -> respond(exchange,
				exchange.getRequestURI().getPath().equals(address) ? 200 : 404, code.getBytes(StandardCharsets.UTF_8)));
	}

	private String assertFails(String link, HttpStatus status) {
		String[] message = new String[1];
		assertThatExceptionOfType(ApiException.class).isThrownBy(() -> service.fetch(link)).satisfies(ex -> {
			assertThat(ex.getStatus()).isEqualTo(status);
			message[0] = ex.getMessage();
		});
		return message[0];
	}

	private void githubAnswers(int status, String body) {
		githubHandles(exchange -> respond(exchange, status, body.getBytes(StandardCharsets.UTF_8)));
	}

	private void githubHandles(HttpHandler handler) {
		server.createContext("/owner/repo/main/Cart.java", handler);
	}

	private static void respond(HttpExchange exchange, int status, byte[] body) throws IOException {
		try (exchange) {
			exchange.sendResponseHeaders(status, body.length == 0 ? -1 : body.length);
			exchange.getResponseBody().write(body);
		}
	}

	private static void waitUntilInterrupted() {
		try {
			Thread.sleep(Duration.ofMinutes(1));
		}
		catch (InterruptedException ex) {
			Thread.currentThread().interrupt();
		}
	}

	private HttpRequest redirectedToLocalServer(HttpRequest request) {
		URI local = URI.create("http://localhost:" + server.getAddress().getPort() + request.getURI().getRawPath());
		return new HttpRequestWrapper(request) {
			@Override
			public URI getURI() {
				return local;
			}
		};
	}

}
