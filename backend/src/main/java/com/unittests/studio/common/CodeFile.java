package com.unittests.studio.common;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A file that the tested code uses. The name is a path relative to the folder of the tested file, such
 * as "../ui/Button.tsx". The runners build a folder from it, so it must not lead anywhere else.
 */
public record CodeFile(
		@NotNull(message = INVALID_NAME) @Size(max = CodeFile.MAX_PATH, message = INVALID_NAME) @Pattern(
				regexp = CodeFile.PATH + "\\.(?i:java|tsx?|jsx?)", message = INVALID_NAME) String name,
		@NotNull(message = "One of the added files is empty.") @Size(max = 15_000,
				message = "One of the added files is too long. The limit is 15,000 characters.") @Pattern(
						regexp = "[^\\x00]*",
						message = "One of the added files contains a character that is not allowed.") String code) {

	/** The number of files that can be added to the tested one. */
	public static final int MAX_FILES = 10;

	public static final int MAX_PATH = 255;

	/** Goes up only at the beginning, and never into the installed libraries. */
	public static final String PATH = "(?:\\.\\./)*+(?:(?!\\.{1,2}/|(?i:node_modules)/)[^/\\\\\\p{Cntrl}]++/)*+[^/\\\\\\p{Cntrl}]+";

	private static final String INVALID_NAME = "One of the added files has a name that is not allowed.";

}
