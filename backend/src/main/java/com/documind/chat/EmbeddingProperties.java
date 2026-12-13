package com.documind.chat;

import org.springframework.boot.context.properties.ConfigurationProperties;

import com.documind.ingestion.ChunkRepository;

@ConfigurationProperties(prefix = "app.embedding")
public record EmbeddingProperties(int dimensions) {

	public EmbeddingProperties {
		if (dimensions != ChunkRepository.DIMENSIONS) {
			throw new IllegalStateException(
					"app.embedding.dimensions must be " + ChunkRepository.DIMENSIONS + " to match vector(1024)");
		}
	}
}
