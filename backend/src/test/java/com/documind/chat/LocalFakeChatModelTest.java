package com.documind.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;

import com.documind.ingestion.ChunkRepository.RetrievedChunk;

class LocalFakeChatModelTest {

	private final LocalFakeChatModel model = new LocalFakeChatModel();

	private final PromptBuilder prompts = new PromptBuilder();

	@Test
	void quotesTheSentenceWithTheMostKeywordOverlapAndCitesItsChunk() {
		String answer = answer("What is the secret color?", List.of(
				chunk(1, "The harbor opens at dawn."),
				chunk(2, "The secret color is ultramarine. Visitors sign the book at the gate.")));

		assertThat(answer).isEqualTo("[2] The secret color is ultramarine. [99]");
	}

	@Test
	void quotesUpToTwoSentencesAndIgnoresStopwords() {
		String answer = answer("What is the GPA and which languages are listed?", List.of(
				chunk(1, "Python and Java are listed under languages."),
				chunk(2, "The GPA at NJIT is 3.5. The office opens at nine.")));

		assertThat(answer).isEqualTo(
				"[1] Python and Java are listed under languages. [2] The GPA at NJIT is 3.5. [99]");
	}

	@Test
	void quotesAMatchingSentenceInFullInsteadOfAFixedPrefix() {
		String sentence = "The secret color is ultramarine and the rest of this sentence is deliberately long enough "
				+ "that a fixed prefix of one hundred eighty characters would cut it off before the final word zebra.";
		String answer = answer("What is the secret color?", List.of(chunk(1, sentence + " Unrelated note about tides.")));

		assertThat(answer).startsWith("[1] " + sentence);
		assertThat(answer).contains("zebra.");
		assertThat(answer).doesNotContain("Unrelated note");
		assertThat(answer).endsWith(" [99]");
	}

	private String answer(String question, List<RetrievedChunk> chunks) {
		return model.call(prompts.build(question, chunks, List.of())).getResult().getOutput().getText();
	}

	private static RetrievedChunk chunk(int index, String content) {
		return new RetrievedChunk(UUID.randomUUID(), UUID.randomUUID(), "notes.txt", index, content, 0.1d);
	}
}
