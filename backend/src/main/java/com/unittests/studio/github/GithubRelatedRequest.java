package com.unittests.studio.github;

import java.util.List;

import com.unittests.studio.common.CodeFile;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** Paths of files used by the linked one, relative to its folder. The extension may be missing, as in an import. */
record GithubRelatedRequest(
		@NotBlank(message = "Paste a link to a file on GitHub.") @Size(max = 2_000,
				message = "The link is too long.") String url,
		@NotNull(message = "The request contains invalid data.") @Size(max = CodeFile.MAX_FILES,
				message = "At most 10 files can be added.") List<@NotNull(
						message = "The request contains invalid data.") @Size(max = 240,
								message = "The request contains invalid data.") @Pattern(regexp = CodeFile.PATH,
										message = "The request contains invalid data.") String> paths) {
}
