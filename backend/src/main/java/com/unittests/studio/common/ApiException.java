package com.unittests.studio.common;

import org.springframework.http.HttpStatus;

/** An expected failure with a specific status. The message must be safe to show to the user. */
public class ApiException extends RuntimeException {

	private final HttpStatus status;

	public ApiException(HttpStatus status, String message) {
		super(message);
		this.status = status;
	}

	public HttpStatus getStatus() {
		return status;
	}

}
