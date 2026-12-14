package com.documind.chat;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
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
	void quotesOnlyTheEducationLineFromBulletResumeText() {
		String resume = """
				SAI MAHATHMA REDDY BOKKA
				Computer Science graduate student with 1.5 years of experience.
				Education
				• NJIT MS Computer Science GPA 3.5/4.0
				Experience
				- Software Engineer at AICTE
				Skills
				* Python, Java, and SQL
				""";

		String answer = answer("What is the GPA", List.of(chunk(1, resume)));

		assertThat(answer).isEqualTo("[1] NJIT MS Computer Science GPA 3.5/4.0 [99]");
	}

	@Test
	void quotesAWindowAroundTheMatchingKeywordsInAProseParagraph() {
		String prefix = "FARSTART " + "alpha ".repeat(80);
		String suffix = " omega".repeat(80) + " FAREND";
		String paragraph = prefix + "The secret color is ultramarine." + suffix;

		String answer = answer("What is the secret color?", List.of(chunk(1, paragraph)));

		int quoteStart = answer.indexOf("] ") + 2;
		int quoteEnd = answer.lastIndexOf(" [99]");
		String quote = answer.substring(quoteStart, quoteEnd);
		assertThat(answer).startsWith("[1] ");
		assertThat(answer).endsWith(" [99]");
		assertThat(quote).contains("secret color is ultramarine");
		assertThat(quote).doesNotContain("FARSTART");
		assertThat(quote).doesNotContain("FAREND");
		assertThat(quote.length()).isLessThanOrEqualTo(LocalFakeChatModel.QUOTE_LIMIT);
	}

	@Test
	void stemsProjectSoAPluralLineMatches() {
		String answer = answer("What is the capstone project about?", List.of(
				chunk(1, "The capstone projects shipped a document tool. Unrelated note about tides.")));

		assertThat(answer).startsWith("[1] The capstone projects shipped a document tool.");
		assertThat(answer).doesNotContain("Unrelated note");
		assertThat(answer).endsWith(" [99]");
	}

	@Test
	void quotesTheBulletsUnderTheCapstoneHeading() {
		String answer = answer("What is the capstone project about?", List.of(chunk(1, resume())));

		assertThat(answer).isEqualTo("[1] Capstone Projects "
				+ "[1] Built DocuMind so people can ask questions about uploaded documents "
				+ "[1] Citations name the file and the page [99]");
	}

	@Test
	void quotesTheBulletsUnderTheAicteHeading() {
		String answer = answer("What did he work on at AICTE?", List.of(chunk(1, resume())));

		assertThat(answer).isEqualTo("[1] AICTE "
				+ "[1] Worked on reviews of technical education programs "
				+ "[1] Coordinated workshops for college faculty [99]");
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

	private static String resume() {
		try (var in = LocalFakeChatModelTest.class.getResourceAsStream("/local-fake-resume.txt")) {
			if (in == null) {
				throw new IllegalStateException("missing local-fake-resume.txt");
			}
			return new String(in.readAllBytes(), StandardCharsets.UTF_8).trim();
		}
		catch (IOException exception) {
			throw new IllegalStateException(exception);
		}
	}
}
