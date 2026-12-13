package com.documind.chat;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public record ChatReply(UUID conversationId, String answer, List<CitationView> citations, long latencyMs) {

	public ChatReply {
		citations = List.copyOf(new ArrayList<>(citations));
	}
}
