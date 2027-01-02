package com.unittests.studio.config;

import java.time.Clock;
import java.time.Duration;

import io.github.bucket4j.Bucket;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** These limits are shared by the whole application and kept in memory, so a restart resets them. */
@Configuration(proxyBeanMethods = false)
class RateLimitConfig {

	@Bean
	Bucket githubFetchBucket() {
		return perMinute(20);
	}

	@Bean
	Bucket githubRelatedBucket() {
		return perMinute(20);
	}

	/** 0 turns the limit off: nobody can send that many requests in a minute. */
	@Bean
	Bucket generationBucket(@Value("${studio.generation.per-minute}") int limit) {
		return perMinute(limit == 0 ? Integer.MAX_VALUE : limit);
	}

	/** Used by the daily limit. */
	@Bean
	Clock clock() {
		return Clock.systemUTC();
	}

	/** Runs after Spring Security, so requests rejected by CSRF protection do not use up the limit. */
	@Bean
	FilterRegistrationBean<RateLimitFilter> githubFetchRateLimit(
			@Qualifier("githubFetchBucket") Bucket githubFetchBucket,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
		return limited("/api/github/fetch", githubFetchBucket, exceptionResolver);
	}

	@Bean
	FilterRegistrationBean<RateLimitFilter> githubRelatedRateLimit(
			@Qualifier("githubRelatedBucket") Bucket githubRelatedBucket,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
		return limited("/api/github/related", githubRelatedBucket, exceptionResolver);
	}

	@Bean
	FilterRegistrationBean<RateLimitFilter> generationRateLimit(@Qualifier("generationBucket") Bucket generationBucket,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
		return limited("/api/tests/generate", generationBucket, exceptionResolver);
	}

	private static Bucket perMinute(int requests) {
		return Bucket.builder()
			.addLimit(limit -> limit.capacity(requests).refillIntervally(requests, Duration.ofMinutes(1)))
			.build();
	}

	private static FilterRegistrationBean<RateLimitFilter> limited(String address, Bucket bucket,
			HandlerExceptionResolver exceptionResolver) {
		FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(
				new RateLimitFilter(bucket, exceptionResolver));
		registration.addUrlPatterns(address);
		return registration;
	}

}
