package com.unittests.studio.config;

import java.time.Duration;

import io.github.bucket4j.Bucket;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Limits are shared by the whole application and kept in memory, so a restart resets them. */
@Configuration(proxyBeanMethods = false)
class RateLimitConfig {

	@Bean
	Bucket githubFetchBucket() {
		return Bucket.builder().addLimit(limit -> limit.capacity(20).refillIntervally(20, Duration.ofMinutes(1))).build();
	}

	/** Runs after Spring Security, so requests rejected by CSRF protection do not use up the limit. */
	@Bean
	FilterRegistrationBean<RateLimitFilter> githubFetchRateLimit(
			@Qualifier("githubFetchBucket") Bucket githubFetchBucket,
			@Qualifier("handlerExceptionResolver") HandlerExceptionResolver exceptionResolver) {
		FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(
				new RateLimitFilter(githubFetchBucket, exceptionResolver));
		registration.addUrlPatterns("/api/github/fetch");
		return registration;
	}

}
