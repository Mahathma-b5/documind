package com.documind.error;

import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.method.annotation.MethodArgumentTypeMismatchException;
import org.springframework.web.multipart.MaxUploadSizeExceededException;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import com.documind.chat.ConversationNotFoundException;
import com.documind.document.DocumentNotFoundException;
import com.documind.document.DocumentReadException;
import com.documind.document.UnsupportedDocumentException;

import jakarta.servlet.http.HttpServletRequest;

@RestControllerAdvice
public class GlobalExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	private final ApiErrorWriter errors;

	public GlobalExceptionHandler(ApiErrorWriter errors) {
		this.errors = errors;
	}

	@ExceptionHandler(MethodArgumentNotValidException.class)
	ResponseEntity<ApiError> validation(MethodArgumentNotValidException exception, HttpServletRequest request) {
		Map<String, String> fields = new LinkedHashMap<>();
		exception.getBindingResult().getFieldErrors().forEach(field -> fields.putIfAbsent(field.getField(),
				field.getDefaultMessage() == null ? "Invalid value" : field.getDefaultMessage()));
		return response(request, HttpStatus.BAD_REQUEST, "Validation failed", fields);
	}

	@ExceptionHandler(HttpMessageNotReadableException.class)
	ResponseEntity<ApiError> unreadable(HttpMessageNotReadableException exception, HttpServletRequest request) {
		return response(request, HttpStatus.BAD_REQUEST, "Request body is not valid JSON", null);
	}

	@ExceptionHandler(EmailAlreadyUsedException.class)
	ResponseEntity<ApiError> duplicateEmail(EmailAlreadyUsedException exception, HttpServletRequest request) {
		return response(request, HttpStatus.CONFLICT, exception.getMessage(), null);
	}

	@ExceptionHandler(DataIntegrityViolationException.class)
	ResponseEntity<ApiError> conflict(DataIntegrityViolationException exception, HttpServletRequest request) {
		String detail = exception.getMostSpecificCause().getMessage();
		String message = detail != null && detail.toLowerCase(Locale.ROOT).contains("users_email")
				? "An account with that email already exists"
				: "This record conflicts with existing data";
		return response(request, HttpStatus.CONFLICT, message, null);
	}

	@ExceptionHandler(NoResourceFoundException.class)
	ResponseEntity<ApiError> notFound(NoResourceFoundException exception, HttpServletRequest request) {
		return response(request, HttpStatus.NOT_FOUND, "Not found", null);
	}

	@ExceptionHandler({ DocumentNotFoundException.class, ConversationNotFoundException.class })
	ResponseEntity<ApiError> missingResource(RuntimeException exception, HttpServletRequest request) {
		return response(request, HttpStatus.NOT_FOUND, exception.getMessage(), null);
	}

	@ExceptionHandler({ UnsupportedDocumentException.class, DocumentReadException.class })
	ResponseEntity<ApiError> badUpload(RuntimeException exception, HttpServletRequest request) {
		return response(request, HttpStatus.BAD_REQUEST, exception.getMessage(), null);
	}

	@ExceptionHandler(MaxUploadSizeExceededException.class)
	ResponseEntity<ApiError> tooLarge(MaxUploadSizeExceededException exception, HttpServletRequest request) {
		return response(request, HttpStatus.BAD_REQUEST, "File is larger than 20 MB.", null);
	}

	@ExceptionHandler(MethodArgumentTypeMismatchException.class)
	ResponseEntity<ApiError> typeMismatch(MethodArgumentTypeMismatchException exception, HttpServletRequest request) {
		return response(request, HttpStatus.BAD_REQUEST, "Invalid request", null);
	}

	@ExceptionHandler(InvalidCredentialsException.class)
	ResponseEntity<ApiError> badCredentials(InvalidCredentialsException exception, HttpServletRequest request) {
		return response(request, HttpStatus.UNAUTHORIZED, InvalidCredentialsException.MESSAGE, null);
	}

	@ExceptionHandler(ResponseStatusException.class)
	ResponseEntity<ApiError> status(ResponseStatusException exception, HttpServletRequest request) {
		HttpStatus status = HttpStatus.valueOf(exception.getStatusCode().value());
		String message = exception.getReason() == null ? status.getReasonPhrase() : exception.getReason();
		return response(request, status, message, null);
	}

	@ExceptionHandler(Exception.class)
	ResponseEntity<ApiError> unexpected(Exception exception, HttpServletRequest request) {
		log.error("Unhandled error on {}", request.getRequestURI(), exception);
		return response(request, HttpStatus.INTERNAL_SERVER_ERROR, "Something went wrong", null);
	}

	private ResponseEntity<ApiError> response(HttpServletRequest request, HttpStatus status, String message,
			Map<String, String> fields) {
		return ResponseEntity.status(status).body(errors.body(request, status, message, fields));
	}
}
