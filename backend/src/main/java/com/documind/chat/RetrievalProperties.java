package com.documind.chat;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.retrieval")
public record RetrievalProperties(int topK, double minSimilarity, int historyTurns, int snippetChars) {

	public RetrievalProperties {
		if (topK < 1 || topK > 20) {
			throw new IllegalStateException("app.retrieval.top-k must be between 1 and 20");
		}
		if (historyTurns < 0 || historyTurns > 20) {
			throw new IllegalStateException("app.retrieval.history-turns must be between 0 and 20");
		}
		if (snippetChars < 40 || snippetChars > 2000) {
			throw new IllegalStateException("app.retrieval.snippet-chars must be between 40 and 2000");
		}
	}
}
