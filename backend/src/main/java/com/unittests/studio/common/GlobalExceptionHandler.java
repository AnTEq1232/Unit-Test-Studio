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

	/** Without logins, the only reason for a denied request is a missing or invalid CSRF token. */
	@ExceptionHandler(AccessDeniedException.class)
	ResponseEntity<Object> handleAccessDenied(AccessDeniedException ex) {
		return error(HttpStatus.FORBIDDEN, new HttpHeaders(),
				"Żądanie odrzucone ze względów bezpieczeństwa. Odśwież stronę i spróbuj ponownie.");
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
			case 400 -> "Nieprawidłowe dane w żądaniu.";
			case 404 -> "Nie znaleziono takiego adresu.";
			case 405 -> "Ta operacja nie jest obsługiwana pod tym adresem.";
			case 415 -> "Nieobsługiwany format danych.";
			default -> status < 500 ? "Nie udało się przetworzyć żądania."
					: "Wystąpił nieoczekiwany błąd. Spróbuj ponownie za chwilę.";
		};
	}

}
