package com.documind.chat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.messages.Message;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;

import reactor.core.publisher.Flux;

/**
 * Deterministic stand-in for a Bedrock chat model. It quotes the one or two sentences in the
 * retrieved chunks with the most keyword overlap with the question, cites them as [n], and adds
 * an invalid [99] marker so citation filtering can be tested without AWS. This is not a language
 * model and does not rank text by meaning.
 */
public class LocalFakeChatModel implements ChatModel {

	private static final Pattern CHUNK_HEADER = Pattern.compile("Context chunk \\[(\\d+)][^\\n]*\\n");

	private static final Set<String> STOPWORDS = Set.of(
			"a", "an", "the", "is", "are", "was", "were", "be", "been", "being",
			"what", "which", "who", "whom", "whose", "when", "where", "why", "how",
			"of", "in", "on", "at", "to", "for", "and", "or", "but", "nor", "with", "from", "by",
			"about", "into", "over", "after", "before", "it", "its", "this", "that",
			"these", "those", "do", "does", "did", "can", "could", "should", "would",
			"will", "just", "than", "then", "so", "if", "as", "not", "no", "yes",
			"i", "you", "he", "she", "we", "they", "them", "his", "her", "our", "your", "their",
			"me", "my", "have", "has", "had", "there", "here");

	private final AtomicInteger calls = new AtomicInteger();
	private final AtomicReference<String> lastPrompt = new AtomicReference<>();
	private final AtomicBoolean failStream = new AtomicBoolean();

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
		List<ScoredSentence> picked = pick(text);
		StringBuilder builder = new StringBuilder();
		for (ScoredSentence sentence : picked) {
			if (!builder.isEmpty()) {
				builder.append(' ');
			}
			builder.append('[').append(sentence.chunk()).append("] ").append(sentence.text());
		}
		if (!builder.isEmpty()) {
			builder.append(' ');
		}
		builder.append("[99]");
		return builder.toString();
	}

	private static List<ScoredSentence> pick(String prompt) {
		Set<String> question = keywords(question(prompt));
		List<ScoredSentence> scored = new ArrayList<>();
		Matcher matcher = CHUNK_HEADER.matcher(prompt);
		int order = 0;
		while (matcher.find()) {
			int chunk = Integer.parseInt(matcher.group(1));
			int bodyStart = matcher.end();
			int bodyEnd = prompt.indexOf("\nContext chunk [", bodyStart);
			String body = bodyEnd < 0 ? prompt.substring(bodyStart) : prompt.substring(bodyStart, bodyEnd);
			for (String sentence : sentences(body)) {
				scored.add(new ScoredSentence(chunk, order++, overlap(question, sentence), sentence));
			}
		}
		scored.sort(Comparator.comparingInt(ScoredSentence::score).reversed()
				.thenComparingInt(ScoredSentence::chunk)
				.thenComparingInt(ScoredSentence::order));
		if (scored.isEmpty()) {
			return List.of();
		}
		List<ScoredSentence> picked = new ArrayList<>();
		picked.add(scored.get(0));
		if (scored.size() > 1 && scored.get(1).score() > 0) {
			picked.add(scored.get(1));
		}
		return picked;
	}

	private static String question(String prompt) {
		int start = prompt.lastIndexOf("Question:\n");
		if (start < 0) {
			return "";
		}
		int from = start + "Question:\n".length();
		int end = prompt.indexOf("\n\n", from);
		return end < 0 ? prompt.substring(from).trim() : prompt.substring(from, end).trim();
	}

	private static List<String> sentences(String body) {
		List<String> sentences = new ArrayList<>();
		for (String part : body.split("(?<=[.!?])\\s+|\\R+")) {
			String sentence = part.trim();
			if (!sentence.isEmpty()) {
				sentences.add(sentence);
			}
		}
		return sentences;
	}

	private static int overlap(Set<String> question, String sentence) {
		int score = 0;
		for (String word : keywords(sentence)) {
			if (question.contains(word)) {
				score++;
			}
		}
		return score;
	}

	private static Set<String> keywords(String text) {
		Set<String> words = new java.util.LinkedHashSet<>();
		for (String token : text.toLowerCase(Locale.ROOT).split("[^a-z0-9]+")) {
			if (token.length() >= 2 && !STOPWORDS.contains(token)) {
				words.add(token);
			}
		}
		return words;
	}

	private record ScoredSentence(int chunk, int order, int score, String text) {
	}
}
