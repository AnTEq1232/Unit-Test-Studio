package com.unittests.studio.generator;

import java.util.List;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Stream;

import com.unittests.studio.common.CodeFile;
import com.unittests.studio.history.Framework;
import jakarta.validation.Valid;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * The link and the other files are optional. The link is checked by TestGenerationService. PostgreSQL
 * cannot store the null character.
 */
record TestGenerationRequest(
		@NotBlank(message = "Paste the code to test.") @Size(max = 15_000,
				message = "The code is too long. The limit is 15,000 characters.") @Pattern(regexp = "[^\\x00]*",
						message = "The code contains a character that is not allowed.") String sourceCode,
		@NotBlank(message = "Enter a file name.") @Size(max = 255,
				message = "The file name is too long.") @Pattern(regexp = "\\P{Cntrl}*",
						message = "The file name contains a character that is not allowed.") String sourceName,
		@Size(max = 2_000, message = "The link is too long.") String sourceUrl,
		@NotNull(message = "Choose a framework.") Framework framework,
		@Size(max = CodeFile.MAX_FILES, message = "At most 10 files can be added.") List<@Valid @NotNull(
				message = "The request contains invalid data.") CodeFile> otherFiles) {

	private static final int MAX_CHARACTERS = 60_000;

	TestGenerationRequest {
		otherFiles = otherFiles == null ? List.of() : otherFiles;
	}

	@AssertTrue(message = "The files are too long. The limit for all of them is 60,000 characters.")
	boolean isWithinLimit() {
		return texts(sourceCode, CodeFile::code).mapToLong(String::length).sum() <= MAX_CHARACTERS;
	}

	@AssertTrue(message = "Two of the files have the same name.")
	boolean isEveryNameDifferent() {
		List<String> names = texts(sourceName, CodeFile::name).toList();
		return names.stream().distinct().count() == names.size();
	}

	/** Missing values have their own rules. */
	private Stream<String> texts(String own, Function<CodeFile, String> text) {
		return Stream.concat(Stream.ofNullable(own), otherFiles.stream().filter(Objects::nonNull).map(text)).filter(Objects::nonNull);
	}

}
