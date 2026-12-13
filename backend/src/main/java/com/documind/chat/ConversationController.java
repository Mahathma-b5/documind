package com.documind.chat;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.documind.chat.ConversationService.ConversationDetail;
import com.documind.chat.ConversationService.ConversationSummary;

@RestController
public class ConversationController {

	private final ConversationService conversations;

	public ConversationController(ConversationService conversations) {
		this.conversations = conversations;
	}

	@GetMapping("/api/conversations")
	List<ConversationSummary> list(@AuthenticationPrincipal UUID userId) {
		return conversations.list(userId);
	}

	@GetMapping("/api/conversations/{id}")
	ConversationDetail get(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
		return conversations.get(userId, id);
	}

	@DeleteMapping("/api/conversations/{id}")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	void delete(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
		conversations.delete(userId, id);
	}
}
