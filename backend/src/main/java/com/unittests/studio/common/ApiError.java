package com.unittests.studio.common;

/** The only error format returned by the API. The message is shown to the user as is. */
public record ApiError(int status, String message) {
}
