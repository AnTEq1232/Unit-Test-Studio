package com.unittests.studio.history;

import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

/** A whole run as returned by the API. The browser hash is deliberately left out. */
public record TestRunDetails(UUID id, String sourceName, String sourceUrl, Framework framework, String sourceCode,
		String generatedTestCode, String modelUsed, Integer tokensUsed, Instant createdAt,
		List<EdgeCaseDetails> edgeCases) {

	/** The test name and the reason to fail are null in runs saved before they existed. */
	public record EdgeCaseDetails(UUID id, String title, EdgeCaseCategory category, String description, String testName,
			String failsIf) {
	}

	/** Sorted here and not in SQL, so a run looks the same right after saving and when read later. */
	private static final Comparator<EdgeCase> EDGE_CASE_ORDER = Comparator
		.comparing((EdgeCase edge) -> edge.getCategory().name())
		.thenComparing(EdgeCase::getTitle);

	static TestRunDetails from(TestRun run) {
		List<EdgeCaseDetails> edgeCases = run.getEdgeCases()
			.stream()
			.sorted(EDGE_CASE_ORDER)
			.map(edge -> new EdgeCaseDetails(edge.getId(), edge.getTitle(), edge.getCategory(), edge.getDescription(),
					edge.getTestName(), edge.getFailsIf()))
			.toList();
		return new TestRunDetails(run.getId(), run.getSourceName(), run.getSourceUrl(), run.getFramework(),
				run.getSourceCode(), run.getGeneratedTestCode(), run.getModelUsed(), run.getTokensUsed(),
				run.getCreatedAt(), edgeCases);
	}

}
