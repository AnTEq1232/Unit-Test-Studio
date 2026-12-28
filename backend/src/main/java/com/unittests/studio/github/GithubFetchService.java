package com.unittests.studio.github;

import java.io.IOException;
import java.io.InputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Stream;

import com.unittests.studio.common.ApiException;
import com.unittests.studio.common.CodeFile;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Service;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;

/** Downloads source files from a public GitHub repository. */
@Service
class GithubFetchService {

	private static final int MAX_BYTES = 45_000;

	private static final int MAX_CHARACTERS = 15_000;

	private static final String BYTE_ORDER_MARK = "\uFEFF";

	private static final Pattern EXTENSION = Pattern.compile("(.+)\\.(java|tsx?|jsx?)");

	private static final List<String> SCRIPTS = List.of(".tsx", ".ts", ".jsx", ".js");

	private final RestClient githubRestClient;

	GithubFetchService(RestClient githubRestClient) {
		this.githubRestClient = githubRestClient;
	}

	GithubFile fetch(String url) {
		GithubFileUrl file = GithubFileUrl.parse(url);
		return new GithubFile(file.fileName(), download(file));
	}

	/** Returns those of the files that exist and can be used, in the same order and named by their paths. */
	List<CodeFile> fetchRelated(String url, List<String> paths) {
		GithubFileUrl file = GithubFileUrl.parse(url);
		try (ExecutorService threads = Executors.newVirtualThreadPerTaskExecutor()) {
			List<CompletableFuture<CodeFile>> downloads = paths.stream()
				.distinct()
				.map(path -> CompletableFuture.supplyAsync(() -> findRelated(file, path), threads))
				.toList();
			return downloads.stream().map(CompletableFuture::join).filter(Objects::nonNull).toList();
		}
		catch (CompletionException ex) {
			throw ex.getCause() instanceof ApiException failure ? failure : ex;
		}
	}

	private CodeFile findRelated(GithubFileUrl file, String path) {
		for (String name : possibleNames(path)) {
			try {
				return new CodeFile(name, download(file.resolve(name)));
			}
			catch (ApiException ex) {
				if (ex.getStatus() == HttpStatus.TOO_MANY_REQUESTS || ex.getStatus() == HttpStatus.BAD_GATEWAY) {
					throw ex;
				}
				// Missing, too large or not text
			}
		}
		return null;
	}

	/** An import may leave out the extension, name a folder, or say .js for a TypeScript file. */
	private static List<String> possibleNames(String path) {
		Matcher file = EXTENSION.matcher(path);
		if (file.matches()) {
			return switch (file.group(2)) {
				case "js" -> List.of(path, file.group(1) + ".ts", file.group(1) + ".tsx");
				case "jsx" -> List.of(path, file.group(1) + ".tsx");
				default -> List.of(path);
			};
		}
		return Stream.of(path, path + "/index").flatMap(name -> SCRIPTS.stream().map(name::concat)).toList();
	}

	private String download(GithubFileUrl file) {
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
		return decode(content);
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
