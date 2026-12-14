package com.documind.document;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.ByteArrayOutputStream;
import java.nio.charset.StandardCharsets;
import java.util.UUID;

import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.apache.pdfbox.pdmodel.PDPageContentStream;
import org.apache.pdfbox.pdmodel.font.PDType1Font;
import org.apache.pdfbox.pdmodel.font.Standard14Fonts;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.documind.PostgresTestSupport;
import com.documind.ingestion.ChunkRepository;
import com.documind.ingestion.ChunkRepository.StoredChunk;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
class DocumentIngestionTest extends PostgresTestSupport {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private ChunkRepository chunks;

	@Test
	void uploadBecomesReadyAndStoresChunksForThatUser() throws Exception {
		Cookie owner = register("owner@example.com");
		UUID ownerId = UUID.fromString(JsonPath.read(mockMvc.perform(get("/api/auth/me").cookie(owner))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString(), "$.id"));

		String id = upload(owner, "notes.txt", "text/plain", "DocuMind stores extracted chunks".getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(get("/api/documents/" + id).cookie(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("READY"))
				.andExpect(jsonPath("$.pageCount").value(1))
				.andExpect(jsonPath("$.chunkCount").value(1))
				.andExpect(jsonPath("$.contentType").value("text/plain"));

		mockMvc.perform(get("/api/documents").cookie(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(id))
				.andExpect(jsonPath("$[0].chunkCount").value(1));

		assertThat(chunks.findByDocumentId(UUID.fromString(id))).singleElement()
				.satisfies(chunk -> {
					assertThat(chunk.userId()).isEqualTo(ownerId);
					assertThat(chunk.content()).contains("extracted chunks");
					assertThat(chunk.pageNumber()).isEqualTo(1);
				});
	}

	@Test
	void markdownAndPdfAreAcceptedByContent() throws Exception {
		Cookie owner = register("formats@example.com");

		String markdownId = upload(owner, "notes.md", "application/octet-stream",
				"# Notes\n\nA markdown page".getBytes(StandardCharsets.UTF_8));
		mockMvc.perform(get("/api/documents/" + markdownId).cookie(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("READY"))
				.andExpect(jsonPath("$.contentType").value("text/markdown"));

		String pdfId = upload(owner, "scan.txt", "text/plain", pdf("Extracted page text"));
		mockMvc.perform(get("/api/documents/" + pdfId).cookie(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("READY"))
				.andExpect(jsonPath("$.contentType").value("application/pdf"));
		assertThat(chunks.findByDocumentId(UUID.fromString(pdfId))).extracting(StoredChunk::content)
				.anyMatch(content -> content.contains("Extracted page text"));
	}

	@Test
	void anotherUserCannotSeeOrDeleteTheDocument() throws Exception {
		Cookie owner = register("alice@example.com");
		Cookie other = register("bob@example.com");
		String id = upload(owner, "secret.txt", "text/plain", "only alice".getBytes(StandardCharsets.UTF_8));

		mockMvc.perform(get("/api/documents").cookie(other))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(get("/api/documents/" + id).cookie(other))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Document not found"));
		mockMvc.perform(delete("/api/documents/" + id).cookie(other))
				.andExpect(status().isNotFound());

		mockMvc.perform(get("/api/documents/" + id).cookie(owner)).andExpect(status().isOk());
		assertThat(chunks.findByDocumentId(UUID.fromString(id))).isNotEmpty();
	}

	@Test
	void deleteRemovesChunks() throws Exception {
		Cookie owner = register("deleter@example.com");
		String id = upload(owner, "gone.txt", "text/plain", "delete me".getBytes(StandardCharsets.UTF_8));
		assertThat(chunks.findByDocumentId(UUID.fromString(id))).isNotEmpty();

		mockMvc.perform(delete("/api/documents/" + id).cookie(owner)).andExpect(status().isNoContent());

		mockMvc.perform(get("/api/documents/" + id).cookie(owner)).andExpect(status().isNotFound());
		assertThat(chunks.findByDocumentId(UUID.fromString(id))).isEmpty();
	}

	@Test
	void oversizedAndWrongTypeFilesAreRejected() throws Exception {
		Cookie owner = register("reject@example.com");
		byte[] tooBig = new byte[(20 * 1024 * 1024) + 1];
		tooBig[0] = 'a';

		mockMvc.perform(multipart("/api/documents").file(new MockMultipartFile("file", "big.txt", "text/plain", tooBig))
				.cookie(owner))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("File is larger than 20 MB."));

		byte[] binary = new byte[] { 0, 1, 2, 3, 4 };
		mockMvc.perform(multipart("/api/documents")
				.file(new MockMultipartFile("file", "notes.txt", "text/plain", binary)).cookie(owner))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.message").value("Upload a PDF, text, or Markdown file."));
	}

	@Test
	void scannedPdfFailsWithAClearMessage() throws Exception {
		Cookie owner = register("scan@example.com");
		String id = upload(owner, "blank.pdf", "application/pdf", pdf(null));

		mockMvc.perform(get("/api/documents/" + id).cookie(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("FAILED"))
				.andExpect(jsonPath("$.chunkCount").value(0))
				.andExpect(jsonPath("$.errorMessage")
						.value("This PDF has no extractable text. Scanned documents are not supported."));
		assertThat(chunks.findByDocumentId(UUID.fromString(id))).isEmpty();
	}

	private String upload(Cookie cookie, String filename, String contentType, byte[] bytes) throws Exception {
		MvcResult result = mockMvc.perform(multipart("/api/documents")
				.file(new MockMultipartFile("file", filename, contentType, bytes)).cookie(cookie))
				.andExpect(status().isAccepted())
				.andExpect(jsonPath("$.status").value("PROCESSING"))
				.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
	}

	private Cookie register(String email) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"correct-horse\"}"))
				.andExpect(status().isCreated())
				.andReturn();
		String header = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
		assertThat(header).isNotNull();
		int equals = header.indexOf('=');
		int semicolon = header.indexOf(';');
		return new Cookie("documind_access", header.substring(equals + 1, semicolon));
	}

	private static byte[] pdf(String text) throws Exception {
		try (PDDocument document = new PDDocument(); ByteArrayOutputStream out = new ByteArrayOutputStream()) {
			PDPage page = new PDPage();
			document.addPage(page);
			if (text != null) {
				try (PDPageContentStream stream = new PDPageContentStream(document, page)) {
					stream.beginText();
					stream.setFont(new PDType1Font(Standard14Fonts.FontName.HELVETICA), 12);
					stream.newLineAtOffset(50, 700);
					stream.showText(text);
					stream.endText();
				}
			}
			document.save(out);
			return out.toByteArray();
		}
	}
}
