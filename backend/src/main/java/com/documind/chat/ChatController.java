package com.documind.chat;

import java.util.UUID;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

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
}
