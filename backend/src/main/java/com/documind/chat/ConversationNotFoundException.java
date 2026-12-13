package com.documind.chat;

public class ConversationNotFoundException extends RuntimeException {

	public ConversationNotFoundException() {
		super("Conversation not found");
	}
}
