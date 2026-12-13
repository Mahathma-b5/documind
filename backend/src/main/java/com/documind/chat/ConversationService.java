package com.documind.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class ConversationService {

	private static final TypeReference<List<CitationView>> CITATIONS = new TypeReference<>() {
	};

	private final ConversationRepository conversations;
	private final ChatMessageRepository messages;
	private final ObjectMapper json;

	public ConversationService(ConversationRepository conversations, ChatMessageRepository messages, ObjectMapper json) {
		this.conversations = conversations;
		this.messages = messages;
		this.json = json;
	}

	@Transactional(readOnly = true)
	public List<ConversationSummary> list(UUID userId) {
		return conversations.findByUserIdOrderByCreatedAtDesc(userId).stream()
				.map(conversation -> new ConversationSummary(conversation.getId(), conversation.getTitle(),
						conversation.getCreatedAt()))
				.toList();
	}

	@Transactional(readOnly = true)
	public ConversationDetail get(UUID userId, UUID conversationId) {
		Conversation conversation = require(userId, conversationId);
		List<MessageView> views = messages.findByConversationIdOrderByCreatedAtAsc(conversation.getId()).stream()
				.map(this::toView)
				.toList();
		return new ConversationDetail(conversation.getId(), conversation.getTitle(), conversation.getCreatedAt(), views);
	}

	@Transactional
	public void delete(UUID userId, UUID conversationId) {
		Conversation conversation = require(userId, conversationId);
		conversations.delete(conversation);
	}

	private Conversation require(UUID userId, UUID conversationId) {
		return conversations.findByIdAndUserId(conversationId, userId).orElseThrow(ConversationNotFoundException::new);
	}

	private MessageView toView(ChatMessage message) {
		return new MessageView(message.getId(), message.getRole(), message.getContent(), readCitations(message.getCitations()),
				message.getLatencyMs(), message.getCreatedAt());
	}

	private List<CitationView> readCitations(String raw) {
		if (raw == null || raw.isBlank()) {
			return List.of();
		}
		try {
			return json.readValue(raw, CITATIONS);
		}
		catch (JsonProcessingException exception) {
			return List.of();
		}
	}

	public record ConversationSummary(UUID id, String title, java.time.Instant createdAt) {
	}

	public record MessageView(UUID id, MessageRole role, String content, List<CitationView> citations, Long latencyMs,
			java.time.Instant createdAt) {
	}

	public record ConversationDetail(UUID id, String title, java.time.Instant createdAt, List<MessageView> messages) {
		public ConversationDetail {
			messages = List.copyOf(new ArrayList<>(messages));
		}
	}
}
