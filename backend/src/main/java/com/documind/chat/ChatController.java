package com.documind.chat;

import java.util.UUID;

import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import jakarta.validation.Valid;

@RestController
public class ChatController {

	private final ChatService chat;

	public ChatController(ChatService chat) {
		this.chat = chat;
	}

	@PostMapping("/api/chat")
	ChatReply ask(@AuthenticationPrincipal UUID userId, @Valid @RequestBody ChatRequest request) {
		return chat.ask(userId, request);
	}

	@PostMapping(value = "/api/chat/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	SseEmitter stream(@AuthenticationPrincipal UUID userId, @Valid @RequestBody ChatRequest request) {
		return chat.stream(userId, request);
	}
}
