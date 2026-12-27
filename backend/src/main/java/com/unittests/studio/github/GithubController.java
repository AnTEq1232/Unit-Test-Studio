package com.unittests.studio.github;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

@RestController
class GithubController {

	private final GithubFetchService github;

	GithubController(GithubFetchService github) {
		this.github = github;
	}

	/** Limited to 20 requests per minute by RateLimitFilter. */
	@PostMapping("/api/github/fetch")
	GithubFile fetch(@Valid @RequestBody GithubFetchRequest request) {
		return github.fetch(request.url());
	}

}
