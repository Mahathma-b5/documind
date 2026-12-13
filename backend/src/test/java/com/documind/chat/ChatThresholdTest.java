package com.documind.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = "app.retrieval.min-similarity=0.99")
class ChatThresholdTest extends PostgresTestSupport {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private LocalFakeChatModel chatModel;

	@Test
	void nothingRelevantSkipsTheChatModel() throws Exception {
		Cookie owner = register("threshold@example.com");
		mockMvc.perform(multipart("/api/documents")
				.file(new MockMultipartFile("file", "notes.txt", "text/plain",
						"The warehouse code is indigo.".getBytes(StandardCharsets.UTF_8)))
				.cookie(owner))
				.andExpect(status().isAccepted());

		int before = chatModel.calls();
		mockMvc.perform(post("/api/chat").cookie(owner).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"What is the warehouse code?\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.answer").value(PromptBuilder.REFUSAL))
				.andExpect(jsonPath("$.citations.length()").value(0));
		assertThat(chatModel.calls()).isEqualTo(before);
	}

	@Test
	void streamAlsoSkipsTheChatModelWhenNothingIsRelevant() throws Exception {
		Cookie owner = register("threshold-stream@example.com");
		mockMvc.perform(multipart("/api/documents")
				.file(new MockMultipartFile("file", "notes.txt", "text/plain",
						"Another warehouse note.".getBytes(java.nio.charset.StandardCharsets.UTF_8)))
				.cookie(owner))
				.andExpect(status().isAccepted());

		int before = chatModel.calls();
		String body = SseBodies.read(mockMvc, mockMvc.perform(post("/api/chat/stream").cookie(owner)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"What is the warehouse note?\"}")));
		assertThat(chatModel.calls()).isEqualTo(before);
		assertThat(body).contains(PromptBuilder.REFUSAL);
		assertThat(body.indexOf("event:citations")).isGreaterThan(body.indexOf("event:token"));
		assertThat(body.indexOf("event:done")).isGreaterThan(body.indexOf("event:citations"));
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
