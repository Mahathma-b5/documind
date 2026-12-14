package com.documind.ingestion;

import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.BatchPreparedStatementSetter;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class ChunkRepository {

	public static final int DIMENSIONS = 1024;

	private static final String INSERT = """
			INSERT INTO chunks (id, document_id, user_id, page_number, chunk_index, content, embedding)
			VALUES (?, ?, ?, ?, ?, ?, cast(? as vector))
			""";

	private final JdbcTemplate jdbc;

	public ChunkRepository(JdbcTemplate jdbc) {
		this.jdbc = jdbc;
	}

	public void insert(UUID documentId, UUID userId, List<ChunkPiece> pieces, List<float[]> vectors) {
		jdbc.batchUpdate(INSERT, new BatchPreparedStatementSetter() {
			@Override
			public void setValues(PreparedStatement statement, int index) throws SQLException {
				ChunkPiece piece = pieces.get(index);
				statement.setObject(1, UUID.randomUUID());
				statement.setObject(2, documentId);
				statement.setObject(3, userId);
				statement.setInt(4, piece.pageNumber());
				statement.setInt(5, piece.chunkIndex());
				statement.setString(6, piece.content());
				statement.setString(7, vectorLiteral(vectors.get(index)));
			}

			@Override
			public int getBatchSize() {
				return pieces.size();
			}
		});
	}

	public int countByDocumentId(UUID documentId) {
		Long count = jdbc.queryForObject("SELECT count(*) FROM chunks WHERE document_id = ?", Long.class, documentId);
		return count == null ? 0 : Math.toIntExact(count);
	}

	public Map<UUID, Integer> countByDocumentIds(Collection<UUID> documentIds) {
		if (documentIds == null || documentIds.isEmpty()) {
			return Map.of();
		}
		List<UUID> ids = List.copyOf(documentIds);
		String placeholders = String.join(", ", Collections.nCopies(ids.size(), "?"));
		Map<UUID, Integer> counts = new HashMap<>();
		jdbc.query("SELECT document_id, count(*) AS chunk_count FROM chunks WHERE document_id IN (" + placeholders
				+ ") GROUP BY document_id", rs -> {
					counts.put(rs.getObject("document_id", UUID.class), Math.toIntExact(rs.getLong("chunk_count")));
				}, ids.toArray());
		return counts;
	}

	public List<StoredChunk> findByDocumentId(UUID documentId) {
		return jdbc.query("""
				SELECT id, document_id, user_id, page_number, chunk_index, content
				FROM chunks
				WHERE document_id = ?
				ORDER BY chunk_index
				""", (rs, row) -> new StoredChunk(rs.getObject("id", UUID.class), rs.getObject("document_id", UUID.class),
				rs.getObject("user_id", UUID.class), rs.getInt("page_number"), rs.getInt("chunk_index"),
				rs.getString("content")), documentId);
	}

	public List<RetrievedChunk> searchReady(UUID userId, float[] query, int limit, List<UUID> documentIds) {
		String literal = vectorLiteral(query);
		boolean filtered = documentIds != null && !documentIds.isEmpty();
		String sql = """
				SELECT c.id, c.document_id, d.filename, c.page_number, c.content,
				       (c.embedding <=> cast(? as vector)) AS distance
				FROM chunks c
				JOIN documents d ON d.id = c.document_id
				WHERE c.user_id = ?
				  AND d.user_id = ?
				  AND d.status = 'READY'
				""" + (filtered ? "  AND c.document_id = ANY (?)\n" : "") + """
				ORDER BY c.embedding <=> cast(? as vector)
				LIMIT ?
				""";
		return jdbc.query(sql, statement -> {
			int index = 1;
			statement.setString(index++, literal);
			statement.setObject(index++, userId);
			statement.setObject(index++, userId);
			if (filtered) {
				statement.setArray(index++, statement.getConnection().createArrayOf("uuid", documentIds.toArray(UUID[]::new)));
			}
			statement.setString(index++, literal);
			statement.setInt(index, limit);
		}, (rs, row) -> new RetrievedChunk(rs.getObject("id", UUID.class), rs.getObject("document_id", UUID.class),
				rs.getString("filename"), rs.getInt("page_number"), rs.getString("content"), rs.getDouble("distance")));
	}

	public List<ChunkHit> search(UUID userId, float[] query, int limit) {
		String literal = vectorLiteral(query);
		return jdbc.query("""
				SELECT id, document_id, user_id, content, (embedding <=> cast(? as vector)) AS distance
				FROM chunks
				WHERE user_id = ?
				ORDER BY embedding <=> cast(? as vector)
				LIMIT ?
				""", (rs, row) -> new ChunkHit(rs.getObject("id", UUID.class), rs.getObject("document_id", UUID.class),
				rs.getObject("user_id", UUID.class), rs.getString("content"), rs.getDouble("distance")), literal, userId,
				literal, limit);
	}

	static String vectorLiteral(float[] vector) {
		StringBuilder builder = new StringBuilder(vector.length * 8);
		builder.append('[');
		for (int i = 0; i < vector.length; i++) {
			if (i > 0) {
				builder.append(',');
			}
			if (!Float.isFinite(vector[i])) {
				throw new IllegalArgumentException("embedding values must be finite");
			}
			builder.append(vector[i]);
		}
		builder.append(']');
		return builder.toString();
	}

	public record StoredChunk(UUID id, UUID documentId, UUID userId, int pageNumber, int chunkIndex, String content) {
	}

	public record ChunkHit(UUID id, UUID documentId, UUID userId, String content, double distance) {
	}

	public record RetrievedChunk(UUID id, UUID documentId, String documentName, int pageNumber, String content,
			double distance) {

		public double similarity() {
			return 1.0d - distance;
		}
	}
}
