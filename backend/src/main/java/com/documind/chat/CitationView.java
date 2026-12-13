package com.documind.chat;

import java.util.UUID;

public record CitationView(int index, UUID documentId, String documentName, int pageNumber, String snippet, double score) {
}
