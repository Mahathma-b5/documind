package com.documind.chat;

import java.io.IOException;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.Executor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import reactor.core.Disposable;

import com.documind.chat.PromptBuilder.PriorTurn;
import com.documind.ingestion.ChunkRepository.RetrievedChunk;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;

@Service
public class ChatService {

	private static final Logger log = LoggerFactory.getLogger(ChatService.class);
	static final String STREAM_ERROR = "Could not finish the answer.";

	private final RetrievalService retrieval;
	private final ConversationRepository conversations;
	private final ChatMessageRepository messages;
	private final ChatModel chatModel;
	private final RetrievalProperties properties;
	private final ObjectMapper json;
	private final PromptBuilder prompts = new PromptBuilder();
	private final CitationParser citationParser = new CitationParser();
	private final TransactionTemplate tx;
	private final Executor streamExecutor;
	private final ChatProperties chatProperties;

	public ChatService(RetrievalService retrieval, ConversationRepository conversations, ChatMessageRepository messages,
			ChatModel chatModel, RetrievalProperties properties, ObjectMapper json, PlatformTransactionManager transactions,
			@Qualifier("chatStreamExecutor") Executor streamExecutor, ChatProperties chatProperties) {
		this.retrieval = retrieval;
		this.conversations = conversations;
		this.messages = messages;
		this.chatModel = chatModel;
		this.properties = properties;
		this.json = json;
		this.tx = new TransactionTemplate(transactions);
		this.streamExecutor = streamExecutor;
		this.chatProperties = chatProperties;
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
			var response = callModel(prompts.build(request.question().strip(), hits, history(existingId)));
			String raw = response.getResult().getOutput().getText();
			CitationParser.Parsed parsed = citationParser.parse(raw, hits.size());
			answer = parsed.text();
			citations = toCitations(parsed.indexes(), hits);
		}
		long latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
		Saved saved = persist(userId, existingId, request.question().strip(), answer, citations, latencyMs);
		return new ChatReply(saved.conversationId(), answer, citations, latencyMs);
	}

	public SseEmitter stream(UUID userId, ChatRequest request) {
		UUID existingId = request.conversationId();
		if (existingId != null) {
			conversations.findByIdAndUserId(existingId, userId).orElseThrow(ConversationNotFoundException::new);
		}
		String question = request.question().strip();
		List<RetrievedChunk> hits = retrieval.retrieve(userId, question, request.documentIds());
		List<PriorTurn> history = history(existingId);
		long started = System.nanoTime();
		SseEmitter emitter = new SseEmitter(chatProperties.streamTimeoutMs());
		AtomicBoolean open = new AtomicBoolean(true);
		AtomicReference<Disposable> subscription = new AtomicReference<>();
		Runnable cancel = () -> {
			open.set(false);
			Disposable disposable = subscription.get();
			if (disposable != null) {
				disposable.dispose();
			}
		};
		emitter.onCompletion(cancel);
		emitter.onTimeout(() -> {
			cancel.run();
			completeQuietly(emitter);
		});
		emitter.onError(error -> cancel.run());
		streamExecutor.execute(() -> writeStream(userId, existingId, question, hits, history, emitter, open, subscription, started));
		return emitter;
	}

	private void writeStream(UUID userId, UUID existingId, String question, List<RetrievedChunk> hits, List<PriorTurn> history,
			SseEmitter emitter, AtomicBoolean open, AtomicReference<Disposable> subscription, long started) {
		try {
			if (hits.isEmpty()) {
				finish(emitter, open, userId, existingId, question, PromptBuilder.REFUSAL, List.of(), started, true);
				return;
			}
			StringBuilder accumulated = new StringBuilder();
			Disposable disposable = chatModel.stream(prompts.build(question, hits, history)).subscribe(response -> {
				if (!open.get()) {
					return;
				}
				String text = response.getResult().getOutput().getText();
				if (text == null || text.isEmpty()) {
					return;
				}
				accumulated.append(text);
				try {
					send(emitter, "token", new TokenPayload(text));
				}
				catch (IOException exception) {
					open.set(false);
				}
			}, error -> {
				log.warn("Chat stream failed: {}", error.getClass().getSimpleName());
				fail(emitter);
			}, () -> {
				if (!open.get()) {
					completeQuietly(emitter);
					return;
				}
				CitationParser.Parsed parsed = citationParser.parse(accumulated.toString(), hits.size());
				finish(emitter, open, userId, existingId, question, parsed.text(), toCitations(parsed.indexes(), hits), started,
						false);
			});
			subscription.set(disposable);
		}
		catch (RuntimeException exception) {
			log.warn("Chat stream failed: {}", exception.getClass().getSimpleName());
			fail(emitter);
		}
	}

	private void finish(SseEmitter emitter, AtomicBoolean open, UUID userId, UUID existingId, String question, String answer,
			List<CitationView> citations, long started, boolean sendAnswerToken) {
		if (!open.get()) {
			completeQuietly(emitter);
			return;
		}
		long latencyMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - started);
		Saved saved = persist(userId, existingId, question, answer, citations, latencyMs);
		try {
			if (sendAnswerToken) {
				send(emitter, "token", new TokenPayload(answer));
			}
			send(emitter, "citations", citations);
			send(emitter, "done", new DonePayload(saved.assistantMessageId(), saved.conversationId(), latencyMs));
			emitter.complete();
		}
		catch (IOException exception) {
			open.set(false);
			completeQuietly(emitter);
		}
	}

	private org.springframework.ai.chat.model.ChatResponse callModel(org.springframework.ai.chat.prompt.Prompt prompt) {
		try {
			return chatModel.call(prompt);
		}
		catch (RuntimeException exception) {
			if (throttled(exception)) {
				log.warn("Chat model throttled: {}", exception.getClass().getSimpleName());
				throw new org.springframework.web.server.ResponseStatusException(
						org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE, "The model is busy. Try again shortly.");
			}
			throw exception;
		}
	}

	static boolean throttled(Throwable error) {
		Throwable current = error;
		while (current != null) {
			String name = current.getClass().getSimpleName();
			if (name.contains("Throttl") || name.contains("TooManyRequests")) {
				return true;
			}
			current = current.getCause();
		}
		return false;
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

	private Saved persist(UUID userId, UUID existingId, String question, String answer, List<CitationView> citations,
			long latencyMs) {
		return tx.execute(status -> {
			UUID conversationId = existingId;
			Instant now = Instant.now();
			if (conversationId == null) {
				conversationId = UUID.randomUUID();
				conversations.save(new Conversation(conversationId, userId, title(question), now));
			}
			UUID assistantId = UUID.randomUUID();
			messages.save(new ChatMessage(UUID.randomUUID(), conversationId, MessageRole.USER, question, null, null, now));
			messages.save(new ChatMessage(assistantId, conversationId, MessageRole.ASSISTANT, answer, write(citations), latencyMs,
					now.plusMillis(1)));
			return new Saved(conversationId, assistantId);
		});
	}

	private void fail(SseEmitter emitter) {
		try {
			send(emitter, "error", new ErrorPayload(STREAM_ERROR));
		}
		catch (IOException ignored) {
			log.warn("Could not send chat stream error event");
		}
		completeQuietly(emitter);
	}

	private static void send(SseEmitter emitter, String name, Object data) throws IOException {
		emitter.send(SseEmitter.event().name(name).data(data, MediaType.APPLICATION_JSON));
	}

	private static void completeQuietly(SseEmitter emitter) {
		try {
			emitter.complete();
		}
		catch (RuntimeException ignored) {
			// The client already closed the stream.
		}
	}

	private record Saved(UUID conversationId, UUID assistantMessageId) {
	}

	public record TokenPayload(String text) {
	}

	public record DonePayload(UUID messageId, UUID conversationId, long latencyMs) {
	}

	public record ErrorPayload(String message) {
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
