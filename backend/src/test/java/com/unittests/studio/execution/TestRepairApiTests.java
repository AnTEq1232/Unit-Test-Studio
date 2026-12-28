package com.unittests.studio.execution;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.contains;
import static org.mockito.ArgumentMatchers.eq;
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
import com.unittests.studio.ai.AiResultDto;
import com.unittests.studio.ai.AiTestGeneratorClient;
import com.unittests.studio.common.ApiException;
import com.unittests.studio.history.EdgeCaseCategory;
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

/** Exercises the repair over HTTP with the real filters and PostgreSQL. Gemini and the runner are replaced. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = "studio.generation.per-day=2")
@AutoConfigureMockMvc
class TestRepairApiTests {

	private static final String HISTORY = "/api/tests/history";

	private static final String BROWSER = "A".repeat(43);

	private static final String BUG = "@Test void bug() { assertEquals(2, a.one()); }";

	private static final String FIRST = "class ATest { " + BUG + " @Test void stub() { when(1); } }";

	private static final String REPAIRED = "class ATest { " + BUG + " @Test void stub() { when(a.one()); } }";

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	@MockitoBean
	private TestRunnerClient runner;

	@MockitoBean
	private AiTestGeneratorClient ai;

	@BeforeEach
	void startEmpty() {
		jdbc.sql("DELETE FROM test_runs").update();
		jdbc.sql("DELETE FROM daily_usage").update();
	}

	@Test
	void repairsTestsThatDoNotCompileOnlyOnce() throws Exception {
		UUID id = executed(new NewExecution(ExecutionStatus.TEST_DOES_NOT_COMPILE, "line 1: ';' expected", List.of()));
		given(ai.repair(eq("A.java"), eq("class A {}"), eq(List.of()), eq(FIRST), contains("line 1: ';' expected"),
				eq(Framework.JAVA_JUNIT5)))
			.willAnswer(call -> {
				assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
				return answer(REPAIRED);
			});
		given(runner.run(Framework.JAVA_JUNIT5, "A.java", "class A {}", List.of(), REPAIRED)).willReturn(completed(TestOutcome.FAILED, TestOutcome.PASSED));

		for (int i = 0; i < 2; i++) {
			repair(id, BROWSER).andExpect(status().isOk())
				.andExpect(jsonPath("$.repair").value("REPAIRED"))
				.andExpect(jsonPath("$.generatedTestCode").value(REPAIRED))
				.andExpect(jsonPath("$.tokensUsed").value(15))
				.andExpect(jsonPath("$.execution.status").value("COMPLETED"))
				.andExpect(jsonPath("$.execution.detail").isEmpty())
				.andExpect(jsonPath("$.execution.tests.length()").value(2))
				.andExpect(jsonPath("$.edgeCases.length()").value(1))
				.andExpect(jsonPath("$.edgeCases[0].id").isNotEmpty())
				.andExpect(jsonPath("$.edgeCases[0].title").value("New"));
		}

		verify(ai, times(1)).repair(any(), any(), any(), any(), any(), any());
		assertThat(usedToday()).isEqualTo(1);
	}

	@Test
	void repairsAnIncorrectTestAndLeavesAPossibleBug() throws Exception {
		UUID id = executed(completed(TestOutcome.FAILED, TestOutcome.BROKEN));
		given(ai.repair(any(), any(), any(), any(), contains("stub: Bad stubbing."), any())).willReturn(answer(REPAIRED));
		given(runner.run(Framework.JAVA_JUNIT5, "A.java", "class A {}", List.of(), REPAIRED)).willReturn(completed(TestOutcome.FAILED, TestOutcome.PASSED));

		repair(id, BROWSER).andExpect(jsonPath("$.repair").value("REPAIRED"))
			.andExpect(jsonPath("$.execution.tests[0].outcome").value("FAILED"));
	}

	@Test
	void rejectsARepairThatChangesATestWithAPossibleBug() throws Exception {
		UUID id = executed(completed(TestOutcome.FAILED, TestOutcome.BROKEN));
		given(ai.repair(any(), any(), any(), any(), any(), any()))
			.willReturn(answer(REPAIRED.replace("assertEquals(2", "assertEquals(1")));

		assertKeepsTheFirstTests(id);

		verify(runner, times(1)).run(any(), any(), any(), any(), any());
	}

	@Test
	void protectsAPossibleBugInTypeScriptTests() throws Exception {
		String bug = "it('bug', () => { expect(one()).toBe(2); }); ";
		UUID id = executed(completed(TestOutcome.FAILED, TestOutcome.BROKEN));
		jdbc.sql("UPDATE test_runs SET framework = 'TS_VITEST', generated_test_code = ?")
			.param(bug + "it('stub', () => { mock(1); });")
			.update();
		String repaired = bug + "it('stub', () => { mock(one); });";
		given(ai.repair(any(), any(), any(), any(), any(), eq(Framework.TS_VITEST)))
			.willReturn(answer(repaired.replace("toBe(2)", "toBe(1)")), answer(repaired));
		given(runner.run(Framework.TS_VITEST, "A.java", "class A {}", List.of(), repaired))
			.willReturn(completed(TestOutcome.FAILED, TestOutcome.PASSED));

		repair(id, BROWSER).andExpect(jsonPath("$.repair").value("FAILED"));
		jdbc.sql("UPDATE test_runs SET repair_status = NULL").update();
		repair(id, BROWSER).andExpect(jsonPath("$.repair").value("REPAIRED"));
	}

	/** For example when the shared set-up was changed. */
	@Test
	void rejectsARepairThatHidesAPossibleBug() throws Exception {
		UUID id = executed(completed(TestOutcome.FAILED, TestOutcome.BROKEN));
		given(ai.repair(any(), any(), any(), any(), any(), any())).willReturn(answer(REPAIRED));
		given(runner.run(Framework.JAVA_JUNIT5, "A.java", "class A {}", List.of(), REPAIRED)).willReturn(completed(TestOutcome.PASSED, TestOutcome.PASSED));

		assertKeepsTheFirstTests(id);
	}

	@Test
	void rejectsARepairThatDoesNotHelp() throws Exception {
		UUID id = executed(completed(TestOutcome.FAILED, TestOutcome.BROKEN));
		given(ai.repair(any(), any(), any(), any(), any(), any())).willReturn(answer(REPAIRED));
		given(runner.run(Framework.JAVA_JUNIT5, "A.java", "class A {}", List.of(), REPAIRED)).willReturn(completed(TestOutcome.FAILED, TestOutcome.BROKEN));

		assertKeepsTheFirstTests(id);
	}

	@Test
	void keepsTheFirstTestsWhenGeminiFails() throws Exception {
		UUID id = executed(completed(TestOutcome.FAILED, TestOutcome.BROKEN));
		given(ai.repair(any(), any(), any(), any(), any(), any()))
			.willThrow(new ApiException(HttpStatus.BAD_GATEWAY, "Unreadable."));

		assertKeepsTheFirstTests(id);
	}

	@Test
	void doesNotAskGeminiOverTheDailyLimit() throws Exception {
		UUID id = executed(completed(TestOutcome.FAILED, TestOutcome.BROKEN));
		jdbc.sql("""
				INSERT INTO daily_usage (usage_date, request_count)
				VALUES ((now() AT TIME ZONE 'America/Los_Angeles')::date, 2)
				""").update();

		assertKeepsTheFirstTests(id);

		verifyNoInteractions(ai);
	}

	@Test
	void correctForeignAndNotExecutedTestsAreNotRepaired() throws Exception {
		UUID failed = executed(completed(TestOutcome.FAILED, TestOutcome.PASSED));
		repair(failed, BROWSER).andExpect(status().isOk()).andExpect(jsonPath("$.repair").isEmpty());
		UUID missing = executed(new NewExecution(ExecutionStatus.NEEDS_OTHER_CODE, "Price", List.of()));
		repair(missing, BROWSER).andExpect(status().isOk()).andExpect(jsonPath("$.repair").isEmpty());
		repair(insertRun(), BROWSER).andExpect(status().isOk()).andExpect(jsonPath("$.repair").isEmpty());
		UUID broken = executed(completed(TestOutcome.PASSED, TestOutcome.BROKEN));
		repair(broken, "B".repeat(43)).andExpect(status().isNotFound());

		verifyNoInteractions(ai);
	}

	private void assertKeepsTheFirstTests(UUID id) throws Exception {
		repair(id, BROWSER).andExpect(status().isOk())
			.andExpect(jsonPath("$.repair").value("FAILED"))
			.andExpect(jsonPath("$.generatedTestCode").value(FIRST))
			.andExpect(jsonPath("$.execution.tests[0].outcome").value("FAILED"))
			.andExpect(jsonPath("$.execution.tests[1].outcome").value("BROKEN"))
			.andExpect(jsonPath("$.edgeCases[0].title").value("Old"));
	}

	private static NewExecution completed(TestOutcome bug, TestOutcome stub) {
		return new NewExecution(ExecutionStatus.COMPLETED, null, List.of(new NewTestResult("bug", bug, null),
				new NewTestResult("stub", stub, stub == TestOutcome.BROKEN ? "Bad stubbing." : null)));
	}

	private static AiResultDto answer(String testCode) {
		return new AiResultDto(testCode, List.of(new AiResultDto.EdgeCase("New", EdgeCaseCategory.BOUNDARY, "Checks.",
				"stub", "Fails if it is wrong.")), "test-model", 5);
	}

	private UUID executed(NewExecution result) throws Exception {
		UUID id = insertRun();
		given(runner.run(Framework.JAVA_JUNIT5, "A.java", "class A {}", List.of(), FIRST)).willReturn(result);
		send(id, "execution", BROWSER).andExpect(status().isOk());
		return id;
	}

	private int usedToday() {
		return jdbc.sql("SELECT coalesce(sum(request_count), 0) FROM daily_usage").query(Integer.class).single();
	}

	private ResultActions repair(UUID id, String browserId) throws Exception {
		return send(id, "repair", browserId);
	}

	private ResultActions send(UUID id, String action, String browserId) throws Exception {
		Cookie token = mvc.perform(get(HISTORY)).andReturn().getResponse().getCookie("XSRF-TOKEN");
		assertThat(token).isNotNull();
		return mvc.perform(post(HISTORY + "/" + id + "/" + action).cookie(new Cookie("browser_id", browserId), token)
			.header("X-XSRF-TOKEN", token.getValue()));
	}

	private UUID insertRun() throws Exception {
		UUID id = UUID.randomUUID();
		String hash = HexFormat.of()
			.formatHex(MessageDigest.getInstance("SHA-256").digest(BROWSER.getBytes(StandardCharsets.UTF_8)));
		jdbc.sql("""
				INSERT INTO test_runs (id, browser_id_hash, source_name, framework, source_code,
				                       generated_test_code, model_used, tokens_used, created_at)
				VALUES (?, ?, 'A.java', 'JAVA_JUNIT5', 'class A {}', ?, 'test-model', 10, now())
				""").params(id, hash, FIRST).update();
		jdbc.sql("""
				INSERT INTO edge_cases (id, test_run_id, title, category, description, test_name)
				VALUES (?, ?, 'Old', 'BOUNDARY', 'Checks.', 'stub')
				""").params(UUID.randomUUID(), id).update();
		return id;
	}

}
