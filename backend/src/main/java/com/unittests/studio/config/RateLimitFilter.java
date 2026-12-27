package com.unittests.studio.config;

import java.io.IOException;
import java.util.concurrent.TimeUnit;

import com.unittests.studio.common.ApiException;
import io.github.bucket4j.Bucket;
import io.github.bucket4j.ConsumptionProbe;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpStatus;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.servlet.HandlerExceptionResolver;

/** Lets a request through only when the bucket still has a token, and otherwise answers with 429. */
class RateLimitFilter extends OncePerRequestFilter {

	private final Bucket bucket;

	private final HandlerExceptionResolver exceptionResolver;

	RateLimitFilter(Bucket bucket, HandlerExceptionResolver exceptionResolver) {
		this.bucket = bucket;
		this.exceptionResolver = exceptionResolver;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		ConsumptionProbe probe = bucket.tryConsumeAndReturnRemaining(1);
		if (probe.isConsumed()) {
			chain.doFilter(request, response);
			return;
		}
		// Rounded up, so that trying again after this time works
		long seconds = TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()) + 1;
		exceptionResolver.resolveException(request, response, null, new ApiException(HttpStatus.TOO_MANY_REQUESTS,
				"Too many requests. Try again in " + seconds + (seconds == 1 ? " second." : " seconds.")));
	}

}
