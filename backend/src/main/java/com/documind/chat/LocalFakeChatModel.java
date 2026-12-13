package com.documind.chat;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import reactor.core.publisher.Flux;

/**
 * Deterministic stand-in for a Bedrock chat model. It quotes the first retrieved chunk and
 * adds a real [1] marker plus an invalid [99] marker so citation filtering can be tested
 * without AWS.
 */
public class LocalFakeChatModel implements ChatModel {

	private final AtomicInteger calls = new AtomicInteger();
	private final AtomicReference<String> lastPrompt = new AtomicReference<>();
	private final java.util.concurrent.atomic.AtomicBoolean failStream = new java.util.concurrent.atomic.AtomicBoolean();

	public void failNextStream() {
		failStream.set(true);
	}

	public int calls() {
		return calls.get();
	}

	public String lastPrompt() {
		return lastPrompt.get();
	}

	@Override
	public ChatResponse call(Prompt prompt) {
		calls.incrementAndGet();
		return new ChatResponse(List.of(new Generation(new AssistantMessage(answer(prompt)))));
	}

	@Override
	public Flux<ChatResponse> stream(Prompt prompt) {
		calls.incrementAndGet();
		if (failStream.getAndSet(false)) {
			return Flux.error(new IllegalStateException("model failure"));
		}
		String[] parts = answer(prompt).split("(?<= )");
		return Flux.fromArray(parts).map(part -> new ChatResponse(List.of(new Generation(new AssistantMessage(part)))));
	}

	private String answer(Prompt prompt) {
		String text = prompt.getInstructions().stream().map(Message::getText).reduce("", (left, right) -> left + "\n" + right);
		lastPrompt.set(text);
		String quote = firstChunk(text);
		if (quote.length() > 180) {
			quote = quote.substring(0, 180);
		}
		return "According to [1], " + quote + " [99]";
	}

	private static String firstChunk(String text) {
		int start = text.indexOf("Context chunk [1]");
		if (start < 0) {
			return "";
		}
		int newline = text.indexOf('\n', start);
		if (newline < 0) {
			return "";
		}
		int next = text.indexOf("\nContext chunk [", newline + 1);
		String body = next < 0 ? text.substring(newline + 1) : text.substring(newline + 1, next);
		return body.trim();
	}
}
