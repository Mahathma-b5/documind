package com.documind.document;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

public interface StoredDocumentRepository extends JpaRepository<StoredDocument, UUID> {

	List<StoredDocument> findByUserIdOrderByCreatedAtDesc(UUID userId);

	Optional<StoredDocument> findByIdAndUserId(UUID id, UUID userId);

	long countByUserIdAndStatusAndIdIn(UUID userId, DocumentStatus status, Collection<UUID> ids);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update StoredDocument d
			set d.status = :status, d.pageCount = :pageCount, d.errorMessage = null
			where d.id = :id
			""")
	int markReady(@Param("id") UUID id, @Param("pageCount") int pageCount, @Param("status") DocumentStatus status);

	@Modifying(clearAutomatically = true, flushAutomatically = true)
	@Query("""
			update StoredDocument d
			set d.status = :status, d.errorMessage = :message
			where d.id = :id
			""")
	int markFailed(@Param("id") UUID id, @Param("message") String message, @Param("status") DocumentStatus status);
}
