package com.documind.document;

import java.time.Instant;
import java.util.UUID;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "documents")
public class StoredDocument {

	@Id
	private UUID id;

	@Column(name = "user_id", nullable = false)
	private UUID userId;

	@Column(nullable = false, length = 255)
	private String filename;

	@Column(name = "content_type", nullable = false, length = 127)
	private String contentType;

	@Column(name = "size_bytes", nullable = false)
	private long sizeBytes;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private DocumentStatus status;

	@Column(name = "error_message")
	private String errorMessage;

	@Column(name = "page_count")
	private Integer pageCount;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected StoredDocument() {
	}

	public StoredDocument(UUID id, UUID userId, String filename, String contentType, long sizeBytes, Instant createdAt) {
		this.id = id;
		this.userId = userId;
		this.filename = filename;
		this.contentType = contentType;
		this.sizeBytes = sizeBytes;
		this.status = DocumentStatus.PROCESSING;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return id;
	}

	public UUID getUserId() {
		return userId;
	}

	public String getFilename() {
		return filename;
	}

	public String getContentType() {
		return contentType;
	}

	public long getSizeBytes() {
		return sizeBytes;
	}

	public DocumentStatus getStatus() {
		return status;
	}

	public String getErrorMessage() {
		return errorMessage;
	}

	public Integer getPageCount() {
		return pageCount;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
