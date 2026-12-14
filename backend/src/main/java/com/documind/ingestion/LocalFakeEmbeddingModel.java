package com.documind.ingestion;

import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.AbstractEmbeddingModel;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Deterministic stand-in for Titan Text Embeddings V2. Each stemmed content word sets one
 * coordinate of a 1024-float unit vector, so {@code project} and {@code projects} match and
 * a question with no shared word stays near cosine 0. Local runs and tests do not call AWS.
 */
public class LocalFakeEmbeddingModel extends AbstractEmbeddingModel {

	/**
	 * Cutoff used by {@code application-local-fake.yml}. No shared stemmed word is about 0.
	 * Two shared words on a resume-sized chunk stay above this. An explicit
	 * {@code RETRIEVAL_MIN_SIMILARITY} still overrides it.
	 */
	public static final double MIN_SIMILARITY = 0.06d;

	private final AtomicReference<String> lastEmbedded = new AtomicReference<>();

	public String lastEmbedded() {
		return lastEmbedded.get();
	}

	@Override
	public float[] embed(Document document) {
		return vector(document.getText() == null ? "" : document.getText());
	}

	@Override
	public EmbeddingResponse call(EmbeddingRequest request) {
		List<Embedding> embeddings = new ArrayList<>();
		List<String> inputs = request.getInstructions();
		for (int i = 0; i < inputs.size(); i++) {
			lastEmbedded.set(inputs.get(i));
			embeddings.add(new Embedding(vector(inputs.get(i)), i));
		}
		return new EmbeddingResponse(embeddings);
	}

	@Override
	public int dimensions() {
		return ChunkRepository.DIMENSIONS;
	}

	static float[] vector(String text) {
		float[] values = new float[ChunkRepository.DIMENSIONS];
		List<String> tokens = TokenNormalizer.contentTokens(text);
		if (tokens.isEmpty()) {
			values[0] = 1f;
			return values;
		}
		for (String token : tokens) {
			values[bucket(token)] += 1f;
		}
		float norm = 0f;
		for (float value : values) {
			norm += value * value;
		}
		norm = (float) Math.sqrt(norm);
		if (norm == 0f) {
			values[0] = 1f;
			return values;
		}
		for (int i = 0; i < values.length; i++) {
			values[i] /= norm;
		}
		return values;
	}

	private static int bucket(String token) {
		long hash = 1125899906842597L;
		for (int i = 0; i < token.length(); i++) {
			hash = 31 * hash + token.charAt(i);
		}
		return (int) Math.floorMod(hash, ChunkRepository.DIMENSIONS);
	}
}
