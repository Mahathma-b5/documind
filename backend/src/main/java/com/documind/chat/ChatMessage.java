package com.documind.chat;

import java.time.Instant;
import java.util.UUID;

import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

@Entity
@Table(name = "messages")
public class ChatMessage {

	@Id
	private UUID id;

	@Column(name = "conversation_id", nullable = false)
	private UUID conversationId;

	@Enumerated(EnumType.STRING)
	@Column(nullable = false, length = 16)
	private MessageRole role;

	@Column(nullable = false, columnDefinition = "text")
	private String content;

	@JdbcTypeCode(SqlTypes.JSON)
	@Column(columnDefinition = "jsonb")
	private String citations;

	@Column(name = "latency_ms")
	private Long latencyMs;

	@Column(name = "created_at", nullable = false)
	private Instant createdAt;

	protected ChatMessage() {
	}

	public ChatMessage(UUID id, UUID conversationId, MessageRole role, String content, String citations, Long latencyMs,
			Instant createdAt) {
		this.id = id;
		this.conversationId = conversationId;
		this.role = role;
		this.content = content;
		this.citations = citations;
		this.latencyMs = latencyMs;
		this.createdAt = createdAt;
	}

	public UUID getId() {
		return id;
	}

	public UUID getConversationId() {
		return conversationId;
	}

	public MessageRole getRole() {
		return role;
	}

	public String getContent() {
		return content;
	}

	public String getCitations() {
		return citations;
	}

	public Long getLatencyMs() {
		return latencyMs;
	}

	public Instant getCreatedAt() {
		return createdAt;
	}
}
