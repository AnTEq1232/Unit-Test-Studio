package com.unittests.studio.common;

/** Reported to the user as 404. The message must be safe to show. */
public class NotFoundException extends RuntimeException {

	public NotFoundException(String message) {
		super(message);
	}

}
