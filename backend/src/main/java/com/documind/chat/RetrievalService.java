package com.documind.chat;

import java.util.List;
import java.util.UUID;

import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

import com.documind.document.DocumentNotFoundException;
import com.documind.document.DocumentStatus;
import com.documind.document.StoredDocumentRepository;
import com.documind.ingestion.ChunkRepository;
import com.documind.ingestion.ChunkRepository.RetrievedChunk;

@Component
public class RetrievalService {

	private final EmbeddingModel embeddingModel;
	private final ChunkRepository chunks;
	private final StoredDocumentRepository documents;
	private final RetrievalProperties properties;

	public RetrievalService(EmbeddingModel embeddingModel, ChunkRepository chunks, StoredDocumentRepository documents,
			RetrievalProperties properties) {
		this.embeddingModel = embeddingModel;
		this.chunks = chunks;
		this.documents = documents;
		this.properties = properties;
	}

	public List<RetrievedChunk> retrieve(UUID userId, String question, List<UUID> documentIds) {
		List<UUID> filter = documentIds == null ? List.of() : documentIds.stream().distinct().toList();
		if (!filter.isEmpty()) {
			long owned = documents.countByUserIdAndStatusAndIdIn(userId, DocumentStatus.READY, filter);
			if (owned != filter.size()) {
				throw new DocumentNotFoundException();
			}
		}
		float[] query = embeddingModel.embed(question);
		return chunks.searchReady(userId, query, properties.topK(), filter).stream()
				.filter(hit -> hit.similarity() >= properties.minSimilarity())
				.toList();
	}
}
