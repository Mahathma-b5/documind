package com.documind.ingestion;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

import org.junit.jupiter.api.Test;

class LocalFakeEmbeddingModelTest {

	@Test
	void stemmingCollapsesProjectAndWorkOntoOneToken() {
		assertThat(TokenNormalizer.contentTokens("projects")).containsExactly("project");
		assertThat(TokenNormalizer.contentTokens("worked")).containsExactly("work");
		assertThat(TokenNormalizer.contentTokens("working")).containsExactly("work");
		assertThat(cosine(LocalFakeEmbeddingModel.vector("project"), LocalFakeEmbeddingModel.vector("projects")))
				.isEqualTo(1.0, within(1e-5));
		assertThat(cosine(LocalFakeEmbeddingModel.vector("work"), LocalFakeEmbeddingModel.vector("worked")))
				.isEqualTo(1.0, within(1e-5));
	}

	@Test
	void localFakeProfilePublishesTheCheckedThreshold() throws IOException {
		try (var in = LocalFakeEmbeddingModel.class.getResourceAsStream("/application-local-fake.yml")) {
			String yml = new String(in.readAllBytes(), StandardCharsets.UTF_8);
			assertThat(yml).contains("${RETRIEVAL_MIN_SIMILARITY:" + LocalFakeEmbeddingModel.MIN_SIMILARITY + "}");
		}
	}

	@Test
	void capstoneAndAicteClearTheThresholdAndFavoriteFoodDoesNot() {
		String stored = storedChunk(resume());
		float[] document = LocalFakeEmbeddingModel.vector(stored);
		double capstone = cosine(document, LocalFakeEmbeddingModel.vector("What is the capstone project about?"));
		double aicte = cosine(document, LocalFakeEmbeddingModel.vector("What did he work on at AICTE?"));
		double food = cosine(document, LocalFakeEmbeddingModel.vector("What is his favorite food?"));

		assertThat(capstone).isGreaterThanOrEqualTo(LocalFakeEmbeddingModel.MIN_SIMILARITY);
		assertThat(aicte).isGreaterThanOrEqualTo(LocalFakeEmbeddingModel.MIN_SIMILARITY);
		assertThat(food).isLessThan(LocalFakeEmbeddingModel.MIN_SIMILARITY);
	}

	private static String storedChunk(String text) {
		List<ChunkPiece> pieces = new TextChunker(800, 100).split(List.of(new PageText(1, PageTextExtractor.normalize(text))));
		assertThat(pieces).hasSize(1);
		return pieces.get(0).content();
	}

	private static String resume() {
		try (var in = LocalFakeEmbeddingModelTest.class.getResourceAsStream("/local-fake-resume.txt")) {
			return new String(in.readAllBytes(), StandardCharsets.UTF_8);
		}
		catch (IOException exception) {
			throw new IllegalStateException(exception);
		}
	}

	private static double cosine(float[] left, float[] right) {
		double dot = 0;
		for (int i = 0; i < left.length; i++) {
			dot += (double) left[i] * right[i];
		}
		return dot;
	}
}
