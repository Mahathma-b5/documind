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
 * Deterministic stand-in for a Bedrock chat model. It quotes the one or two passages in the
 * retrieved chunks with the most keyword overlap with the question, cites them as [n], and adds
 * an invalid [99] marker so citation filtering can be tested without AWS. Passages split on
 * sentence punctuation, newlines, and bullet characters. A quote longer than {@link #QUOTE_LIMIT}
 * characters is cut to a window around the matching keywords. This is not a language model.
 */
public class LocalFakeChatModel implements ChatModel {

	static final int QUOTE_LIMIT = 300;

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
		Set<String> question = keywords(question(text));
		StringBuilder builder = new StringBuilder();
		for (ScoredSentence sentence : picked) {
			if (!builder.isEmpty()) {
				builder.append(' ');
			}
			builder.append('[').append(sentence.chunk()).append("] ").append(window(sentence.text(), question));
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
		StringBuilder current = new StringBuilder();
		for (int i = 0; i < body.length(); i++) {
			char character = body.charAt(i);
			if (character == '\n' || character == '\r' || character == '•') {
				push(sentences, current);
				continue;
			}
			if ((character == '-' || character == '*') && isBullet(body, i)) {
				push(sentences, current);
				continue;
			}
			current.append(character);
			if ((character == '.' || character == '!' || character == '?') && boundaryAfter(body, i)) {
				push(sentences, current);
			}
		}
		push(sentences, current);
		return sentences;
	}

	private static boolean isBullet(String body, int index) {
		boolean before = index == 0 || Character.isWhitespace(body.charAt(index - 1));
		boolean after = index + 1 >= body.length() || Character.isWhitespace(body.charAt(index + 1));
		return before && after;
	}

	private static boolean boundaryAfter(String body, int index) {
		return index + 1 >= body.length() || Character.isWhitespace(body.charAt(index + 1));
	}

	private static void push(List<String> sentences, StringBuilder current) {
		String sentence = current.toString().trim();
		current.setLength(0);
		if (!sentence.isEmpty()) {
			sentences.add(sentence);
		}
	}

	private static String window(String sentence, Set<String> question) {
		String text = sentence.trim();
		if (text.length() <= QUOTE_LIMIT) {
			return text;
		}
		int[] span = keywordSpan(text, question);
		int start = span[0];
		int end = Math.max(span[1], start + 1);
		int remaining = QUOTE_LIMIT - (end - start);
		if (remaining < 0) {
			end = start + QUOTE_LIMIT;
			remaining = 0;
		}
		int left = Math.min(start, remaining / 2);
		int right = remaining - left;
		start = Math.max(0, start - left);
		end = Math.min(text.length(), end + right);
		if (end - start < QUOTE_LIMIT) {
			start = Math.max(0, end - QUOTE_LIMIT);
		}
		if (end - start > QUOTE_LIMIT) {
			end = start + QUOTE_LIMIT;
		}
		if (start > 0) {
			int space = text.indexOf(' ', start);
			if (space > start && space < span[0]) {
				start = space + 1;
			}
		}
		if (end < text.length()) {
			int space = text.lastIndexOf(' ', end - 1);
			if (space > span[0] && space > start) {
				end = space;
			}
		}
		if (end <= start) {
			end = Math.min(text.length(), start + QUOTE_LIMIT);
		}
		return text.substring(start, end).trim();
	}

	private static int[] keywordSpan(String text, Set<String> question) {
		String lower = text.toLowerCase(Locale.ROOT);
		int start = -1;
		int end = -1;
		for (String word : question) {
			int from = 0;
			while (from < lower.length()) {
				int at = lower.indexOf(word, from);
				if (at < 0) {
					break;
				}
				int stop = at + word.length();
				if (tokenBoundary(lower, at, stop)) {
					if (start < 0 || at < start) {
						start = at;
					}
					if (stop > end) {
						end = stop;
					}
				}
				from = at + 1;
			}
		}
		if (start < 0) {
			return new int[] { 0, Math.min(QUOTE_LIMIT, text.length()) };
		}
		return new int[] { start, end };
	}

	private static boolean tokenBoundary(String lower, int start, int end) {
		boolean before = start == 0 || !Character.isLetterOrDigit(lower.charAt(start - 1));
		boolean after = end >= lower.length() || !Character.isLetterOrDigit(lower.charAt(end));
		return before && after;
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
