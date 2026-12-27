package com.unittests.studio.config;

import java.net.http.HttpClient;
import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
public class RestClientConfig {

	private static final Duration TIMEOUT = Duration.ofSeconds(5);

	/** Covers the whole answer. On the free plan even a short one took almost 3 minutes. */
	private static final Duration GEMINI_READ_TIMEOUT = Duration.ofMinutes(5);

	/** Never follows redirects, because a redirect could lead outside GitHub. */
	@Bean
	public RestClient githubRestClient() {
		return RestClient.builder().requestFactory(requestFactory(TIMEOUT)).build();
	}

	/** Never follows redirects, because the request carries the API key and user code. */
	@Bean
	public RestClient geminiRestClient() {
		return RestClient.builder()
			.baseUrl("https://generativelanguage.googleapis.com")
			.requestFactory(requestFactory(GEMINI_READ_TIMEOUT))
			.build();
	}

	private static JdkClientHttpRequestFactory requestFactory(Duration readTimeout) {
		HttpClient httpClient = HttpClient.newBuilder()
			.followRedirects(HttpClient.Redirect.NEVER)
			.connectTimeout(TIMEOUT)
			.build();
		JdkClientHttpRequestFactory requestFactory = new JdkClientHttpRequestFactory(httpClient);
		requestFactory.setReadTimeout(readTimeout);
		return requestFactory;
	}

}
