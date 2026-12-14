package com.documind.chat;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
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

import com.documind.ingestion.TokenNormalizer;
import com.documind.ingestion.TokenNormalizer.Span;

import reactor.core.publisher.Flux;

/**
 * Deterministic stand-in for a Bedrock chat model. It quotes the one or two passages in the
 * retrieved chunks with the most keyword overlap with the question, cites them as [n], and adds
 * an invalid [99] marker so citation filtering can be tested without AWS. Passages split on
 * sentence punctuation, newlines, and bullet characters. Overlap uses the same stemming as the
 * local-fake embedder. When the best passage is only a short heading, the next one or two lines
 * under it are quoted as well. A quote longer than {@link #QUOTE_LIMIT} characters is cut to a
 * window around the matching keywords. This is not a language model.
 */
public class LocalFakeChatModel implements ChatModel {

	static final int QUOTE_LIMIT = 300;

	private static final int HEADING_MAX_CHARS = 48;

	private static final int HEADING_MAX_WORDS = 6;

	private static final int LINES_UNDER_HEADING = 2;

	private static final Pattern CHUNK_HEADER = Pattern.compile("Context chunk \\[(\\d+)][^\\n]*\\n");

	private static final Set<String> VERBS = Set.of(
			"is", "are", "was", "were", "be", "been", "being", "am",
			"have", "has", "had", "do", "does", "did",
			"can", "could", "should", "would", "will",
			"built", "build", "made", "make", "led", "lead", "ran", "run",
			"wrote", "write", "went", "go", "came", "come", "got", "get",
			"gave", "give", "took", "take", "said", "say");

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
			for (Line line : lines(body)) {
				scored.add(new ScoredSentence(chunk, order++, overlap(question, line.text()), line.text(),
						heading(line.text(), line.bullet())));
			}
		}
		if (scored.isEmpty()) {
			return List.of();
		}
		List<ScoredSentence> ranked = new ArrayList<>(scored);
		ranked.sort(Comparator.comparingInt(ScoredSentence::score).reversed()
				.thenComparingInt(ScoredSentence::chunk)
				.thenComparingInt(ScoredSentence::order));
		ScoredSentence best = ranked.get(0);
		List<ScoredSentence> picked = new ArrayList<>();
		picked.add(best);
		if (best.heading()) {
			int added = 0;
			for (ScoredSentence candidate : scored) {
				if (candidate.chunk() == best.chunk() && candidate.order() > best.order()) {
					picked.add(candidate);
					added++;
					if (added == LINES_UNDER_HEADING) {
						break;
					}
				}
			}
			return picked;
		}
		if (ranked.size() > 1 && ranked.get(1).score() > 0) {
			picked.add(ranked.get(1));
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

	private static List<Line> lines(String body) {
		List<Line> sentences = new ArrayList<>();
		StringBuilder current = new StringBuilder();
		boolean bullet = false;
		for (int i = 0; i < body.length(); i++) {
			char character = body.charAt(i);
			if (character == '\n' || character == '\r' || character == '•' || isBullet(body, i)) {
				push(sentences, current, bullet);
				bullet = character != '\n' && character != '\r';
				continue;
			}
			current.append(character);
			if ((character == '.' || character == '!' || character == '?') && boundaryAfter(body, i)) {
				push(sentences, current, bullet);
				bullet = false;
			}
		}
		push(sentences, current, bullet);
		return sentences;
	}

	private static boolean isBullet(String body, int index) {
		char character = body.charAt(index);
		if (character != '-' && character != '*') {
			return false;
		}
		boolean before = index == 0 || Character.isWhitespace(body.charAt(index - 1));
		boolean after = index + 1 >= body.length() || Character.isWhitespace(body.charAt(index + 1));
		return before && after;
	}

	private static boolean boundaryAfter(String body, int index) {
		return index + 1 >= body.length() || Character.isWhitespace(body.charAt(index + 1));
	}

	private static void push(List<Line> sentences, StringBuilder current, boolean bullet) {
		String sentence = current.toString().trim();
		current.setLength(0);
		if (!sentence.isEmpty()) {
			sentences.add(new Line(sentence, bullet));
		}
	}

	/**
	 * A heading is a short line that did not come from a bullet and does not contain a verb.
	 * The lines under it carry the answer more often than the heading text.
	 */
	private static boolean heading(String text, boolean bullet) {
		if (bullet) {
			return false;
		}
		String trimmed = text.trim();
		if (trimmed.isEmpty() || trimmed.length() > HEADING_MAX_CHARS || endsWithSentence(trimmed)) {
			return false;
		}
		String[] words = trimmed.split("\\s+");
		if (words.length == 0 || words.length > HEADING_MAX_WORDS) {
			return false;
		}
		for (String word : words) {
			if (verb(word)) {
				return false;
			}
		}
		return true;
	}

	private static boolean endsWithSentence(String text) {
		char last = text.charAt(text.length() - 1);
		return last == '.' || last == '!' || last == '?';
	}

	private static boolean verb(String word) {
		String token = word.toLowerCase(Locale.ROOT).replaceAll("[^a-z0-9]", "");
		if (token.isEmpty()) {
			return false;
		}
		if (VERBS.contains(token)) {
			return true;
		}
		return (token.length() >= 5 && token.endsWith("ed")) || (token.length() >= 6 && token.endsWith("ing"));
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
		int start = -1;
		int end = -1;
		for (Span span : TokenNormalizer.contentSpans(text)) {
			if (!question.contains(span.token())) {
				continue;
			}
			if (start < 0 || span.start() < start) {
				start = span.start();
			}
			if (span.end() > end) {
				end = span.end();
			}
		}
		if (start < 0) {
			return new int[] { 0, Math.min(QUOTE_LIMIT, text.length()) };
		}
		return new int[] { start, end };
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
		return new LinkedHashSet<>(TokenNormalizer.contentTokens(text));
	}

	private record Line(String text, boolean bullet) {
	}

	private record ScoredSentence(int chunk, int order, int score, String text, boolean heading) {
	}
}
