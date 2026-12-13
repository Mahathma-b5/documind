package com.documind.chat;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

@Configuration
@Profile("local-fake")
public class LocalFakeChatConfig {

	@Bean
	@ConditionalOnProperty(name = "spring.ai.model.chat", havingValue = "none", matchIfMissing = true)
	LocalFakeChatModel localFakeChatModel() {
		return new LocalFakeChatModel();
	}
}
