package com.unittests.studio.generator;

import com.unittests.studio.browser.BrowserIdentity;
import com.unittests.studio.history.TestRunDetails;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class TestGenerationController {

	private final TestGenerationService generator;

	private final BrowserIdentity browserIdentity;

	TestGenerationController(TestGenerationService generator, BrowserIdentity browserIdentity) {
		this.generator = generator;
		this.browserIdentity = browserIdentity;
	}

	/** Limited per minute by RateLimitFilter and per day by DailyUsageLimit. */
	@PostMapping("/api/tests/generate")
	TestRunDetails generate(@Valid @RequestBody TestGenerationRequest body, HttpServletRequest request,
			HttpServletResponse response) {
		return generator.generate(body, browserIdentity.resolveHash(request, response));
	}

}
