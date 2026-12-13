package com.documind.chat;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

import com.documind.ingestion.LocalFakeEmbeddingModel;

class StartupGuardTest {

	@Test
	void refusesToStartWhenLocalFakeAndBedrockAreBothActive() {
		MockEnvironment environment = new MockEnvironment();
		environment.setActiveProfiles("local-fake", "bedrock");

		assertThatThrownBy(() -> new StartupGuard(environment, new LocalFakeEmbeddingModel(), new EmbeddingProperties(1024)))
				.isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("cannot both be active");
	}

	@Test
	void refusesAnEmbeddingDimensionThatDoesNotMatchTheColumn() {
		assertThatThrownBy(() -> new EmbeddingProperties(512)).isInstanceOf(IllegalStateException.class)
				.hasMessageContaining("1024");
	}
}
