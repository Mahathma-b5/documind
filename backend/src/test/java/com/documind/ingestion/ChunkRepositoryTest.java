package com.documind.ingestion;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.documind.PostgresTestSupport;
import com.documind.document.StoredDocument;
import com.documind.document.StoredDocumentRepository;
import com.documind.ingestion.ChunkRepository.ChunkHit;
import com.documind.user.UserAccount;
import com.documind.user.UserRepository;

@SpringBootTest
class ChunkRepositoryTest extends PostgresTestSupport {

	@Autowired
	private UserRepository users;

	@Autowired
	private StoredDocumentRepository documents;

	@Autowired
	private ChunkRepository chunks;

	@Test
	void similaritySearchReturnsOnlyTheRequestedUser() {
		UUID userA = saveUser("vector-a@example.com");
		UUID userB = saveUser("vector-b@example.com");
		UUID documentA = saveDocument(userA, "a.txt");
		UUID documentB = saveDocument(userB, "b.txt");
		float[] close = unit(0);
		float[] far = unit(1);
		chunks.insert(documentA, userA, List.of(new ChunkPiece(1, 0, "close"), new ChunkPiece(1, 1, "far")),
				List.of(close, far));
		chunks.insert(documentB, userB, List.of(new ChunkPiece(1, 0, "other user")), List.of(close));

		List<ChunkHit> hits = chunks.search(userA, close, 5);

		assertThat(hits).extracting(ChunkHit::userId).containsOnly(userA);
		assertThat(hits).extracting(ChunkHit::content).containsExactly("close", "far");
		assertThat(hits.get(0).distance()).isLessThan(hits.get(1).distance());
		assertThat(chunks.search(userB, close, 5)).extracting(ChunkHit::content).containsExactly("other user");
	}

	private UUID saveUser(String email) {
		return users.save(new UserAccount(UUID.randomUUID(), email, "hash", Instant.now())).getId();
	}

	private UUID saveDocument(UUID userId, String filename) {
		return documents.save(new StoredDocument(UUID.randomUUID(), userId, filename, "text/plain", 4, Instant.now()))
				.getId();
	}

	private static float[] unit(int hotIndex) {
		float[] vector = new float[ChunkRepository.DIMENSIONS];
		vector[hotIndex] = 1f;
		return vector;
	}
}
