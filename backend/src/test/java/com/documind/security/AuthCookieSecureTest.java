package com.documind.security;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class AuthCookieSecureTest {

	@Test
	void secureFlagFollowsTheConfiguredMode() {
		assertThat(AuthCookie.secure("true", "localhost")).isTrue();
		assertThat(AuthCookie.secure("false", "example.com")).isFalse();
		assertThat(AuthCookie.secure("auto", "localhost")).isFalse();
		assertThat(AuthCookie.secure("auto", "example.com")).isTrue();
	}
}
