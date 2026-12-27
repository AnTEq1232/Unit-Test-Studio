package com.unittests.studio.ai;

import com.unittests.studio.history.Framework;

/** The only way the application talks to an AI model, so the provider can be replaced in one place. */
public interface AiTestGeneratorClient {

	/**
	 * Returns a complete and validated result.
	 * @throws com.unittests.studio.common.ApiException when the model gives no usable answer
	 */
	AiResultDto generate(String sourceName, String sourceCode, Framework framework);

	/**
	 * Returns the whole test file again, with the described problems removed.
	 * @throws com.unittests.studio.common.ApiException when the model gives no usable answer
	 */
	AiResultDto repair(String sourceName, String sourceCode, String testCode, String problems, Framework framework);

}
