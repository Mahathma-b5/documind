package com.documind.ingestion;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * Splits page text into overlapping windows. A token here is a whitespace-separated
 * word, which is an approximation of the embedding model's tokenizer.
 */
public final class TextChunker {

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
			List<String> tokens = tokenize(page.text());
			if (tokens.isEmpty()) {
				continue;
			}
			int start = 0;
			while (start < tokens.size()) {
				int end = Math.min(start + chunkSizeTokens, tokens.size());
				String content = String.join(" ", tokens.subList(start, end));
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

	static List<String> tokenize(String text) {
		if (text == null || text.isBlank()) {
			return List.of();
		}
		return Arrays.asList(text.trim().split("\\s+"));
	}
}
