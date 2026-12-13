package com.documind.ingestion;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

import com.documind.document.DocumentReadException;
import com.documind.document.DocumentStatus;
import com.documind.document.FileTypes;
import com.documind.document.StoredDocumentRepository;

@Service
public class IngestionService {

	private static final Logger log = LoggerFactory.getLogger(IngestionService.class);

	private final PageTextExtractor extractor;

	private final TextChunker chunker;

	private final EmbeddingModel embeddingModel;

	private final ChunkRepository chunks;

	private final StoredDocumentRepository documents;

	private final int embedBatchSize;

	private final TransactionTemplate ingestTx;

	private final TransactionTemplate failureTx;

	public IngestionService(PageTextExtractor extractor, IngestionProperties properties, EmbeddingModel embeddingModel,
			ChunkRepository chunks, StoredDocumentRepository documents, PlatformTransactionManager transactions) {
		this.extractor = extractor;
		this.chunker = new TextChunker(properties.chunkSizeTokens(), properties.chunkOverlapTokens());
		this.embeddingModel = embeddingModel;
		this.chunks = chunks;
		this.documents = documents;
		this.embedBatchSize = properties.embedBatchSize();
		this.ingestTx = new TransactionTemplate(transactions);
		this.failureTx = new TransactionTemplate(transactions);
		this.failureTx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
	}

	@Async("ingestionExecutor")
	public void process(UUID documentId, UUID userId, byte[] content, String contentType) {
		try {
			ingestTx.executeWithoutResult(status -> ingest(documentId, userId, content, contentType));
		}
		catch (RejectedExecutionException ex) {
			throw ex;
		}
		catch (RuntimeException ex) {
			log.error("Ingestion failed for document {}", documentId, ex);
			markFailed(documentId, safeMessage(ex, contentType));
		}
	}

	private void ingest(UUID documentId, UUID userId, byte[] content, String contentType) {
		List<PageText> pages = extractor.extract(content, contentType);
		if (pages.isEmpty() || pages.stream().allMatch(page -> page.text() == null || page.text().isBlank())) {
			throw new NoExtractableTextException(noTextMessage(contentType));
		}
		List<ChunkPiece> pieces = chunker.split(pages);
		if (pieces.isEmpty()) {
			throw new NoExtractableTextException(noTextMessage(contentType));
		}
		for (int offset = 0; offset < pieces.size(); offset += embedBatchSize) {
			List<ChunkPiece> batch = pieces.subList(offset, Math.min(offset + embedBatchSize, pieces.size()));
			List<float[]> vectors = embeddingModel.embed(batch.stream().map(ChunkPiece::content).toList());
			if (vectors.size() != batch.size()) {
				throw new IllegalStateException("Embedding model returned " + vectors.size() + " vectors for "
						+ batch.size() + " chunks");
			}
			for (float[] vector : vectors) {
				if (vector.length != ChunkRepository.DIMENSIONS) {
					throw new IllegalStateException("Embedding model returned " + vector.length + " dimensions");
				}
			}
			chunks.insert(documentId, userId, batch, vectors);
		}
		documents.markReady(documentId, pages.size(), DocumentStatus.READY);
	}

	private void markFailed(UUID documentId, String message) {
		try {
			failureTx.executeWithoutResult(status -> documents.markFailed(documentId, message, DocumentStatus.FAILED));
		}
		catch (RuntimeException ex) {
			log.error("Could not mark document {} as FAILED", documentId, ex);
		}
	}

	private static String noTextMessage(String contentType) {
		if (FileTypes.PDF.equals(contentType)) {
			return "This PDF has no extractable text. Scanned documents are not supported.";
		}
		return "This file has no extractable text.";
	}

	private static String safeMessage(RuntimeException ex, String contentType) {
		if (ex instanceof NoExtractableTextException || ex instanceof DocumentReadException) {
			return ex.getMessage();
		}
		return "Could not process this document.";
	}
}
