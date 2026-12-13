package com.documind.chat;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.chat")
public record ChatProperties(long streamTimeoutMs) {

	public ChatProperties {
		if (streamTimeoutMs < 1000L) {
			throw new IllegalStateException("app.chat.stream-timeout-ms must be at least 1000");
		}
	}
}
