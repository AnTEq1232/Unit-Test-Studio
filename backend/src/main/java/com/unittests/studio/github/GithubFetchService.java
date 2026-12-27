package com.unittests.studio.github;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;

import com.unittests.studio.common.ApiException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/** Downloads one source file from a public GitHub repository. */
@Service
class GithubFetchService {

	private static final int MAX_BYTES = 45_000;

	private static final int MAX_CHARACTERS = 15_000;

	private static final String BYTE_ORDER_MARK = "\uFEFF";

	private final RestClient githubRestClient;

	GithubFetchService(RestClient githubRestClient) {
		this.githubRestClient = githubRestClient;
	}

	GithubFile fetch(String url) {
		GithubFileUrl file = GithubFileUrl.parse(url);
		byte[] content;
		try {
			content = githubRestClient.get()
				.uri(file.rawUri())
				.exchange((request, response) -> readContent(response));
		}
		catch (ResourceAccessException ex) {
			throw new ApiException(HttpStatus.BAD_GATEWAY,
					"Could not download the file from GitHub. Check your connection and try again.");
		}
		return new GithubFile(file.fileName(), decode(content));
	}

	private static byte[] readContent(ClientHttpResponse response) throws IOException {
		int status = response.getStatusCode().value();
		if (status == 200) {
			return readLimited(response.getBody());
		}
		throw switch (status) {
			case 404 -> new ApiException(HttpStatus.NOT_FOUND,
					"The file was not found. Check the link and make sure the repository is public.");
			case 429 -> new ApiException(HttpStatus.TOO_MANY_REQUESTS,
					"GitHub is limiting downloads. Try again " + retryTime(response.getHeaders()) + ".");
			// Includes redirects, which are never followed
			default -> new ApiException(HttpStatus.BAD_GATEWAY,
					"GitHub did not return the file. Try again in a moment.");
		};
	}

	/** Reads one byte more than allowed: enough to know the file is too large without downloading it all. */
	private static byte[] readLimited(InputStream body) throws IOException {
		byte[] content = body.readNBytes(MAX_BYTES + 1);
		if (content.length > MAX_BYTES) {
			// Closing the response alone would first download the rest of the file
			body.close();
			throw tooLarge("45,000 bytes");
		}
		return content;
	}

	/** Fails on invalid bytes instead of silently replacing them, which would change the code. */
	private static String decode(byte[] content) {
		String code;
		try {
			code = StandardCharsets.UTF_8.newDecoder().decode(ByteBuffer.wrap(content)).toString();
		}
		catch (CharacterCodingException ex) {
			throw notText();
		}
		if (code.startsWith(BYTE_ORDER_MARK)) {
			code = code.substring(1);
		}
		if (code.indexOf('\0') >= 0) {
			throw notText();
		}
		if (code.length() > MAX_CHARACTERS) {
			throw tooLarge("15,000 characters");
		}
		return code;
	}

	private static String retryTime(HttpHeaders headers) {
		String seconds = headers.getFirst(HttpHeaders.RETRY_AFTER);
		return seconds != null && seconds.matches("\\d{1,6}") ? "in " + seconds + " seconds" : "later";
	}

	private static ApiException tooLarge(String limit) {
		return new ApiException(HttpStatus.CONTENT_TOO_LARGE,
				"The file is too large. The limit is " + limit + ".");
	}

	private static ApiException notText() {
		return new ApiException(HttpStatus.UNPROCESSABLE_CONTENT, "The file is not plain text in UTF-8.");
	}

}
