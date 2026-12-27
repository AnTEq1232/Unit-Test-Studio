package com.unittests.studio.github;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

record GithubFetchRequest(@NotBlank(message = "Paste a link to a file on GitHub.") @Size(max = 2_000,
		message = "The link is too long.") String url) {
}
