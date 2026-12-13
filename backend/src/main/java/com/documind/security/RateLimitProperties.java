package com.documind.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.rate-limit")
public record RateLimitProperties(int loginPerMinute, int chatPerMinute) {

	public RateLimitProperties {
		if (loginPerMinute < 1 || chatPerMinute < 1) {
			throw new IllegalStateException("Rate limits must be at least 1 per minute");
		}
	}
}
