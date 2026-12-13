package com.documind.ingestion;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Random;
import java.util.concurrent.atomic.AtomicReference;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.AbstractEmbeddingModel;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Deterministic stand-in for Titan Text Embeddings V2. The same text always maps to the
 * same 1024-float unit vector, so local runs and tests do not call AWS.
 */
public class LocalFakeEmbeddingModel extends AbstractEmbeddingModel {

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
		byte[] seed = text == null ? new byte[0] : text.getBytes(StandardCharsets.UTF_8);
		Random random = new Random(seedHash(seed));
		float[] values = new float[ChunkRepository.DIMENSIONS];
		double sum = 0;
		for (int i = 0; i < values.length; i++) {
			values[i] = random.nextFloat() * 2f - 1f;
			sum += (double) values[i] * values[i];
		}
		float norm = (float) Math.sqrt(sum);
		if (norm == 0f) {
			values[0] = 1f;
			return values;
		}
		for (int i = 0; i < values.length; i++) {
			values[i] /= norm;
		}
		return values;
	}

	private static long seedHash(byte[] seed) {
		long hash = 1125899906842597L;
		for (byte value : seed) {
			hash = 31 * hash + (value & 0xff);
		}
		return hash;
	}
}
