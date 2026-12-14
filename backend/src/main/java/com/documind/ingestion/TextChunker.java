package com.documind.ingestion;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Splits page text into overlapping windows. A token here is a whitespace-separated
 * word, which is an approximation of the embedding model's tokenizer. Line and paragraph
 * breaks between those words are kept when the chunk is written.
 */
public final class TextChunker {

	private static final Pattern WORD = Pattern.compile("\\S+");

	private final int chunkSizeTokens;

	private final int overlapTokens;

	public TextChunker(int chunkSizeTokens, int overlapTokens) {
		if (chunkSizeTokens < 1) {
			throw new IllegalArgumentException("chunk size must be at least 1");
		}
		if (overlapTokens < 0 || overlapTokens >= chunkSizeTokens) {
			throw new IllegalArgumentException("overlap must be smaller than the chunk size");
		}
		this.chunkSizeTokens = chunkSizeTokens;
		this.overlapTokens = overlapTokens;
	}

	public List<ChunkPiece> split(List<PageText> pages) {
		List<ChunkPiece> pieces = new ArrayList<>();
		int index = 0;
		for (PageText page : pages) {
			List<Token> tokens = tokenize(page.text());
			if (tokens.isEmpty()) {
				continue;
			}
			int start = 0;
			while (start < tokens.size()) {
				int end = Math.min(start + chunkSizeTokens, tokens.size());
				String content = join(tokens.subList(start, end));
				pieces.add(new ChunkPiece(page.pageNumber(), index, content));
				index++;
				if (end == tokens.size()) {
					break;
				}
				int next = end - overlapTokens;
				if (next <= start) {
					next = end;
				}
				start = next;
			}
		}
		return List.copyOf(pieces);
	}

	static List<Token> tokenize(String text) {
		String normalized = PageTextExtractor.normalize(text);
		if (normalized.isBlank()) {
			return List.of();
		}
		List<Token> tokens = new ArrayList<>();
		Matcher matcher = WORD.matcher(normalized);
		int previousEnd = 0;
		while (matcher.find()) {
			String gapBefore = tokens.isEmpty() ? "" : gap(normalized.substring(previousEnd, matcher.start()));
			tokens.add(new Token(matcher.group(), gapBefore));
			previousEnd = matcher.end();
		}
		return tokens;
	}

	private static String join(List<Token> tokens) {
		StringBuilder builder = new StringBuilder();
		for (Token token : tokens) {
			if (!builder.isEmpty()) {
				builder.append(token.gapBefore());
			}
			builder.append(token.word());
		}
		return builder.toString();
	}

	private static String gap(String raw) {
		int newlines = 0;
		for (int i = 0; i < raw.length(); i++) {
			if (raw.charAt(i) == '\n') {
				newlines++;
			}
		}
		if (newlines >= 2) {
			return "\n\n";
		}
		if (newlines == 1) {
			return "\n";
		}
		return " ";
	}

	private record Token(String word, String gapBefore) {
	}
}
