package com.unittests.studio.generator;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;

import com.unittests.studio.TestcontainersConfiguration;
import com.unittests.studio.ai.AiResultDto;
import com.unittests.studio.ai.AiTestGeneratorClient;
import com.unittests.studio.common.ApiException;
import com.unittests.studio.common.CodeFile;
import com.unittests.studio.history.EdgeCaseCategory;
import com.unittests.studio.history.Framework;
import io.github.bucket4j.Bucket;
import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import tools.jackson.databind.json.JsonMapper;

/** Exercises generation over HTTP with the real filters and PostgreSQL. Only Gemini is replaced. */
@Import(TestcontainersConfiguration.class)
@SpringBootTest(properties = { "studio.generation.per-minute=5", "studio.generation.per-day=30" })
@AutoConfigureMockMvc
class TestGenerationApiTests {

	private static final String GENERATE = "/api/tests/generate";

	private static final String HISTORY = "/api/tests/history";

	private static final String LINK = "https://github.com/owner/repo/blob/main/Cart.java";

	private static final Cookie BROWSER = new Cookie("browser_id", "A".repeat(43));

	private static final AiResultDto RESULT = new AiResultDto("class CartTest {}",
			List.of(new AiResultDto.EdgeCase("Null item", EdgeCaseCategory.NULL_CHECK, "Adds null.", "rejectsNull",
					"Fails if null is accepted."),
					new AiResultDto.EdgeCase("Full cart", EdgeCaseCategory.BOUNDARY, "Adds one item too many.",
							"rejectsTooMany", "Fails if the limit is not checked.")),
			"test-model", 79);

	@Autowired
	private MockMvc mvc;

	@Autowired
	private JdbcClient jdbc;

	@Autowired
	private Bucket generationBucket;

	@MockitoBean
	private AiTestGeneratorClient ai;

	private final JsonMapper json = JsonMapper.builder().build();

	@BeforeEach
	void startEmpty() {
		generationBucket.reset();
		jdbc.sql("DELETE FROM test_runs").update();
		jdbc.sql("DELETE FROM daily_usage").update();
	}

	@Test
	void returnsAndSavesTheRun() throws Exception {
		given(ai.generate("Cart.java", "class Cart {}", List.of(), Framework.JAVA_JUNIT5)).willReturn(RESULT);

		String response = mvc.perform(generate(Map.of("sourceUrl", LINK)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sourceName").value("Cart.java"))
			.andExpect(jsonPath("$.sourceUrl").value(LINK))
			.andExpect(jsonPath("$.framework").value("JAVA_JUNIT5"))
			.andExpect(jsonPath("$.generatedTestCode").value("class CartTest {}"))
			.andExpect(jsonPath("$.modelUsed").value("test-model"))
			.andExpect(jsonPath("$.tokensUsed").value(79))
			.andExpect(jsonPath("$.edgeCases[*].title", contains("Full cart", "Null item")))
			.andExpect(jsonPath("$.edgeCases[0].testName").value("rejectsTooMany"))
			.andExpect(jsonPath("$.edgeCases[0].failsIf").value("Fails if the limit is not checked."))
			.andExpect(jsonPath("$.browserIdHash").doesNotExist())
			.andReturn()
			.getResponse()
			.getContentAsString();

		String id = json.readTree(response).path("id").asString();
		String saved = mvc.perform(get(HISTORY + "/" + id).cookie(BROWSER))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(json.readTree(saved)).isEqualTo(json.readTree(response));
	}

	@Test
	void otherFilesAreGivenToGeminiAndSaved() throws Exception {
		List<CodeFile> files = List.of(new CodeFile("Price.java", "class Price {}"),
				new CodeFile("../tax/Vat.java", "class Vat {}"));
		given(ai.generate("Cart.java", "class Cart {}", files, Framework.JAVA_JUNIT5)).willReturn(RESULT);

		mvc.perform(generate(Map.of("otherFiles", files)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.otherFiles[*].name", contains("../tax/Vat.java", "Price.java")))
			.andExpect(jsonPath("$.otherFiles[0].code").value("class Vat {}"));
	}

	@Test
	void invalidOtherFilesAreRejectedAndNotCounted() throws Exception {
		for (String name : List.of("/etc/a.ts", "a/../b.ts", "./a.ts", "a\\\\b.ts", "a//b.ts", "node_modules/a.ts",
				"../node_modules/x/a.ts", "a.py", "a\n.ts", "a".repeat(253) + ".ts", "")) {
			assertRejected(Map.of("otherFiles", List.of(new CodeFile(name, ""))),
					"One of the added files has a name that is not allowed.");
		}
		assertRejected(Map.of("otherFiles", List.of(new CodeFile("a.ts", "\0"))),
				"One of the added files contains a character that is not allowed.");
		assertRejected(Map.of("otherFiles", List.of(new CodeFile("a.ts", "a".repeat(15_001)))),
				"One of the added files is too long. The limit is 15,000 characters.");
		assertRejected(Map.of("otherFiles", files(11, 1)), "At most 10 files can be added.");
		assertRejected(Map.of("otherFiles", files(4, 15_000)),
				"The files are too long. The limit for all of them is 60,000 characters.");
		assertRejected(Map.of("otherFiles", List.of(new CodeFile("Cart.java", ""))),
				"Two of the files have the same name.");
		assertRejected(Map.of("otherFiles", Collections.singletonList(null)), "The request contains invalid data.");

		verifyNoInteractions(ai);
		assertThat(usedToday()).isZero();
	}

	private static List<CodeFile> files(int count, int length) {
		return IntStream.range(0, count).mapToObj(i -> new CodeFile("F" + i + ".java", "a".repeat(length))).toList();
	}

	@Test
	void otherBrowsersDoNotSeeTheRun() throws Exception {
		given(ai.generate(any(), any(), any(), any())).willReturn(RESULT);
		mvc.perform(generate(Map.of())).andExpect(status().isOk());

		mvc.perform(get(HISTORY).cookie(new Cookie("browser_id", "B".repeat(43))))
			.andExpect(jsonPath("$", hasSize(0)));
		mvc.perform(get(HISTORY).cookie(BROWSER)).andExpect(jsonPath("$", hasSize(1)));
	}

	@Test
	void pastedCodeHasNoLink() throws Exception {
		given(ai.generate(any(), any(), any(), any())).willReturn(RESULT);

		mvc.perform(generate(Map.of("sourceUrl", " ")))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sourceUrl").isEmpty());
	}

	@Test
	void failedGenerationIsCountedButNotSaved() throws Exception {
		given(ai.generate(any(), any(), any(), any())).willThrow(new ApiException(HttpStatus.BAD_GATEWAY, "Unreadable."));

		mvc.perform(generate(Map.of()))
			.andExpect(status().isBadGateway())
			.andExpect(jsonPath("$.message").value("Unreadable."));

		assertThat(savedRuns()).isZero();
		assertThat(usedToday()).isEqualTo(1);
	}

	@Test
	void countsBeforeCallingGeminiAndKeepsNoTransactionOpen() throws Exception {
		given(ai.generate(any(), any(), any(), any())).willAnswer(call -> {
			assertThat(usedToday()).isEqualTo(1);
			assertThat(TransactionSynchronizationManager.isActualTransactionActive()).isFalse();
			return RESULT;
		});

		mvc.perform(generate(Map.of())).andExpect(status().isOk());
	}

	@Test
	void acceptsCodeExactlyAtTheLimit() throws Exception {
		given(ai.generate(any(), any(), any(), any())).willReturn(RESULT);

		mvc.perform(generate(Map.of("sourceCode", "a".repeat(15_000)))).andExpect(status().isOk());
	}

	@Test
	void invalidCodeOrNameSaysWhatIsWrongAndIsNotCounted() throws Exception {
		assertRejected(Map.of("sourceCode", "  "), "Paste the code to test.");
		assertRejected(Map.of("sourceCode", "a".repeat(15_001)),
				"The code is too long. The limit is 15,000 characters.");
		assertRejected(Map.of("sourceCode", "a\0"), "The code contains a character that is not allowed.");
		assertRejected(Map.of("sourceName", ""), "Enter a file name.");
		assertRejected(Map.of("sourceName", "Cart\n.java"), "The file name contains a character that is not allowed.");

		verifyNoInteractions(ai);
		assertThat(usedToday()).isZero();
	}

	/** The interface will show this address as a link, so only GitHub addresses may be saved. */
	@Test
	void invalidLinkOrFrameworkIsRejectedAndNotCounted() throws Exception {
		assertRejected(Map.of("sourceUrl", "javascript:alert(1)"),
				"Only https links to github.com and raw.githubusercontent.com are supported.");
		assertRejected(Map.of("framework", "PYTHON_PYTEST"), "The request contains invalid data.");
		Map<String, Object> withoutFramework = new HashMap<>();
		withoutFramework.put("framework", null);
		assertRejected(withoutFramework, "Choose a framework.");

		verifyNoInteractions(ai);
		assertThat(usedToday()).isZero();
	}

	@Test
	void sixthRequestInAMinuteIsRejected() throws Exception {
		given(ai.generate(any(), any(), any(), any())).willReturn(RESULT);
		for (int i = 0; i < 5; i++) {
			mvc.perform(generate(Map.of())).andExpect(status().isOk());
		}

		mvc.perform(generate(Map.of()))
			.andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.message").value(matchesPattern(".*Try again in \\d+ seconds?\\.")));

		verify(ai, times(5)).generate(any(), any(), any(), any());
	}

	@Test
	void thirtyFirstRequestInADayIsRejectedEvenAfterHistoryIsDeleted() throws Exception {
		given(ai.generate(any(), any(), any(), any())).willReturn(RESULT);
		for (int i = 0; i < 30; i++) {
			generationBucket.reset();
			mvc.perform(generate(Map.of())).andExpect(status().isOk());
		}
		jdbc.sql("DELETE FROM test_runs").update();
		generationBucket.reset();

		mvc.perform(generate(Map.of()))
			.andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.message").value(matchesPattern(".*daily limit of 30.*Try again in .*")));

		verify(ai, times(30)).generate(any(), any(), any(), any());
	}

	@Test
	void requestWithoutCsrfTokenIsRejected() throws Exception {
		mvc.perform(post(GENERATE).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isForbidden());

		verifyNoInteractions(ai);
	}

	private void assertRejected(Map<String, Object> changes, String message) throws Exception {
		generationBucket.reset();
		mvc.perform(generate(changes))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value(message));
	}

	/** A correct request with the given fields replaced. */
	private MockHttpServletRequestBuilder generate(Map<String, Object> changes) throws Exception {
		Map<String, Object> body = new HashMap<>(
				Map.of("sourceCode", "class Cart {}", "sourceName", "Cart.java", "framework", "JAVA_JUNIT5"));
		body.putAll(changes);
		Cookie token = mvc.perform(get(HISTORY)).andReturn().getResponse().getCookie("XSRF-TOKEN");
		assertThat(token).isNotNull();
		return post(GENERATE).contentType(MediaType.APPLICATION_JSON)
			.content(json.writeValueAsString(body))
			.cookie(BROWSER, token)
			.header("X-XSRF-TOKEN", token.getValue());
	}

	private int savedRuns() {
		return jdbc.sql("SELECT count(*) FROM test_runs").query(Integer.class).single();
	}

	private int usedToday() {
		return jdbc.sql("SELECT coalesce(sum(request_count), 0) FROM daily_usage").query(Integer.class).single();
	}

}
