package com.documind.document;

import java.io.IOException;
import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.RejectedExecutionException;

import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import com.documind.ingestion.ChunkRepository;
import com.documind.ingestion.IngestionProperties;
import com.documind.ingestion.IngestionService;

@Service
public class DocumentService {

	private final StoredDocumentRepository documents;

	private final ChunkRepository chunks;

	private final IngestionService ingestion;

	private final IngestionProperties properties;

	private final Clock clock;

	private final TransactionTemplate tx;

	public DocumentService(StoredDocumentRepository documents, ChunkRepository chunks, IngestionService ingestion,
			IngestionProperties properties, Clock clock, PlatformTransactionManager transactions) {
		this.documents = documents;
		this.chunks = chunks;
		this.ingestion = ingestion;
		this.properties = properties;
		this.clock = clock;
		this.tx = new TransactionTemplate(transactions);
	}

	public DocumentResponse accept(UUID userId, MultipartFile file) {
		if (file == null || file.isEmpty()) {
			throw new UnsupportedDocumentException("Choose a non-empty file.");
		}
		if (file.getSize() > properties.maxBytes()) {
			throw new UnsupportedDocumentException("File is larger than 20 MB.");
		}
		byte[] bytes = read(file);
		if (bytes.length > properties.maxBytes()) {
			throw new UnsupportedDocumentException("File is larger than 20 MB.");
		}
		String filename = FileTypes.filename(file.getOriginalFilename());
		String contentType = FileTypes.detect(bytes, filename);
		StoredDocument saved = Objects.requireNonNull(tx.execute(status -> documents.save(new StoredDocument(
				UUID.randomUUID(), userId, filename, contentType, bytes.length, clock.instant()))));
		try {
			ingestion.process(saved.getId(), userId, bytes, contentType);
		}
		catch (RejectedExecutionException ex) {
			tx.executeWithoutResult(status -> documents.markFailed(saved.getId(),
					"Too many documents are being processed. Try again shortly.", DocumentStatus.FAILED));
			throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
					"Too many documents are being processed. Try again shortly.");
		}
		return DocumentResponse.from(saved, chunks.countByDocumentId(saved.getId()));
	}

	public List<DocumentResponse> list(UUID userId) {
		List<StoredDocument> stored = documents.findByUserIdOrderByCreatedAtDesc(userId);
		Map<UUID, Integer> counts = chunks.countByDocumentIds(stored.stream().map(StoredDocument::getId).toList());
		return stored.stream()
				.map(document -> DocumentResponse.from(document, counts.getOrDefault(document.getId(), 0)))
				.toList();
	}

	public DocumentResponse get(UUID userId, UUID documentId) {
		return documents.findByIdAndUserId(documentId, userId)
				.map(document -> DocumentResponse.from(document, chunks.countByDocumentId(document.getId())))
				.orElseThrow(DocumentNotFoundException::new);
	}

	public void delete(UUID userId, UUID documentId) {
		StoredDocument document = documents.findByIdAndUserId(documentId, userId)
				.orElseThrow(DocumentNotFoundException::new);
		tx.executeWithoutResult(status -> documents.delete(document));
	}

	private static byte[] read(MultipartFile file) {
		try {
			return file.getBytes();
		}
		catch (IOException ex) {
			throw new DocumentReadException("Could not read the upload.");
		}
	}
}
