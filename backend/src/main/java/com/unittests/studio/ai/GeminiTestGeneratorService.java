package com.unittests.studio.ai;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import com.unittests.studio.common.ApiException;
import com.unittests.studio.common.CodeFile;
import com.unittests.studio.history.Framework;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

/**
 * Generates tests with the Gemini Interactions API. Logs only statuses and error codes, because
 * Gemini's messages could repeat the user's code.
 */
@Service
class GeminiTestGeneratorService implements AiTestGeneratorClient {

	private static final Logger log = LoggerFactory.getLogger(GeminiTestGeneratorService.class);

	/** Includes the tokens the model uses for thinking. */
	private static final int MAX_OUTPUT_TOKENS = 32_768;

	private static final Pattern PRINTABLE_ASCII = Pattern.compile("[\\x21-\\x7E]+");

	/** The shape of {@link Answer}. Gemini enforces it, and {@link #parseAnswer} checks it again. */
	private static final String ANSWER_SCHEMA = """
			{
			  "type": "object",
			  "properties": {
			    "testCode": { "type": "string" },
			    "edgeCases": {
			      "type": "array",
			      "minItems": 1,
			      "items": {
			        "type": "object",
			        "properties": {
			          "title": { "type": "string" },
			          "category": {
			            "type": "string",
			            "enum": ["NULL_CHECK", "BOUNDARY", "EXCEPTION", "HAPPY_PATH"]
			          },
			          "description": { "type": "string" },
			          "testName": { "type": "string" },
			          "failsIf": { "type": "string" }
			        },
			        "required": ["title", "category", "description", "testName", "failsIf"]
			      }
			    }
			  },
			  "required": ["testCode", "edgeCases"]
			}
			""";

	private final RestClient geminiRestClient;

	private final TestPromptBuilder prompts;

	private final JsonMapper json;

	private final String apiKey;

	private final String model;

	private final JsonNode answerSchema;

	GeminiTestGeneratorService(RestClient geminiRestClient, TestPromptBuilder prompts, JsonMapper json,
			@Value("${studio.gemini.api-key}") String apiKey, @Value("${studio.gemini.model}") String model) {
		this.geminiRestClient = geminiRestClient;
		this.prompts = prompts;
		this.json = json;
		this.apiKey = apiKey;
		this.model = model;
		this.answerSchema = json.readTree(ANSWER_SCHEMA);
	}

	@Override
	public AiResultDto generate(String sourceName, String sourceCode, List<CodeFile> otherFiles,
			Framework framework) {
		return ask(prompts.systemInstruction(framework, !otherFiles.isEmpty()),
				input(sourceName, sourceCode, otherFiles));
	}

	@Override
	public AiResultDto repair(String sourceName, String sourceCode, List<CodeFile> otherFiles, String testCode,
			String problems, Framework framework) {
		List<String> input = input(sourceName, sourceCode, otherFiles);
		input.add(testCode);
		input.add(problems);
		return ask(prompts.repairInstruction(framework, !otherFiles.isEmpty()), input);
	}

	private static List<String> input(String sourceName, String sourceCode, List<CodeFile> otherFiles) {
		List<String> input = new ArrayList<>(List.of(sourceName, sourceCode));
		if (!otherFiles.isEmpty()) {
			input.add(otherFiles.stream()
				.map(file -> "File: " + file.name() + "\n\n" + file.code())
				.collect(Collectors.joining("\n\n")));
		}
		return input;
	}

	/** The input is untrusted, so it is always kept apart from the instruction. */
	private AiResultDto ask(String instruction, List<String> input) {
		// Checked here, because the HTTP client would repeat a malformed key in its error message
		if (!PRINTABLE_ASCII.matcher(apiKey).matches()) {
			throw new ApiException(HttpStatus.SERVICE_UNAVAILABLE,
					"The Gemini key is missing or invalid. Set GEMINI_API_KEY in .env and restart the backend.");
		}
		JsonNode interaction = send(requestBody(instruction, input));
		String status = interaction.path("status").asString("");
		if (status.equals("incomplete")) {
			throw badGateway("Gemini's answer was cut off. Try again with shorter code.");
		}
		if (!status.equals("completed")) {
			log.warn("Gemini finished with status {} and error code {}", status,
					interaction.path("errors").path(0).path("code").asString("none"));
			throw badGateway("Gemini did not generate tests for this code. Try again or change the code.");
		}
		Answer answer = parseAnswer(outputText(interaction));
		JsonNode tokens = interaction.path("usage").path("total_tokens");
		return new AiResultDto(answer.testCode(), answer.edgeCases(), interaction.path("model").asString(model),
				tokens.isInt() ? tokens.asInt() : null);
	}

	private Map<String, Object> requestBody(String instruction, List<String> input) {
		return Map.of("model", model,
				// Asks Google not to keep the conversation
				"store", false,
				"system_instruction", instruction,
				"input", input.stream().map(GeminiTestGeneratorService::text).toList(),
				"generation_config", Map.of("max_output_tokens", MAX_OUTPUT_TOKENS),
				"response_format", Map.of("type", "text", "mime_type", "application/json", "schema", answerSchema));
	}

	private static Map<String, String> text(String value) {
		return Map.of("type", "text", "text", value);
	}

	private JsonNode send(Map<String, Object> body) {
		try {
			return geminiRestClient.post()
				.uri("/v1beta/interactions")
				.header("x-goog-api-key", apiKey)
				.contentType(MediaType.APPLICATION_JSON)
				.body(json.writeValueAsBytes(body))
				.exchange((request, response) -> readInteraction(response));
		}
		catch (RestClientException ex) {
			throw badGateway("Could not get an answer from Gemini in time. Check your connection and try again.");
		}
	}

	private JsonNode readInteraction(ClientHttpResponse response) throws IOException {
		int status = response.getStatusCode().value();
		JsonNode content = readJson(response.getBody().readAllBytes());
		if (status == 200) {
			return content;
		}
		String code = content.path("error").path("code").asString("none");
		log.warn("Gemini answered with status {} and error code {}", status, code);
		throw switch (status) {
			case 400, 401, 403, 404 -> badGateway(
					"Gemini rejected the request. Check GEMINI_API_KEY and GEMINI_MODEL in .env and restart the backend.");
			case 429 -> new ApiException(HttpStatus.TOO_MANY_REQUESTS, limitMessage(code, response.getHeaders()));
			default -> badGateway("Gemini is not available right now. Try again in a moment.");
		};
	}

	private JsonNode readJson(byte[] content) {
		try {
			return json.readTree(content);
		}
		catch (JacksonException ex) {
			// An empty object has no status and no error code, so it is handled like any other failure
			return json.createObjectNode();
		}
	}

	private static String limitMessage(String code, HttpHeaders headers) {
		if (code.equals("quota_exceeded")) {
			return "The daily quota of Gemini has been used up. Try again after midnight Pacific time.";
		}
		String seconds = headers.getFirst(HttpHeaders.RETRY_AFTER);
		return "Gemini is limiting requests. Try again "
				+ (seconds != null && seconds.matches("\\d{1,6}") ? "in " + seconds + " seconds." : "later.");
	}

	/** Joins the text of the answer, leaving out other steps such as the model's thoughts. */
	private static String outputText(JsonNode interaction) {
		StringBuilder text = new StringBuilder();
		for (JsonNode step : interaction.path("steps")) {
			if (step.path("type").asString("").equals("model_output")) {
				for (JsonNode part : step.path("content")) {
					text.append(part.path("text").asString(""));
				}
			}
		}
		return text.toString();
	}

	private Answer parseAnswer(String text) {
		Answer answer = null;
		try {
			answer = json.readValue(text, Answer.class);
		}
		catch (JacksonException ex) {
			// Reported below. The exception is dropped, because it may quote the answer.
		}
		if (answer == null || !answer.isValid()) {
			log.warn("Gemini's answer does not match the schema");
			throw badGateway("Gemini returned an unreadable answer. Try again.");
		}
		return answer;
	}

	private static ApiException badGateway(String message) {
		return new ApiException(HttpStatus.BAD_GATEWAY, message);
	}

	private record Answer(String testCode, List<AiResultDto.EdgeCase> edgeCases) {

		boolean isValid() {
			return isText(testCode) && edgeCases != null && !edgeCases.isEmpty()
					&& edgeCases.stream()
						.allMatch(edge -> edge != null && isText(edge.title()) && edge.category() != null
								&& isText(edge.description()) && isText(edge.testName()) && isText(edge.failsIf()));
		}

		/** PostgreSQL cannot store the null character. */
		private static boolean isText(String value) {
			return value != null && !value.isBlank() && value.indexOf('\0') < 0;
		}

	}

}
