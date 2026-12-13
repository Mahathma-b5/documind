package com.documind.ingestion;

public record ChunkPiece(int pageNumber, int chunkIndex, String content) {
}
