package com.documind.chat;

import java.util.Arrays;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;

import com.documind.ingestion.ChunkRepository;

@Component
public class StartupGuard {

	public StartupGuard(Environment environment, EmbeddingModel embeddingModel, EmbeddingProperties embedding) {
		boolean localFake = Arrays.asList(environment.getActiveProfiles()).contains("local-fake");
		boolean bedrock = Arrays.asList(environment.getActiveProfiles()).contains("bedrock");
		if (localFake && bedrock) {
			throw new IllegalStateException("Profiles local-fake and bedrock cannot both be active");
		}
		if (embedding.dimensions() != ChunkRepository.DIMENSIONS) {
			throw new IllegalStateException("Embedding dimension configuration does not match vector(1024)");
		}
		if (localFake && embeddingModel.dimensions() != ChunkRepository.DIMENSIONS) {
			throw new IllegalStateException("Fake embedding model dimensions do not match vector(1024)");
		}
	}
}
