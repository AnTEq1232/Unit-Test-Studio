package com.unittests.runner;

import java.util.List;

/**
 * What the backend sends, without the name of the tested file, which Java does not need here. The
 * code is untrusted: it comes from a user and from the model.
 */
record RunRequest(String sourceCode, List<OtherFile> otherFiles, String testCode) {

	RunRequest {
		otherFiles = otherFiles == null ? List.of() : List.copyOf(otherFiles);
	}

	/** A file used by the tested one. The name may be a path. */
	record OtherFile(String name, String code) {
	}

}
