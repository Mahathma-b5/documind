package com.documind.document;

public class DocumentNotFoundException extends RuntimeException {

	public DocumentNotFoundException() {
		super("Document not found");
	}
}
