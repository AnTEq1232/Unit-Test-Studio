package com.unittests.studio.generator;

import java.util.List;

import com.unittests.studio.ai.AiResultDto;
import com.unittests.studio.ai.AiTestGeneratorClient;
import com.unittests.studio.github.GithubFileUrl;
import com.unittests.studio.history.HistoryService;
import com.unittests.studio.history.NewTestRun;
import com.unittests.studio.history.TestRunDetails;
import org.springframework.stereotype.Service;

/**
 * Generates tests and saves them in the history. Deliberately not transactional: the model may
 * answer for minutes, and a transaction would hold a database connection all that time.
 */
@Service
class TestGenerationService {

	private final DailyUsageLimit dailyLimit;

	private final AiTestGeneratorClient ai;

	private final HistoryService history;

	TestGenerationService(DailyUsageLimit dailyLimit, AiTestGeneratorClient ai, HistoryService history) {
		this.dailyLimit = dailyLimit;
		this.ai = ai;
		this.history = history;
	}

	TestRunDetails generate(TestGenerationRequest request, String browserIdHash) {
		String sourceUrl = checkedUrl(request.sourceUrl());
		dailyLimit.use();
		AiResultDto result = ai.generate(request.sourceName(), request.sourceCode(), request.framework());
		List<NewTestRun.NewEdgeCase> edgeCases = result.edgeCases()
			.stream()
			.map(edge -> new NewTestRun.NewEdgeCase(edge.title(), edge.category(), edge.description(),
					edge.testName(), edge.failsIf()))
			.toList();
		return history.save(new NewTestRun(browserIdHash, request.sourceName(), sourceUrl, request.framework(),
				request.sourceCode(), result.testCode(), result.modelUsed(), result.tokensUsed(), edgeCases));
	}

	/** Pasted code has no link. Any other value must be a link the application could have fetched. */
	private static String checkedUrl(String url) {
		if (url == null || url.isBlank()) {
			return null;
		}
		GithubFileUrl.parse(url);
		return url.strip();
	}

}
