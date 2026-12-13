package com.documind.eval;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.UUID;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.core.env.Environment;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import com.documind.PostgresTestSupport;
import com.documind.chat.ChatReply;
import com.documind.chat.ChatRequest;
import com.documind.chat.ChatService;
import com.documind.chat.CitationView;
import com.documind.chat.PromptBuilder;
import com.documind.chat.RetrievalProperties;
import com.documind.document.DocumentStatus;
import com.documind.document.StoredDocument;
import com.documind.document.StoredDocumentRepository;
import com.documind.ingestion.ChunkPiece;
import com.documind.ingestion.ChunkRepository;
import com.documind.ingestion.ChunkRepository.RetrievedChunk;
import com.documind.ingestion.PageText;
import com.documind.ingestion.TextChunker;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

/**
 * Not part of CI. Run with {@code ./mvnw -Dgroups=eval -Dsurefire.excludedGroups=none test}.
 * A local-fake run writes a plumbing report and does not claim retrieval quality.
 */
@Tag("eval")
@SpringBootTest
@AutoConfigureMockMvc
class RetrievalEvalTest extends PostgresTestSupport {

	private static final int OVERLAP = 100;
	private static final int TOP_K = 5;
	private static final int PAD_WORDS = 900;
	private static final List<Integer> CHUNK_SIZES = List.of(400, 800, 1200);

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ChatService chat;

	@Autowired
	private EmbeddingModel embeddingModel;

	@Autowired
	private ChunkRepository chunks;

	@Autowired
	private StoredDocumentRepository documents;

	@Autowired
	private ObjectMapper json;

	@Autowired
	private Environment environment;

	@Autowired
	private PlatformTransactionManager transactions;

	@Autowired
	private RetrievalProperties retrievalProperties;

	@Test
	void measureRetrievalAndWriteTheReport() throws Exception {
		Path root = evalRoot();
		Question[] questions = json.readValue(root.resolve("questions.json").toFile(), Question[].class);
		List<CorpusDoc> corpus = loadCorpus(root.resolve("corpus"));
		boolean fake = Arrays.asList(environment.getActiveProfiles()).contains("local-fake");
		StringBuilder report = new StringBuilder();
		if (fake) {
			report.append("# Evaluation\n\n");
			report.append("**NOT VALID: fake embeddings, plumbing check only**\n\n");
			report.append("The numbers below are not retrieval quality. ");
			report.append("This run used the `local-fake` profile, which hashes text into vectors. ");
			report.append("Those vectors are not Titan embeddings and must not be quoted as results.\n\n");
		}
		else {
			report.append("# Evaluation\n\n");
			report.append("This run used the `bedrock` profile.\n\n");
		}
		report.append("| Field | Value |\n| --- | --- |\n");
		report.append("| Date | ").append(LocalDate.now()).append(" |\n");
		report.append("| Active profiles | ").append(String.join(", ", environment.getActiveProfiles())).append(" |\n");
		report.append("| Embedding model | ").append(modelId("spring.ai.bedrock.titan.embedding.model", fake)).append(" |\n");
		report.append("| Chat model | ").append(modelId("spring.ai.bedrock.converse.chat.options.model", fake)).append(" |\n");
		report.append("| Chunk overlap | ").append(OVERLAP).append(" words |\n");
		report.append("| Timed retrieval k | ").append(TOP_K).append(" |\n");
		report.append("| Questions | ").append(questions.length).append(" |\n");
		report.append("| Minimum similarity during this run | ").append(retrievalProperties.minSimilarity()).append(" |\n\n");
		report.append(fake ? "## Plumbing output (not results)\n\n" : "## Results\n\n");
		for (int size : CHUNK_SIZES) {
			Run run = evaluate(size, corpus, questions);
			report.append("### Chunk size ").append(size).append(" words\n\n");
			report.append("| Metric | Value |\n| --- | --- |\n");
			report.append("| Chunks stored | ").append(run.chunkCount).append(" |\n");
			report.append("| Hit rate at k=1 | ").append(formatRate(run.hit1, run.answerable)).append(" |\n");
			report.append("| Hit rate at k=3 | ").append(formatRate(run.hit3, run.answerable)).append(" |\n");
			report.append("| Hit rate at k=5 | ").append(formatRate(run.hit5, run.answerable)).append(" |\n");
			report.append("| Retrieval latency p50 | ").append(percentile(run.retrievalMs, 50)).append(" ms |\n");
			report.append("| Retrieval latency p95 | ").append(percentile(run.retrievalMs, 95)).append(" ms |\n");
			report.append("| End-to-end latency p50 | ").append(percentile(run.endToEndMs, 50)).append(" ms |\n");
			report.append("| End-to-end latency p95 | ").append(percentile(run.endToEndMs, 95)).append(" ms |\n");
			report.append("| Citation accuracy | ").append(formatRate(run.citationHits, run.answerable)).append(" |\n");
			report.append("| Refusal rate on unanswerable questions | ").append(formatRate(run.refusals, run.unanswerable)).append(" |\n\n");
		}
		report.append("## Re-run with Bedrock\n\n");
		report.append("1. Set `SPRING_PROFILES_ACTIVE=bedrock`. Do not also enable `local-fake`.\n");
		report.append("2. Leave credentials on the default AWS chain. Set `AWS_REGION` and, if needed, `BEDROCK_CHAT_MODEL`.\n");
		report.append("3. Delete any documents previously uploaded under `local-fake` and upload them again. ");
		report.append("Fake vectors and Titan vectors are not comparable, so mixed rows make search meaningless.\n");
		report.append("4. From `backend`, run `./mvnw -Dgroups=eval -Dsurefire.excludedGroups=none test`.\n");
		report.append("5. This test rewrites `docs/evaluation.md`. A Bedrock run is the only run that may be described as a result.\n");
		Path output = root.getParent().resolve("evaluation.md");
		Files.writeString(output, report.toString());
	}

	private Run evaluate(int chunkSize, List<CorpusDoc> corpus, Question[] questions) throws Exception {
		Cookie cookie = register("eval-" + chunkSize + "-" + UUID.randomUUID() + "@example.com");
		String me = mockMvc.perform(get("/api/auth/me").cookie(cookie)).andExpect(status().isOk()).andReturn().getResponse()
				.getContentAsString();
		UUID userId = UUID.fromString(JsonPath.read(me, "$.id"));
		TextChunker chunker = new TextChunker(chunkSize, OVERLAP);
		int stored = 0;
		TransactionTemplate tx = new TransactionTemplate(transactions);
		for (CorpusDoc doc : corpus) {
			List<ChunkPiece> pieces = chunker.split(doc.pages);
			List<float[]> vectors = new ArrayList<>();
			for (ChunkPiece piece : pieces) {
				vectors.add(embeddingModel.embed(piece.content()));
			}
			UUID documentId = UUID.randomUUID();
			tx.executeWithoutResult(status -> {
				documents.save(new StoredDocument(documentId, userId, doc.filename, "text/plain", doc.bytes, Instant.now()));
				documents.markReady(documentId, doc.pages.size(), DocumentStatus.READY);
				chunks.insert(documentId, userId, pieces, vectors);
			});
			stored += pieces.size();
		}
		Run run = new Run(stored);
		for (Question question : questions) {
			long retrievalStart = System.nanoTime();
			float[] vector = embeddingModel.embed(question.question);
			List<RetrievedChunk> hits = chunks.searchReady(userId, vector, TOP_K, List.of()).stream()
					.filter(hit -> hit.similarity() >= retrievalProperties.minSimilarity())
					.toList();
			run.retrievalMs.add(millis(retrievalStart));
			if (question.answerable) {
				run.answerable++;
				if (hit(hits, question, 1)) {
					run.hit1++;
				}
				if (hit(hits, question, 3)) {
					run.hit3++;
				}
				if (hit(hits, question, 5)) {
					run.hit5++;
				}
			}
			else {
				run.unanswerable++;
			}
			long answerStart = System.nanoTime();
			ChatReply reply = chat.ask(userId, new ChatRequest(question.question, null, null));
			run.endToEndMs.add(millis(answerStart));
			if (question.answerable && citationsMatch(reply.citations(), question)) {
				run.citationHits++;
			}
			if (!question.answerable && PromptBuilder.REFUSAL.equals(reply.answer())) {
				run.refusals++;
			}
		}
		return run;
	}

	private static boolean hit(List<RetrievedChunk> hits, Question question, int k) {
		return hits.stream().limit(k)
				.anyMatch(chunk -> question.document.equals(chunk.documentName()) && question.pages.contains(chunk.pageNumber()));
	}

	private static boolean citationsMatch(List<CitationView> citations, Question question) {
		if (citations.isEmpty()) {
			return false;
		}
		return citations.stream()
				.allMatch(citation -> question.document.equals(citation.documentName()) && question.pages.contains(citation.pageNumber()));
	}

	private static long millis(long startedNanos) {
		return (System.nanoTime() - startedNanos) / 1_000_000L;
	}

	private static long percentile(List<Long> samples, int percent) {
		List<Long> sorted = new ArrayList<>(samples);
		sorted.sort(Comparator.naturalOrder());
		int index = (int) Math.ceil(percent / 100.0 * sorted.size()) - 1;
		if (index < 0) {
			index = 0;
		}
		if (index >= sorted.size()) {
			index = sorted.size() - 1;
		}
		return sorted.get(index);
	}

	private static String formatRate(int numerator, int denominator) {
		if (denominator == 0) {
			return "not yet measured";
		}
		return numerator + "/" + denominator;
	}

	private String modelId(String property, boolean fake) {
		if (fake) {
			return "local-fake (not a Bedrock model)";
		}
		String value = environment.getProperty(property);
		return value == null || value.isBlank() ? "not yet measured" : value;
	}

	private List<CorpusDoc> loadCorpus(Path corpus) throws Exception {
		List<CorpusDoc> docs = new ArrayList<>();
		try (var files = Files.list(corpus)) {
			for (Path file : files.filter(path -> path.getFileName().toString().endsWith(".txt")).sorted().toList()) {
				String raw = Files.readString(file);
				List<PageText> pages = new ArrayList<>();
				String[] parts = raw.split("\\n---\\n");
				int number = 1;
				for (String part : parts) {
					pages.add(new PageText(number, pad(part)));
					number++;
				}
				docs.add(new CorpusDoc(file.getFileName().toString(), pages, Files.size(file)));
			}
		}
		if (docs.isEmpty()) {
			throw new IllegalStateException("No corpus files in " + corpus);
		}
		return docs;
	}

	private static String pad(String text) {
		StringBuilder builder = new StringBuilder(text.trim());
		int words = builder.toString().isEmpty() ? 0 : builder.toString().split("\\s+").length;
		while (words < PAD_WORDS) {
			builder.append(" padding");
			words++;
		}
		return builder.toString();
	}

	private Path evalRoot() {
		Path direct = Path.of("docs", "eval");
		if (Files.isDirectory(direct)) {
			return direct;
		}
		Path sibling = Path.of("..", "docs", "eval");
		if (Files.isDirectory(sibling)) {
			return sibling;
		}
		throw new IllegalStateException("docs/eval was not found");
	}

	private Cookie register(String email) throws Exception {
		var result = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"correct-horse\"}"))
				.andExpect(status().isCreated())
				.andReturn();
		String header = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
		int equals = header.indexOf('=');
		int semicolon = header.indexOf(';');
		return new Cookie("documind_access", header.substring(equals + 1, semicolon));
	}

	private static final class Run {
		private final int chunkCount;
		private int answerable;
		private int unanswerable;
		private int hit1;
		private int hit3;
		private int hit5;
		private int citationHits;
		private int refusals;
		private final List<Long> retrievalMs = new ArrayList<>();
		private final List<Long> endToEndMs = new ArrayList<>();

		private Run(int chunkCount) {
			this.chunkCount = chunkCount;
		}
	}

	private record Question(String id, String question, String document, List<Integer> pages, boolean answerable) {
	}

	private record CorpusDoc(String filename, List<PageText> pages, long bytes) {
	}
}
