package com.unittests.studio.history;

import java.util.List;

/** A finished generation, ready to be saved. The link and the number of tokens may be null. */
public record NewTestRun(String browserIdHash, String sourceName, String sourceUrl, Framework framework,
		String sourceCode, String generatedTestCode, String modelUsed, Integer tokensUsed,
		List<NewEdgeCase> edgeCases) {

	public record NewEdgeCase(String title, EdgeCaseCategory category, String description, String testName,
			String failsIf) {
	}

}
