package com.documind.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.util.UUID;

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
import com.documind.ingestion.LocalFakeEmbeddingModel;
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
class ChatIntegrationTest extends PostgresTestSupport {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private LocalFakeChatModel chatModel;

	@Autowired
	private LocalFakeEmbeddingModel embeddingModel;

	@Test
	void answerQuotesTheOwnersChunkAndPersistsAConversation() throws Exception {
		Cookie owner = register("chat-owner@example.com");
		String documentId = upload(owner, "The secret color is ultramarine.");

		MvcResult reply = mockMvc.perform(post("/api/chat").cookie(owner).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"What is the secret color?\",\"documentIds\":[\"" + documentId + "\"]}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("ultramarine")))
				.andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("[1]")))
				.andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("[99]"))))
				.andExpect(jsonPath("$.citations[0].documentId").value(documentId))
				.andExpect(jsonPath("$.citations[0].documentName").value("notes.txt"))
				.andExpect(jsonPath("$.citations[0].pageNumber").value(1))
				.andExpect(jsonPath("$.citations[0].index").value(1))
				.andExpect(jsonPath("$.citations.length()").value(1))
				.andReturn();

		String conversationId = JsonPath.read(reply.getResponse().getContentAsString(), "$.conversationId");
		assertThat(reply.getResponse().getContentAsString()).contains("latencyMs");

		mockMvc.perform(post("/api/chat").cookie(owner).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"Say it again\",\"conversationId\":\"" + conversationId + "\"}"))
				.andExpect(status().isOk());
		assertThat(chatModel.lastPrompt()).contains("What is the secret color?");
		assertThat(embeddingModel.lastEmbedded()).isEqualTo("Say it again");

		mockMvc.perform(get("/api/conversations").cookie(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$[0].id").value(conversationId));
		mockMvc.perform(get("/api/conversations/" + conversationId).cookie(owner))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.messages.length()").value(4))
				.andExpect(jsonPath("$.messages[1].citations[0].documentId").value(documentId));
	}

	@Test
	void anotherUsersDocumentsAreNeverRetrieved() throws Exception {
		Cookie owner = register("chat-a@example.com");
		Cookie other = register("chat-b@example.com");
		String documentId = upload(owner, "Owner-only token zephyr-marble.");

		mockMvc.perform(post("/api/chat").cookie(other).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"What is the token?\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.answer").value(PromptBuilder.REFUSAL))
				.andExpect(jsonPath("$.citations.length()").value(0));

		mockMvc.perform(post("/api/chat").cookie(other).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"What is the token?\",\"documentIds\":[\"" + documentId + "\"]}"))
				.andExpect(status().isNotFound())
				.andExpect(jsonPath("$.message").value("Document not found"));

		mockMvc.perform(post("/api/chat").cookie(owner).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"What is the token?\"}"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.answer").value(org.hamcrest.Matchers.containsString("zephyr-marble")));
	}

	@Test
	void conversationCrudIsScopedToTheOwner() throws Exception {
		Cookie owner = register("chat-crud@example.com");
		Cookie other = register("chat-intruder@example.com");
		upload(owner, "A short note about rivers.");
		MvcResult reply = mockMvc.perform(post("/api/chat").cookie(owner).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"What is the note about?\"}"))
				.andExpect(status().isOk())
				.andReturn();
		String conversationId = JsonPath.read(reply.getResponse().getContentAsString(), "$.conversationId");

		mockMvc.perform(get("/api/conversations/" + conversationId).cookie(other)).andExpect(status().isNotFound());
		mockMvc.perform(delete("/api/conversations/" + conversationId).cookie(other)).andExpect(status().isNotFound());
		mockMvc.perform(get("/api/conversations").cookie(other)).andExpect(status().isOk()).andExpect(jsonPath("$.length()").value(0));
		mockMvc.perform(post("/api/chat").cookie(other).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"follow up\",\"conversationId\":\"" + conversationId + "\"}"))
				.andExpect(status().isNotFound());

		mockMvc.perform(delete("/api/conversations/" + conversationId).cookie(owner)).andExpect(status().isNoContent());
		mockMvc.perform(get("/api/conversations/" + conversationId).cookie(owner)).andExpect(status().isNotFound());
	}

	private String upload(Cookie cookie, String text) throws Exception {
		MvcResult result = mockMvc.perform(multipart("/api/documents")
				.file(new MockMultipartFile("file", "notes.txt", "text/plain", text.getBytes(StandardCharsets.UTF_8)))
				.cookie(cookie))
				.andExpect(status().isAccepted())
				.andReturn();
		String id = JsonPath.read(result.getResponse().getContentAsString(), "$.id");
		mockMvc.perform(get("/api/documents/" + id).cookie(cookie))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("READY"));
		return id;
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
