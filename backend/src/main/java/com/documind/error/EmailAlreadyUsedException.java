package com.documind.error;

public class EmailAlreadyUsedException extends RuntimeException {

	public EmailAlreadyUsedException() {
		super("An account with that email already exists");
	}
}
