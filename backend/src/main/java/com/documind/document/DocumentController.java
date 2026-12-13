package com.documind.document;

import java.util.List;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {

	private final DocumentService documents;

	public DocumentController(DocumentService documents) {
		this.documents = documents;
	}

	@PostMapping(consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	ResponseEntity<DocumentResponse> upload(@AuthenticationPrincipal UUID userId, @RequestParam("file") MultipartFile file) {
		requireUser(userId);
		return ResponseEntity.accepted().body(documents.accept(userId, file));
	}

	@GetMapping
	List<DocumentResponse> list(@AuthenticationPrincipal UUID userId) {
		requireUser(userId);
		return documents.list(userId);
	}

	@GetMapping("/{id}")
	DocumentResponse get(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
		requireUser(userId);
		return documents.get(userId, id);
	}

	@DeleteMapping("/{id}")
	ResponseEntity<Void> delete(@AuthenticationPrincipal UUID userId, @PathVariable UUID id) {
		requireUser(userId);
		documents.delete(userId, id);
		return ResponseEntity.noContent().build();
	}

	private static void requireUser(UUID userId) {
		if (userId == null) {
			throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required");
		}
	}
}
