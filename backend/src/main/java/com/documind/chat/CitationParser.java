package com.documind.chat;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

public final class CitationParser {

	private static final Pattern MARKER = Pattern.compile("\\[(\\d+)]");

	public Parsed parse(String answer, int chunkCount) {
		String source = answer == null ? "" : answer;
		Matcher matcher = MARKER.matcher(source);
		StringBuilder kept = new StringBuilder();
		Set<Integer> indexes = new LinkedHashSet<>();
		int cursor = 0;
		while (matcher.find()) {
			int index = Integer.parseInt(matcher.group(1));
			kept.append(source, cursor, matcher.start());
			if (index >= 1 && index <= chunkCount) {
				kept.append(matcher.group());
				indexes.add(index);
			}
			cursor = matcher.end();
		}
		kept.append(source.substring(cursor));
		return new Parsed(collapseSpaces(kept.toString()), List.copyOf(indexes));
	}

	private static String collapseSpaces(String text) {
		return text.replaceAll("[ \\t]{2,}", " ").trim();
	}

	public record Parsed(String text, List<Integer> indexes) {

		public Parsed {
			indexes = List.copyOf(new ArrayList<>(indexes));
		}
	}
}
