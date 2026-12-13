package com.documind.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class CitationParserTest {

	private final CitationParser parser = new CitationParser();

	@Test
	void dropsMarkersThatDoNotMapToRetrievedChunks() {
		CitationParser.Parsed parsed = parser.parse("According to [1], the color is blue [99] and [0].", 1);

		assertThat(parsed.text()).isEqualTo("According to [1], the color is blue and .");
		assertThat(parsed.indexes()).containsExactly(1);
	}
}
