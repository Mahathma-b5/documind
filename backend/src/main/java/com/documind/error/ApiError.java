package com.documind.error;

import java.time.Instant;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonInclude;

public record ApiError(
		int status,
		String error,
		String message,
		Instant timestamp,
		String path,
		@JsonInclude(JsonInclude.Include.NON_NULL) Map<String, String> fields) {
}
