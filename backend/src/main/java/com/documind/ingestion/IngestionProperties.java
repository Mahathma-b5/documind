package com.documind.ingestion;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.ingestion")
public record IngestionProperties(int chunkSizeTokens, int chunkOverlapTokens, int embedBatchSize, long maxBytes) {

	public IngestionProperties {
		if (chunkSizeTokens < 1) {
			throw new IllegalArgumentException("app.ingestion.chunk-size-tokens must be at least 1");
		}
		if (chunkOverlapTokens < 0 || chunkOverlapTokens >= chunkSizeTokens) {
			throw new IllegalArgumentException("app.ingestion.chunk-overlap-tokens must be smaller than the chunk size");
		}
		if (embedBatchSize < 1) {
			throw new IllegalArgumentException("app.ingestion.embed-batch-size must be at least 1");
		}
		if (maxBytes < 1) {
			throw new IllegalArgumentException("app.ingestion.max-bytes must be at least 1");
		}
	}
}
