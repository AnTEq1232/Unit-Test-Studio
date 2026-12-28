package com.unittests.studio.history;

import java.util.List;

import com.unittests.studio.common.CodeFile;

/** A finished generation, ready to be saved. The link and the number of tokens may be null. */
public record NewTestRun(String browserIdHash, String sourceName, String sourceUrl, Framework framework,
		String sourceCode, List<CodeFile> otherFiles, String generatedTestCode, String modelUsed, Integer tokensUsed,
		List<NewEdgeCase> edgeCases) {

	public record NewEdgeCase(String title, EdgeCaseCategory category, String description, String testName,
			String failsIf) {
	}

}
