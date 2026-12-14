package com.documind.ingestion;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Shared tokenizer for the local-fake embedder and the local-fake chat stand-in.
 * Stopwords are dropped, then a trailing {@code s}, {@code ing}, or {@code ed} is stripped
 * so {@code project} and {@code projects} land on the same token.
 */
public final class TokenNormalizer {

	private static final Pattern WORD = Pattern.compile("[A-Za-z0-9]+");

	private static final Set<String> STOPWORDS = Set.of(
			"a", "an", "the", "is", "are", "was", "were", "be", "been", "being",
			"what", "which", "who", "whom", "whose", "when", "where", "why", "how",
			"of", "in", "on", "at", "to", "for", "and", "or", "but", "nor", "with", "from", "by",
			"about", "into", "over", "after", "before", "it", "its", "this", "that",
			"these", "those", "do", "does", "did", "can", "could", "should", "would",
			"will", "just", "than", "then", "so", "if", "as", "not", "no", "yes",
			"i", "you", "he", "she", "we", "they", "them", "his", "her", "our", "your", "their",
			"me", "my", "have", "has", "had", "there", "here");

	private TokenNormalizer() {
	}

	public static List<String> contentTokens(String text) {
		LinkedHashSet<String> tokens = new LinkedHashSet<>();
		for (Span span : contentSpans(text)) {
			tokens.add(span.token());
		}
		return List.copyOf(tokens);
	}

	public static List<Span> contentSpans(String text) {
		if (text == null || text.isEmpty()) {
			return List.of();
		}
		List<Span> spans = new ArrayList<>();
		Matcher matcher = WORD.matcher(text);
		while (matcher.find()) {
			String raw = matcher.group().toLowerCase(Locale.ROOT);
			if (raw.length() < 2 || STOPWORDS.contains(raw)) {
				continue;
			}
			String stemmed = stem(raw);
			if (stemmed.length() < 2 || STOPWORDS.contains(stemmed)) {
				continue;
			}
			spans.add(new Span(stemmed, matcher.start(), matcher.end()));
		}
		return spans;
	}

	static String stem(String token) {
		String once = stripOnce(token);
		return once.equals(token) ? token : stripOnce(once);
	}

	private static String stripOnce(String token) {
		if (token.length() >= 6 && token.endsWith("ing")) {
			return token.substring(0, token.length() - 3);
		}
		if (token.length() >= 5 && token.endsWith("ed")) {
			return token.substring(0, token.length() - 2);
		}
		if (token.length() >= 4 && token.endsWith("s") && !token.endsWith("ss")) {
			return token.substring(0, token.length() - 1);
		}
		return token;
	}

	public record Span(String token, int start, int end) {
	}
}
