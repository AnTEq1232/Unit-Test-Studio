package com.unittests.studio.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.web.firewall.RequestRejectedException;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/** Turns every exception into an {@link ApiError}, without stack traces or SQL details. */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(NotFoundException.class)
	ResponseEntity<Object> handleNotFound(NotFoundException ex) {
		return error(HttpStatus.NOT_FOUND, new HttpHeaders(), ex.getMessage());
	}

	@ExceptionHandler(ApiException.class)
	ResponseEntity<Object> handleExpectedFailure(ApiException ex) {
		return error(ex.getStatus(), new HttpHeaders(), ex.getMessage());
	}

	/** Without logins, the only reason for a denied request is a missing or invalid CSRF token. */
	@ExceptionHandler(AccessDeniedException.class)
	ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex) {
		return error(HttpStatus.FORBIDDEN, new HttpHeaders(),
				"The request was rejected for security reasons. Refresh the page and try again.");
	}

	@ExceptionHandler(RequestRejectedException.class)
	ResponseEntity<Object> handleRejectedAddress(RequestRejectedException ex) {
		return error(HttpStatus.BAD_REQUEST, new HttpHeaders(), messageFor(400));
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<Object> handleUnexpected(Exception ex) {
		log.error("Unexpected error", ex);
		return error(HttpStatus.INTERNAL_SERVER_ERROR, new HttpHeaders(), messageFor(500));
	}

	/** Shows the message written next to the validation rule, such as @NotBlank(message = "..."). */
	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		String message = ex.getFieldErrors()
			.stream()
			.map(FieldError::getDefaultMessage)
			.findFirst()
			.orElseGet(() -> messageFor(status.value()));
		return error(status, headers, message);
	}

	/** All errors detected by Spring MVC itself end up here. */
	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode status, WebRequest request) {
		if (status.is5xxServerError()) {
			log.error("Request failed with status {}", status.value(), ex);
		}
		return error(status, headers, messageFor(status.value()));
	}

	private static ResponseEntity<Object> error(HttpStatusCode status, HttpHeaders headers, String message) {
		return ResponseEntity.status(status)
			.headers(headers)
			.contentType(MediaType.APPLICATION_JSON)
			.body(new ApiError(status.value(), message));
	}

	private static String messageFor(int status) {
		return switch (status) {
			case 400 -> "The request contains invalid data.";
			case 404 -> "This address does not exist.";
			case 405 -> "This operation is not supported at this address.";
			case 415 -> "This data format is not supported.";
			default -> status < 500 ? "The request could not be processed."
					: "An unexpected error occurred. Try again in a moment.";
		};
	}

}
