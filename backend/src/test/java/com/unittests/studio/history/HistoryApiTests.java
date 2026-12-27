package com.unittests.studio.history;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.HexFormat;
import java.util.UUID;

import com.unittests.studio.TestcontainersConfiguration;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

/** Exercises the history API over HTTP with the real security filters and a real PostgreSQL. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class HistoryApiTests {

	private static final String HISTORY = "/api/tests/history";

	private static final String BROWSER_A = "A".repeat(43);

	private static final String BROWSER_B = "B".repeat(43);

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcTemplate jdbc;

	@Test
	void firstVisitCreatesProtectedBrowserCookie() throws Exception {
		mvc.perform(get(HISTORY))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(0)))
			.andExpect(cookie().httpOnly("browser_id", true))
			.andExpect(cookie().secure("browser_id", false))
			.andExpect(cookie().sameSite("browser_id", "Strict"))
			.andExpect(cookie().path("browser_id", "/api"))
			.andExpect(cookie().maxAge("browser_id", (int) Duration.ofDays(30).toSeconds()));
	}

	@Test
	void everyNewBrowserGetsDifferentIdentifier() throws Exception {
		assertThat(newBrowserId()).hasSize(43).isNotEqualTo(newBrowserId());
	}

	@Test
	void returningBrowserKeepsItsIdentifier() throws Exception {
		mvc.perform(get(HISTORY).cookie(browser(BROWSER_A))).andExpect(cookie().value("browser_id", BROWSER_A));
	}

	@Test
	void malformedIdentifierIsReplaced() throws Exception {
		mvc.perform(get(HISTORY).cookie(browser("guessable")))
			.andExpect(status().isOk())
			.andExpect(cookie().value("browser_id", not("guessable")));
	}

	@Test
	void listsOnlyOwnRunsNewestFirstWithoutCode() throws Exception {
		insertRun(BROWSER_A, "Older.java", Instant.now().minusSeconds(60));
		insertRun(BROWSER_A, "Newer.java", Instant.now());
		insertRun(BROWSER_B, "Foreign.java", Instant.now());

		mvc.perform(get(HISTORY).cookie(browser(BROWSER_A)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[*].sourceName", contains("Newer.java", "Older.java")))
			.andExpect(jsonPath("$[0].framework").value("JAVA_JUNIT5"))
			.andExpect(jsonPath("$[0].createdAt").isNotEmpty())
			.andExpect(content().string(not(containsString("class Secret"))));
	}

	@Test
	void listIsLimitedToFiftyRuns() throws Exception {
		for (int i = 0; i < 51; i++) {
			insertRun(BROWSER_A, "Run.java", Instant.now());
		}

		mvc.perform(get(HISTORY).cookie(browser(BROWSER_A))).andExpect(jsonPath("$", hasSize(50)));
	}

	@Test
	void showsOwnRunWithCodeAndEdgeCases() throws Exception {
		UUID id = insertRun(BROWSER_A, "Secret.java", Instant.now());
		insertEdgeCase(id, "Null input", "NULL_CHECK");
		insertEdgeCase(id, "Largest value", "BOUNDARY");

		mvc.perform(get(HISTORY + "/" + id).cookie(browser(BROWSER_A)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id.toString()))
			.andExpect(jsonPath("$.sourceCode").value("class Secret {}"))
			.andExpect(jsonPath("$.generatedTestCode").value("class SecretTest {}"))
			.andExpect(jsonPath("$.modelUsed").value("test-model"))
			.andExpect(jsonPath("$.edgeCases[*].title", contains("Largest value", "Null input")))
			.andExpect(jsonPath("$.edgeCases[0].category").value("BOUNDARY"))
			.andExpect(jsonPath("$.browserIdHash").doesNotExist());
	}

	/** Runs saved before tests were explained one by one have no test names. */
	@Test
	void showsOlderRunWithoutTestNames() throws Exception {
		UUID id = insertRun(BROWSER_A, "Secret.java", Instant.now());
		insertEdgeCase(id, "Null input", "NULL_CHECK");

		mvc.perform(get(HISTORY + "/" + id).cookie(browser(BROWSER_A)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.edgeCases[0].description").value("Description"))
			.andExpect(jsonPath("$.edgeCases[0].testName").isEmpty())
			.andExpect(jsonPath("$.edgeCases[0].failsIf").isEmpty());
	}

	@Test
	void foreignRunLooksExactlyLikeMissingRun() throws Exception {
		UUID foreign = insertRun(BROWSER_B, "Foreign.java", Instant.now());

		String foreignBody = notFoundBody(get(HISTORY + "/" + foreign));
		String missingBody = notFoundBody(get(HISTORY + "/" + UUID.randomUUID()));

		assertThat(foreignBody).isEqualTo(missingBody).contains("not found");
	}

	@Test
	void deletesOwnRunWithItsEdgeCases() throws Exception {
		UUID id = insertRun(BROWSER_A, "Secret.java", Instant.now());
		insertEdgeCase(id, "Null input", "NULL_CHECK");

		mvc.perform(withCsrf(delete(HISTORY + "/" + id))).andExpect(status().isNoContent());

		assertThat(count("test_runs")).isZero();
		assertThat(count("edge_cases")).isZero();
	}

	@Test
	void cannotDeleteForeignRun() throws Exception {
		UUID foreign = insertRun(BROWSER_B, "Foreign.java", Instant.now());

		mvc.perform(withCsrf(delete(HISTORY + "/" + foreign)))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.status").value(404));

		assertThat(count("test_runs")).isEqualTo(1);
	}

	@Test
	void deleteWithoutCsrfTokenIsRejected() throws Exception {
		UUID id = insertRun(BROWSER_A, "Secret.java", Instant.now());

		mvc.perform(delete(HISTORY + "/" + id).cookie(browser(BROWSER_A)))
			.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.status").value(403))
			.andExpect(jsonPath("$.message").isNotEmpty());

		assertThat(count("test_runs")).isEqualTo(1);
	}

	@Test
	void malformedRunIdGivesReadableError() throws Exception {
		mvc.perform(get(HISTORY + "/not-a-uuid").accept(MediaType.TEXT_HTML))
			.andExpect(status().isBadRequest())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.message").isNotEmpty())
			.andExpect(content().string(not(containsString("UUID"))));
	}

	@Test
	void unknownAddressAndMethodGiveReadableErrors() throws Exception {
		mvc.perform(get("/api/nothing-here"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").isNotEmpty());
		mvc.perform(withCsrf(post(HISTORY)))
			.andExpect(status().isMethodNotAllowed())
			.andExpect(jsonPath("$.message").isNotEmpty());
	}

	@Test
	void addressBlockedByFirewallGivesReadableError() throws Exception {
		mvc.perform(get(URI.create("/api//history")))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.status").value(400))
			.andExpect(jsonPath("$.message").isNotEmpty());
	}

	@Test
	void responsesCarrySecurityHeaders() throws Exception {
		mvc.perform(get(HISTORY))
			.andExpect(header().string("X-Content-Type-Options", "nosniff"))
			.andExpect(header().string("X-Frame-Options", "DENY"));
	}

	private String newBrowserId() throws Exception {
		return mvc.perform(get(HISTORY)).andReturn().getResponse().getCookie("browser_id").getValue();
	}

	private String notFoundBody(MockHttpServletRequestBuilder request) throws Exception {
		return mvc.perform(request.cookie(browser(BROWSER_A)))
			.andExpect(status().isNotFound())
			.andReturn()
			.getResponse()
			.getContentAsString(StandardCharsets.UTF_8);
	}

	/** Does what the frontend will do: reads the XSRF-TOKEN cookie and repeats it in a header. */
	private MockHttpServletRequestBuilder withCsrf(MockHttpServletRequestBuilder request) throws Exception {
		Cookie token = mvc.perform(get(HISTORY)).andReturn().getResponse().getCookie("XSRF-TOKEN");
		assertThat(token).isNotNull();
		return request.cookie(browser(BROWSER_A), token).header("X-XSRF-TOKEN", token.getValue());
	}

	private static Cookie browser(String id) {
		return new Cookie("browser_id", id);
	}

	private UUID insertRun(String browserId, String sourceName, Instant createdAt) throws Exception {
		UUID id = UUID.randomUUID();
		String hash = HexFormat.of()
			.formatHex(MessageDigest.getInstance("SHA-256").digest(browserId.getBytes(StandardCharsets.UTF_8)));
		jdbc.update("""
				INSERT INTO test_runs (id, browser_id_hash, source_name, framework, source_code,
				                       generated_test_code, model_used, created_at)
				VALUES (?, ?, ?, 'JAVA_JUNIT5', 'class Secret {}', 'class SecretTest {}', 'test-model', ?)
				""", id, hash, sourceName, createdAt.atOffset(ZoneOffset.UTC));
		return id;
	}

	private void insertEdgeCase(UUID runId, String title, String category) {
		jdbc.update("INSERT INTO edge_cases (id, test_run_id, title, category, description) VALUES (?, ?, ?, ?, ?)",
				UUID.randomUUID(), runId, title, category, "Description");
	}

	private int count(String table) {
		return jdbc.queryForObject("SELECT count(*) FROM " + table, Integer.class);
	}

}
