package com.documind.ingestion;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("local-fake")
@ConditionalOnProperty(name = "spring.ai.model.embedding", havingValue = "none", matchIfMissing = true)
public class LocalFakeEmbeddingConfig {

	@Bean
	EmbeddingModel localFakeEmbeddingModel() {
		return new LocalFakeEmbeddingModel();
	}
}
