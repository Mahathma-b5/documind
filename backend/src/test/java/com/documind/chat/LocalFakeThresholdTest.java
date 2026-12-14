package com.documind.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.documind.PostgresTestSupport;
import com.documind.ingestion.LocalFakeEmbeddingModel;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.retrieval.min-similarity=0.06")
class LocalFakeThresholdTest extends PostgresTestSupport {

	private static final String CAPSTONE_BULLET = "Built DocuMind so people can ask questions about uploaded documents";

	private static final String CAPSTONE_CITATION = "Citations name the file and the page";

	private static final String AICTE_WORK = "Worked on reviews of technical education programs";

	private static final String AICTE_WORKSHOP = "Coordinated workshops for college faculty";

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private LocalFakeChatModel chatModel;

	@Test
	void capstoneQuestionRetrievesAndQuotesTheBullets() throws Exception {
		Cookie owner = register("threshold-capstone@example.com");
		upload(owner);

		String answer = ask(owner, "What is the capstone project about?");

		assertThat(answer).contains(CAPSTONE_BULLET);
		assertThat(answer).contains(CAPSTONE_CITATION);
		assertThat(answer).doesNotContain(AICTE_WORKSHOP);
		assertThat(answer).isNotEqualTo(PromptBuilder.REFUSAL);
	}

	@Test
	void aicteQuestionRetrievesAndQuotesTheBullets() throws Exception {
		Cookie owner = register("threshold-aicte@example.com");
		upload(owner);

		String answer = ask(owner, "What did he work on at AICTE?");

		assertThat(answer).contains(AICTE_WORK);
		assertThat(answer).contains(AICTE_WORKSHOP);
		assertThat(answer).doesNotContain("DocuMind");
		assertThat(answer).isNotEqualTo(PromptBuilder.REFUSAL);
	}

	@Test
	void favoriteFoodIsRefused() throws Exception {
		Cookie owner = register("threshold-food@example.com");
		upload(owner);

		int before = chatModel.calls();
		mockMvc.perform(post("/api/chat").cookie(owner).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"What is his favorite food?\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.answer").value(PromptBuilder.REFUSAL))
				.andExpect(jsonPath("$.citations.length()").value(0));
		assertThat(chatModel.calls()).isEqualTo(before);
		assertThat(LocalFakeEmbeddingModel.MIN_SIMILARITY).isEqualTo(0.06d);
	}

	private String ask(Cookie owner, String question) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/chat").cookie(owner).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"" + question + "\"}"))
				.andExpect(status().isOk())
				.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.answer");
	}

	private void upload(Cookie cookie) throws Exception {
		byte[] body = resume();
		MvcResult result = mockMvc.perform(multipart("/api/documents")
				.file(new MockMultipartFile("file", "resume.txt", "text/plain", body))
				.cookie(cookie))
				.andExpect(status().isAccepted())
				.andReturn();
		String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/documents/" + id)
				.cookie(cookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("READY"));
	}

	private static byte[] resume() throws IOException {
		try (var in = LocalFakeThresholdTest.class.getResourceAsStream("/local-fake-resume.txt")) {
			return in.readAllBytes();
		}
	}

	private Cookie register(String email) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/register").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"correct-horse\"}"))
				.andExpect(status().isCreated())
				.andReturn();
		String header = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
		int equals = header.indexOf('=');
		int semicolon = header.indexOf(';');
		return new Cookie("documind_access", header.substring(equals + 1, semicolon));
	}
}
