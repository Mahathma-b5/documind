package com.documind.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "app.jwt")
public record JwtProperties(String secret, String cookieName, String cookieSecure) {

	public JwtProperties {
		if (cookieSecure == null || cookieSecure.isBlank()) {
			cookieSecure = "auto";
		}
		if (!cookieSecure.equals("auto") && !cookieSecure.equals("true") && !cookieSecure.equals("false")) {
			throw new IllegalStateException("app.jwt.cookie-secure must be auto, true, or false");
		}
	}
}
