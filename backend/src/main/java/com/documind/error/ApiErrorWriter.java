package com.documind.error;

import java.io.IOException;
import java.time.Clock;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class ApiErrorWriter {

	private final ObjectMapper objectMapper;
	private final Clock clock;

	public ApiErrorWriter(ObjectMapper objectMapper, Clock clock) {
		this.objectMapper = objectMapper;
		this.clock = clock;
	}

	public void unauthorized(HttpServletRequest request, HttpServletResponse response,
			org.springframework.security.core.AuthenticationException exception) throws IOException {
		write(request, response, HttpStatus.UNAUTHORIZED, "Authentication required");
	}

	public void forbidden(HttpServletRequest request, HttpServletResponse response,
			org.springframework.security.access.AccessDeniedException exception) throws IOException {
		write(request, response, HttpStatus.FORBIDDEN, "You do not have access to this resource");
	}

	public void write(HttpServletRequest request, HttpServletResponse response, HttpStatus status, String message)
			throws IOException {
		response.setStatus(status.value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		objectMapper.writeValue(response.getOutputStream(), body(request, status, message, null));
	}

	public ApiError body(HttpServletRequest request, HttpStatus status, String message,
			java.util.Map<String, String> fields) {
		return new ApiError(status.value(), status.getReasonPhrase(), message, clock.instant(), request.getRequestURI(),
				fields);
	}
}
