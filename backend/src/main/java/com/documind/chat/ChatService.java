package com.documind.chat;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;

import org.springframework.ai.chat.model.ChatModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.documind.chat.PromptBuilder.PriorTurn;
import com.documind.ingestion.ChunkRepository.RetrievedChunk;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class ChatService {

	private final RetrievalService retrieval;
	private final ConversationRepository conversations;
	private final ChatMessageRepository messages;
	private final ChatModel chatModel;
	private final RetrievalProperties properties;
	private final ObjectMapper json;
	private final PromptBuilder prompts = new PromptBuilder();
	private final CitationParser citationParser = new CitationParser();
	private final TransactionTemplate tx;

	public ChatService(RetrievalService retrieval, ConversationRepository conversations, ChatMessageRepository messages,
			ChatModel chatModel, RetrievalProperties properties, ObjectMapper json, PlatformTransactionManager transactions) {
		this.retrieval = retrieval;
		this.conversations = conversations;
		this.messages = messages;
		this.chatModel = chatModel;
		this.properties = properties;
		this.json = json;
		this.tx = new TransactionTemplate(transactions);
	}

	public ChatReply ask(UUID userId, ChatRequest request) {
		long started = System.nanoTime();
		UUID existingId = request.conversationId();
		if (existingId != null) {
			conversations.findByIdAndUserId(existingId, userId).orElseThrow(ConversationNotFoundException::new);
		}
		List<RetrievedChunk> hits = retrieval.retrieve(userId, request.question().strip(), request.documentIds());
		String answer;
		List<CitationView> citations;
		if (hits.isEmpty()) {
			answer = PromptBuilder.REFUSAL;
			citations = List.of();
		}
		else {
			var response = chatModel.call(prompts.build(request.question().strip(), hits, history(existingId)));
			String raw = response.getResult().getOutput().getText();
			CitationParser.Parsed parsed = citationParser.parse(raw, hits.size());
			answer = parsed.text();
			citations = toCitations(parsed.indexes(), hits);
		}
		long latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
		UUID conversationId = persist(userId, existingId, request.question().strip(), answer, citations, latencyMs);
		return new ChatReply(conversationId, answer, citations, latencyMs);
	}

	private List<PriorTurn> history(UUID conversationId) {
		if (conversationId == null) {
			return List.of();
		}
		List<ChatMessage> stored = messages.findByConversationIdOrderByCreatedAtAsc(conversationId);
		List<PriorTurn> turns = new ArrayList<>();
		int index = 0;
		while (index < stored.size()) {
			ChatMessage message = stored.get(index);
			if (message.getRole() != MessageRole.USER) {
				index++;
				continue;
			}
			String assistant = null;
			if (index + 1 < stored.size() && stored.get(index + 1).getRole() == MessageRole.ASSISTANT) {
				assistant = stored.get(index + 1).getContent();
				index += 2;
			}
			else {
				index++;
			}
			turns.add(new PriorTurn(message.getContent(), assistant));
		}
		int from = Math.max(0, turns.size() - properties.historyTurns());
		return turns.subList(from, turns.size());
	}

	private List<CitationView> toCitations(List<Integer> indexes, List<RetrievedChunk> hits) {
		List<CitationView> views = new ArrayList<>();
		for (int index : indexes) {
			RetrievedChunk chunk = hits.get(index - 1);
			views.add(new CitationView(index, chunk.documentId(), chunk.documentName(), chunk.pageNumber(),
					snippet(chunk.content()), chunk.similarity()));
		}
		return views;
	}

	private String snippet(String content) {
		String flat = content.replaceAll("\\s+", " ").trim();
		if (flat.length() <= properties.snippetChars()) {
			return flat;
		}
		return flat.substring(0, properties.snippetChars());
	}

	private UUID persist(UUID userId, UUID existingId, String question, String answer, List<CitationView> citations,
			long latencyMs) {
		return tx.execute(status -> {
			UUID conversationId = existingId;
			Instant now = Instant.now();
			if (conversationId == null) {
				conversationId = UUID.randomUUID();
				conversations.save(new Conversation(conversationId, userId, title(question), now));
			}
			messages.save(new ChatMessage(UUID.randomUUID(), conversationId, MessageRole.USER, question, null, null, now));
			messages.save(new ChatMessage(UUID.randomUUID(), conversationId, MessageRole.ASSISTANT, answer, write(citations),
					latencyMs, now.plusMillis(1)));
			return conversationId;
		});
	}

	private String title(String question) {
		String compact = question.replaceAll("\\s+", " ").trim();
		return compact.length() <= 80 ? compact : compact.substring(0, 80);
	}

	private String write(List<CitationView> citations) {
		try {
			return json.writeValueAsString(citations);
		}
		catch (JsonProcessingException exception) {
			throw new IllegalStateException("Could not store citations", exception);
		}
	}
}
