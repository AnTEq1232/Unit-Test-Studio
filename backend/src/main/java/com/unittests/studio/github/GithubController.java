package com.unittests.studio.github;

import java.util.List;

import com.unittests.studio.common.CodeFile;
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

	/** Files that do not exist are left out. Limited separately, because a file may need a few such requests. */
	@PostMapping("/api/github/related")
	List<CodeFile> fetchRelated(@Valid @RequestBody GithubRelatedRequest request) {
		return github.fetchRelated(request.url(), request.paths());
	}

}
