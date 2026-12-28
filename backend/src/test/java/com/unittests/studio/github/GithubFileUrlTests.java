package com.unittests.studio.github;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;

import com.unittests.studio.common.ApiException;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.http.HttpStatus;

/** The SSRF rules: only links to source files on the two GitHub hosts may get through. */
class GithubFileUrlTests {

	private static final String RAW = "https://raw.githubusercontent.com/";

	@ParameterizedTest
	@CsvSource({
			// A page on github.com becomes the address of the raw file
			"https://github.com/owner/repo/blob/main/src/Cart.java, owner/repo/main/src/Cart.java, Cart.java",
			"https://github.com/owner/repo/blob/feature/new-cart/Cart.ts, owner/repo/feature/new-cart/Cart.ts, Cart.ts",
			"https://github.com/owner/repo/blob/main/Cart.tsx?plain=1#L10-L20, owner/repo/main/Cart.tsx, Cart.tsx",
			"https://raw.githubusercontent.com/owner/repo/main/Cart.js, owner/repo/main/Cart.js, Cart.js",
			"https://raw.githubusercontent.com/owner/repo/refs/heads/main/a/Cart.jsx, owner/repo/refs/heads/main/a/Cart.jsx, Cart.jsx",
			"https://github.com/owner/blob/blob/main/Cart.java, owner/blob/main/Cart.java, Cart.java",
			"https://github.com:443/owner/repo/blob/main/Cart.java, owner/repo/main/Cart.java, Cart.java",
			"HTTPS://GitHub.com/owner/repo/blob/main/Cart.java, owner/repo/main/Cart.java, Cart.java",
			"'  https://github.com/owner/repo/blob/main/Cart.java ', owner/repo/main/Cart.java, Cart.java",
			"https://github.com/owner/repo/blob/main/My%20Cart.java, owner/repo/main/My%20Cart.java, My Cart.java" })
	void acceptsLinksToSourceFiles(String url, String rawPath, String fileName) {
		GithubFileUrl result = GithubFileUrl.parse(url);

		assertThat(result.rawUri()).hasToString(RAW + rawPath);
		assertThat(result.fileName()).isEqualTo(fileName);
	}

	@ParameterizedTest
	@ValueSource(strings = {
			// Not https, or no usable address at all
			"http://github.com/owner/repo/blob/main/Cart.java", "file:///etc/Cart.java",
			"ftp://github.com/owner/repo/blob/main/Cart.java", "//github.com/owner/repo/blob/main/Cart.java",
			"github.com/owner/repo/blob/main/Cart.java", "not a link", "https:///Cart.java", "https:Cart.java",
			// Other hosts, including ones that only look like GitHub
			"https://localhost/owner/repo/blob/main/Cart.java", "https://127.0.0.1/owner/repo/main/Cart.java",
			"https://169.254.169.254/owner/repo/main/Cart.java", "https://[::1]/owner/repo/main/Cart.java",
			"https://github.com.evil.example/owner/repo/blob/main/Cart.java",
			"https://evilgithub.com/owner/repo/blob/main/Cart.java",
			"https://api.github.com/owner/repo/blob/main/Cart.java",
			"https://gist.github.com/owner/repo/blob/main/Cart.java",
			"https://github.com./owner/repo/blob/main/Cart.java",
			"https://evil.example\\@github.com/owner/repo/blob/main/Cart.java",
			"https://evil.example#@github.com/owner/repo/blob/main/Cart.java",
			// Credentials and ports
			"https://github.com@evil.example/owner/repo/blob/main/Cart.java",
			"https://user:password@github.com/owner/repo/blob/main/Cart.java",
			"https://@github.com/owner/repo/blob/main/Cart.java",
			"https://github.com:8443/owner/repo/blob/main/Cart.java",
			"https://raw.githubusercontent.com:80/owner/repo/main/Cart.java" })
	void rejectsAddressesOutsideGithub(String url) {
		assertRejected(url, "Only https links to github.com and raw.githubusercontent.com are supported.");
	}

	@ParameterizedTest
	@ValueSource(strings = {
			// Pages that are not a single file
			"https://github.com", "https://github.com/owner/repo", "https://github.com/owner/repo/tree/main/Cart.java",
			"https://github.com/owner/repo/raw/main/Cart.java", "https://github.com/owner/repo/blob/Cart.java",
			"https://raw.githubusercontent.com/owner/repo/Cart.java",
			// Paths that try to leave the repository
			"https://github.com/owner/repo/blob/main/../../../other/Cart.java",
			"https://github.com/owner/repo/blob/main/%2e%2e/Cart.java",
			"https://github.com/owner/repo/blob/main/..%2F..%2FCart.java",
			"https://github.com/owner/repo/blob/main/a%5CCart.java",
			"https://github.com/owner/repo/blob/main/a%00Cart.java",
			"https://github.com/owner/repo/blob/main//Cart.java", "https://github.com//repo/blob/main/Cart.java" })
	void rejectsLinksThatAreNotOneFile(String url) {
		assertRejected(url, "This is not a link to a file. Open the file on GitHub and copy its address.");
	}

	@ParameterizedTest
	@ValueSource(strings = { "README.md", "Cart.java/", "Cart.java.exe", "Cart", "Cartjava", "Cart.py",
			"Cart.py?name=Cart.java", "Cart.py#Cart.java" })
	void rejectsOtherFileTypes(String file) {
		assertThatExceptionOfType(ApiException.class)
			.isThrownBy(() -> GithubFileUrl.parse("https://github.com/owner/repo/blob/main/" + file))
			.satisfies(ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

	@ParameterizedTest
	@CsvSource({ "Vat.java, owner/repo/main/src/shop/Vat.java", "tax/Vat.java, owner/repo/main/src/shop/tax/Vat.java",
			"../../Vat.java, owner/repo/main/Vat.java", "a%2e%2eb.java, owner/repo/main/src/shop/a%252e%252eb.java",
			"a?b#c.java, owner/repo/main/src/shop/a%3Fb%23c.java", "@evil.com/a.java, owner/repo/main/src/shop/@evil.com/a.java" })
	void findsNeighbouringFiles(String path, String address) {
		assertThat(GithubFileUrl.parse("https://github.com/owner/repo/blob/main/src/shop/Cart.java").resolve(path).rawUri())
			.hasToString("https://raw.githubusercontent.com/" + address);
	}

	@ParameterizedTest
	@ValueSource(strings = { "../Vat.java", "../../../other/repo/Vat.java", "", "/Vat.java", "./Vat.java", "a\\b.java", "Vat.py" })
	void neighbouringFilesMustStayInTheRepository(String path) {
		GithubFileUrl file = GithubFileUrl.parse("https://github.com/owner/repo/blob/main/Cart.java");

		assertThatExceptionOfType(ApiException.class).isThrownBy(() -> file.resolve(path));
	}

	private static void assertRejected(String url, String message) {
		assertThatExceptionOfType(ApiException.class).isThrownBy(() -> GithubFileUrl.parse(url))
			.withMessage(message)
			.satisfies(ex -> assertThat(ex.getStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
	}

}
