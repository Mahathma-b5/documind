package com.documind.document;

import java.time.Instant;
import java.util.UUID;

public record DocumentResponse(
		UUID id,
		String filename,
		String contentType,
		long sizeBytes,
		DocumentStatus status,
		String errorMessage,
		Integer pageCount,
		int chunkCount,
		Instant createdAt) {

	static DocumentResponse from(StoredDocument document, int chunkCount) {
		return new DocumentResponse(document.getId(), document.getFilename(), document.getContentType(),
				document.getSizeBytes(), document.getStatus(), document.getErrorMessage(), document.getPageCount(),
				chunkCount, document.getCreatedAt());
	}
}
