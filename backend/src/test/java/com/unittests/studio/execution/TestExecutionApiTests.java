package com.unittests.studio.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;
import java.util.List;
import java.util.UUID;

import com.unittests.studio.TestcontainersConfiguration;
import com.unittests.studio.common.ApiException;
import com.unittests.studio.history.ExecutionStatus;
import com.unittests.studio.history.Framework;
import com.unittests.studio.history.NewExecution;
import com.unittests.studio.history.NewExecution.NewTestResult;
import com.unittests.studio.history.TestOutcome;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionSynchronizationManager;

/** Exercises running tests over HTTP with the real filters and PostgreSQL. Only the runner is replaced. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class TestExecutionApiTests {

	private static final String HISTORY = "/api/tests/history/";

	private static final String BROWSER = "A".repeat(43);

	private static final NewExecution RESULT = new NewExecution(ExecutionStatus.COMPLETED, null,
			List.of(new NewTestResult("subtracts", TestOutcome.PASSED, null),
					new NewTestResult("adds", TestOutcome.FAILED, "Expected 2, but got 1.")));

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	@MockitoBean
	private TestRunnerClient runner;

	@BeforeEach
	void startEmpty() {
		jdbc.sql("DELETE FROM test_runs").update();
	}

	@Test
	void runsSavedTestsOnceAndKeepsTheResult() throws Exception {
		UUID id = insertRun("JAVA_JUNIT5");
		given(runner.run(Framework.JAVA_JUNIT5, "A.java", "class A {}", List.of(), "class ATest {}")).willAnswer(call -> {
			assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
			return RESULT;
		});

		assertShowsResult(execute(id, BROWSER));
		assertShowsResult(execute(id, BROWSER));
		assertShowsResult(mvc.perform(get(HISTORY + id).cookie(browser(BROWSER))));

		verify(runner, times(1)).run(any(), any(), any(), any(), any());
	}

	@Test
	void reasonForNotRunningIsKeptToo() throws Exception {
		UUID id = insertRun("JAVA_JUNIT5");
		given(runner.run(any(), any(), any(), any(), any()))
			.willReturn(new NewExecution(ExecutionStatus.NEEDS_OTHER_CODE, "Price", List.of()));

		execute(id, BROWSER).andExpect(status().isOk());

		mvc.perform(get(HISTORY + id).cookie(browser(BROWSER)))
			.andExpect(jsonPath("$.execution.status").value("NEEDS_OTHER_CODE"))
			.andExpect(jsonPath("$.execution.detail").value("Price"));
	}

	@Test
	void unavailableRunnerLeavesTheRunAsNotRun() throws Exception {
		UUID id = insertRun("JAVA_JUNIT5");
		given(runner.run(any(), any(), any(), any(), any())).willThrow(new ApiException(HttpStatus.SERVICE_UNAVAILABLE, "No runner."));

		execute(id, BROWSER).andExpect(status().isServiceUnavailable())
			.andExpect(jsonPath("$.message").value("No runner."));

		mvc.perform(get(HISTORY + id).cookie(browser(BROWSER)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.execution").isEmpty());
	}

	@Test
	void runsTypeScriptTests() throws Exception {
		UUID id = insertRun("TS_VITEST");
		given(runner.run(Framework.TS_VITEST, "A.java", "class A {}", List.of(), "class ATest {}")).willReturn(RESULT);

		assertShowsResult(execute(id, BROWSER));
	}

	@Test
	void foreignTestsAreNotRun() throws Exception {
		execute(insertRun("JAVA_JUNIT5"), "B".repeat(43)).andExpect(status().isNotFound());

		verifyNoInteractions(runner);
	}

	@Test
	void requestWithoutCsrfTokenIsRejected() throws Exception {
		mvc.perform(post(HISTORY + insertRun("JAVA_JUNIT5") + "/execution").cookie(browser(BROWSER)))
			.andExpect(status().isForbidden());

		verifyNoInteractions(runner);
	}

	@Test
	void deletingTheRunDeletesItsResults() throws Exception {
		UUID id = insertRun("JAVA_JUNIT5");
		given(runner.run(any(), any(), any(), any(), any())).willReturn(RESULT);
		execute(id, BROWSER).andExpect(status().isOk());

		jdbc.sql("DELETE FROM test_runs").update();

		assertThat(jdbc.sql("SELECT count(*) FROM test_results").query(Integer.class).single()).isZero();
	}

	private static void assertShowsResult(ResultActions response) throws Exception {
		response.andExpect(status().isOk())
			.andExpect(jsonPath("$.execution.status").value("COMPLETED"))
			.andExpect(jsonPath("$.execution.tests[*].testName", contains("adds", "subtracts")))
			.andExpect(jsonPath("$.execution.tests[0].outcome").value("FAILED"))
			.andExpect(jsonPath("$.execution.tests[0].message").value("Expected 2, but got 1."));
	}

	private ResultActions execute(UUID id, String browserId) throws Exception {
		Cookie token = mvc.perform(get(HISTORY.substring(0, HISTORY.length() - 1)))
			.andReturn()
			.getResponse()
			.getCookie("XSRF-TOKEN");
		assertThat(token).isNotNull();
		return mvc.perform(post(HISTORY + id + "/execution").cookie(browser(browserId), token)
			.header("X-XSRF-TOKEN", token.getValue()));
	}

	private static Cookie browser(String id) {
		return new Cookie("browser_id", id);
	}

	private UUID insertRun(String framework) throws Exception {
		UUID id = UUID.randomUUID();
		String hash = HexFormat.of()
			.formatHex(MessageDigest.getInstance("SHA-256").digest(BROWSER.getBytes(StandardCharsets.UTF_8)));
		jdbc.sql("""
				INSERT INTO test_runs (id, browser_id_hash, source_name, framework, source_code,
				                       generated_test_code, model_used, created_at)
				VALUES (?, ?, 'A.java', ?, 'class A {}', 'class ATest {}', 'test-model', now())
				""").params(id, hash, framework).update();
		return id;
	}

}
