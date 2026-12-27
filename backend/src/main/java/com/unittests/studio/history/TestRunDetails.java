package com.unittests.studio.history;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/** A whole run as returned by the API. The browser hash is deliberately left out. */
record TestRunDetails(UUID id, String sourceName, String sourceUrl, Framework framework, String sourceCode,
		String generatedTestCode, String modelUsed, Integer tokensUsed, Instant createdAt,
		List<EdgeCaseDetails> edgeCases) {

	record EdgeCaseDetails(UUID id, String title, EdgeCaseCategory category, String description) {
	}

	static TestRunDetails from(TestRun run) {
		List<EdgeCaseDetails> edgeCases = run.getEdgeCases()
			.stream()
			.map(edge -> new EdgeCaseDetails(edge.getId(), edge.getTitle(), edge.getCategory(), edge.getDescription()))
			.toList();
		return new TestRunDetails(run.getId(), run.getSourceName(), run.getSourceUrl(), run.getFramework(),
				run.getSourceCode(), run.getGeneratedTestCode(), run.getModelUsed(), run.getTokensUsed(),
				run.getCreatedAt(), edgeCases);
	}

}
