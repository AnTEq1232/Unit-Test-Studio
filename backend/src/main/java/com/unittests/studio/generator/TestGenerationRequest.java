package com.unittests.studio.generator;

import com.unittests.studio.history.Framework;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/** The link is optional and is checked by TestGenerationService. PostgreSQL cannot store the null character. */
record TestGenerationRequest(
		@NotBlank(message = "Paste the code to test.") @Size(max = 15_000,
				message = "The code is too long. The limit is 15,000 characters.") @Pattern(regexp = "[^\\x00]*",
						message = "The code contains a character that is not allowed.") String sourceCode,
		@NotBlank(message = "Enter a file name.") @Size(max = 255,
				message = "The file name is too long.") @Pattern(regexp = "\\P{Cntrl}*",
						message = "The file name contains a character that is not allowed.") String sourceName,
		@Size(max = 2_000, message = "The link is too long.") String sourceUrl,
		@NotNull(message = "Choose a framework.") Framework framework) {
}
