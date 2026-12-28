package com.unittests.studio.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import com.unittests.studio.TestcontainersConfiguration;
import com.unittests.studio.common.ApiException;
import com.unittests.studio.common.CodeFile;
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
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

/**
 * Exercises the endpoint over HTTP with the real security and limit filters. The limit is shared by
 * the whole application, so every test starts with a fresh one.
 */
@Import(TestcontainersConfiguration.class)
@SpringBootTest
@AutoConfigureMockMvc
class GithubApiTests {

	private static final String LINK = "https://github.com/owner/repo/blob/main/Cart.java";

	private static final String BODY = "{\"url\": \"" + LINK + "\"}";

	@Autowired
	private MockMvc mvc;

	@MockitoBean
	private GithubFetchService service;

	@Autowired
	private Bucket githubFetchBucket;

	@Autowired
	private Bucket githubRelatedBucket;

	@BeforeEach
	void startWithFullLimit() {
		githubFetchBucket.reset();
		githubRelatedBucket.reset();
	}

	@Test
	void returnsFetchedFile() throws Exception {
		given(service.fetch(LINK)).willReturn(new GithubFile("Cart.java", "class Cart {}"));

		mvc.perform(fetch(BODY))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.sourceName").value("Cart.java"))
			.andExpect(jsonPath("$.sourceCode").value("class Cart {}"));
	}

	@Test
	void failureKeepsItsStatusAndMessage() throws Exception {
		given(service.fetch(anyString())).willThrow(new ApiException(HttpStatus.CONTENT_TOO_LARGE, "Too large."));

		mvc.perform(fetch(BODY))
			.andExpect(status().isContentTooLarge())
			.andExpect(jsonPath("$.status").value(413))
			.andExpect(jsonPath("$.message").value("Too large."));
	}

	@Test
	void missingOrOverlongLinkSaysWhatIsWrong() throws Exception {
		for (String body : new String[] { "{}", "{\"url\": \"  \"}" }) {
			mvc.perform(fetch(body))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Paste a link to a file on GitHub."));
		}
		mvc.perform(fetch("{\"url\": \"" + "a".repeat(2_001) + "\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("The link is too long."));

		verifyNoInteractions(service);
	}

	@Test
	void twentyFirstRequestInAMinuteIsRejected() throws Exception {
		given(service.fetch(LINK)).willReturn(new GithubFile("Cart.java", "class Cart {}"));
		for (int i = 0; i < 20; i++) {
			mvc.perform(fetch(BODY)).andExpect(status().isOk());
		}

		mvc.perform(fetch(BODY))
			.andExpect(status().isTooManyRequests())
			.andExpect(jsonPath("$.status").value(429))
			.andExpect(jsonPath("$.message").value(matchesPattern(".*Try again in \\d+ seconds?\\.")));

		verify(service, times(20)).fetch(LINK);
		mvc.perform(get("/api/tests/history")).andExpect(status().isOk());
	}

	@Test
	void returnsRelatedFiles() throws Exception {
		given(service.fetchRelated(LINK, List.of("ui/Button", "../Price")))
			.willReturn(List.of(new CodeFile("ui/Button.tsx", "button")));

		mvc.perform(related("[\"ui/Button\", \"../Price\"]"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$[0].name").value("ui/Button.tsx"))
			.andExpect(jsonPath("$[0].code").value("button"));
	}

	@Test
	void relatedFilesHaveTheirOwnLimitAndCheckedPaths() throws Exception {
		for (String paths : new String[] { "null", "[null]", "[\"\"]", "[\"/a\"]", "[\"a/../b\"]", "[\"node_modules/a\"]",
				"[" + "\"a\",".repeat(10) + "\"a\"]" }) {
			mvc.perform(related(paths)).andExpect(status().isBadRequest());
		}
		verifyNoInteractions(service);
		for (int i = 0; i < 13; i++) {
			mvc.perform(related("[]")).andExpect(status().isOk());
		}

		mvc.perform(related("[]")).andExpect(status().isTooManyRequests());
	}

	private MockHttpServletRequestBuilder related(String paths) throws Exception {
		return send("/api/github/related", "{\"url\": \"" + LINK + "\", \"paths\": " + paths + "}");
	}

	/** Otherwise any website open in the browser could use up the limit. */
	@Test
	void requestsWithoutCsrfTokenAreRejectedAndDoNotUseTheLimit() throws Exception {
		given(service.fetch(LINK)).willReturn(new GithubFile("Cart.java", "class Cart {}"));
		for (int i = 0; i < 21; i++) {
			mvc.perform(post("/api/github/fetch").contentType(MediaType.APPLICATION_JSON).content(BODY))
				.andExpect(status().isForbidden());
		}

		mvc.perform(fetch(BODY)).andExpect(status().isOk());
	}

	private MockHttpServletRequestBuilder fetch(String body) throws Exception {
		return send("/api/github/fetch", body);
	}

	private MockHttpServletRequestBuilder send(String address, String body) throws Exception {
		Cookie token = mvc.perform(get("/api/tests/history")).andReturn().getResponse().getCookie("XSRF-TOKEN");
		assertThat(token).isNotNull();
		return post(address).contentType(MediaType.APPLICATION_JSON)
			.content(body)
			.cookie(token)
			.header("X-XSRF-TOKEN", token.getValue());
	}

}
