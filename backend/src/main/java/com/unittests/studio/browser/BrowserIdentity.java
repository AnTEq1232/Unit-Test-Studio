package com.unittests.studio.browser;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.security.SecureRandom;
import java.time.Duration;
import java.util.Base64;
import java.util.HexFormat;
import java.util.regex.Pattern;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;
import org.springframework.web.util.WebUtils;

/**
 * Recognises a browser by a random identifier kept in a cookie. The identifier works like a
 * password to the history, so only its hash leaves this class.
 */
@Component
public class BrowserIdentity {

	private static final String COOKIE_NAME = "browser_id";

	private static final int ID_BYTES = 32;

	/** 32 bytes written as Base64 URL without padding. */
	private static final Pattern VALID_ID = Pattern.compile("[A-Za-z0-9_-]{43}");

	/** Renewed on every request, so the cookie always outlives the runs, which are kept for 30 days. */
	private static final Duration COOKIE_LIFETIME = Duration.ofDays(30);

	private final SecureRandom random = new SecureRandom();

	private final boolean secureCookie;

	BrowserIdentity(@Value("${studio.browser-cookie.secure}") boolean secureCookie) {
		this.secureCookie = secureCookie;
	}

	/** Returns the hash identifying the calling browser, assigning a new identifier when needed. */
	public String resolveHash(HttpServletRequest request, HttpServletResponse response) {
		Cookie cookie = WebUtils.getCookie(request, COOKIE_NAME);
		String id = cookie != null && VALID_ID.matcher(cookie.getValue()).matches() ? cookie.getValue() : newId();
		response.addHeader(HttpHeaders.SET_COOKIE, ResponseCookie.from(COOKIE_NAME, id)
			.httpOnly(true)
			.secure(secureCookie)
			.sameSite("Strict")
			.path("/api")
			.maxAge(COOKIE_LIFETIME)
			.build()
			.toString());
		return sha256(id);
	}

	private String newId() {
		byte[] bytes = new byte[ID_BYTES];
		random.nextBytes(bytes);
		return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
	}

	private static String sha256(String value) {
		try {
			byte[] hash = MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8));
			return HexFormat.of().formatHex(hash);
		}
		catch (NoSuchAlgorithmException ex) {
			throw new IllegalStateException("SHA-256 is required on every Java platform", ex);
		}
	}

}
