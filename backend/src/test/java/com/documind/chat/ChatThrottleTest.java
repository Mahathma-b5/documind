package com.documind.chat;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class ChatThrottleTest {

	@Test
	void recognizesAThrottlingExceptionWithoutReadingItsMessage() {
		assertThat(ChatService.throttled(new ThrottlingException("prompt text must not matter"))).isTrue();
		assertThat(ChatService.throttled(new IllegalStateException("other"))).isFalse();
	}

	private static final class ThrottlingException extends RuntimeException {
		private ThrottlingException(String message) {
			super(message);
		}
	}
}
