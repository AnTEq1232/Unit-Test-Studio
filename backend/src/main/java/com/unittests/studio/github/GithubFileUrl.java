package com.unittests.studio.github;

import java.net.URI;
import java.net.URISyntaxException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.unittests.studio.common.ApiException;
import org.springframework.http.HttpStatus;
import org.springframework.web.util.UriUtils;

/**
 * A verified link to one source file. The backend downloads whatever this class accepts, so it is
 * the protection against SSRF: tricking the server into connecting to an address chosen by an
 * attacker, for example inside the local network. The address is built from scratch and always
 * starts with {@link #RAW_ADDRESS}. Only the path comes from the user.
 */
public record GithubFileUrl(URI rawUri, String fileName) {

	private static final String PAGE_HOST = "github.com";

	private static final String RAW_HOST = "raw.githubusercontent.com";

	private static final String RAW_ADDRESS = "https://" + RAW_HOST + "/";

	private static final int HTTPS_PORT = 443;

	private static final List<String> EXTENSIONS = List.of(".java", ".ts", ".tsx", ".js", ".jsx");

	public static GithubFileUrl parse(String url) {
		URI uri = parseGithubAddress(url.strip());
		List<String> rawPath = rawPath(uri);
		if (!rawPath.stream().map(GithubFileUrl::decode).allMatch(GithubFileUrl::isSafe)) {
			throw notAFile();
		}
		String fileName = decode(rawPath.getLast());
		if (EXTENSIONS.stream().noneMatch(fileName.toLowerCase(Locale.ROOT)::endsWith)) {
			throw invalid("Only .java, .ts, .tsx, .js and .jsx files are supported.");
		}
		return new GithubFileUrl(URI.create(RAW_ADDRESS + String.join("/", rawPath)), fileName);
	}

	/**
	 * Returns another file of the same repository, checked like any other link. The path is relative to
	 * the folder of this file, and must not lead out of the repository and branch.
	 */
	GithubFileUrl resolve(String path) {
		// /owner/repository/branch/folders/file
		List<String> parts = new ArrayList<>(List.of(rawUri.getRawPath().substring(1).split("/")));
		parts.removeLast();
		for (String part : path.split("/", -1)) {
			if (!part.equals("..")) {
				parts.add(UriUtils.encodePathSegment(part, StandardCharsets.UTF_8));
			}
			else if (parts.size() > 3) {
				parts.removeLast();
			}
			else {
				throw notAFile();
			}
		}
		return parse(RAW_ADDRESS + String.join("/", parts));
	}

	private static URI parseGithubAddress(String url) {
		URI uri;
		try {
			uri = new URI(url);
		}
		catch (URISyntaxException ex) {
			throw unsupportedAddress();
		}
		boolean githubHost = PAGE_HOST.equalsIgnoreCase(uri.getHost()) || RAW_HOST.equalsIgnoreCase(uri.getHost());
		boolean defaultPort = uri.getPort() == -1 || uri.getPort() == HTTPS_PORT;
		if (!"https".equalsIgnoreCase(uri.getScheme()) || !githubHost || !defaultPort
				|| uri.getRawUserInfo() != null) {
			throw unsupportedAddress();
		}
		return uri;
	}

	/** Returns the still encoded parts of the raw file's path: owner, repository, branch and file path. */
	private static List<String> rawPath(URI uri) {
		// The path starts with a slash, so the first part is always empty
		List<String> parts = List.of(uri.getRawPath().split("/", -1));
		if (PAGE_HOST.equalsIgnoreCase(uri.getHost())) {
			// /owner/repository/blob/branch/file
			if (parts.size() < 6 || !parts.get(3).equals("blob")) {
				throw notAFile();
			}
			List<String> rawPath = new ArrayList<>(parts.subList(1, parts.size()));
			rawPath.remove(2);
			return rawPath;
		}
		// /owner/repository/branch/file
		if (parts.size() < 5) {
			throw notAFile();
		}
		return parts.subList(1, parts.size());
	}

	private static String decode(String part) {
		return UriUtils.decode(part, StandardCharsets.UTF_8);
	}

	/** Rejects parts that could lead to a different file than the one visible in the link. */
	private static boolean isSafe(String part) {
		return !part.isEmpty() && !part.equals(".") && !part.equals("..")
				&& part.chars().noneMatch(c -> c == '/' || c == '\\' || Character.isISOControl(c));
	}

	private static ApiException unsupportedAddress() {
		return invalid("Only https links to github.com and raw.githubusercontent.com are supported.");
	}

	private static ApiException notAFile() {
		return invalid("This is not a link to a file. Open the file on GitHub and copy its address.");
	}

	private static ApiException invalid(String message) {
		return new ApiException(HttpStatus.BAD_REQUEST, message);
	}

}
