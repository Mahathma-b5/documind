package com.documind.chat;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;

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
import com.jayway.jsonpath.JsonPath;

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
class ChatStreamTest extends PostgresTestSupport {

	@Autowired
	private MockMvc mockMvc;

	@Autowired
	private LocalFakeChatModel chatModel;

	@Test
	void streamSendsTokensThenCitationsThenDoneAndPersists() throws Exception {
		Cookie owner = register("stream-owner@example.com");
		upload(owner, "The stream token is cobalt.");

		String body = SseBodies.read(mockMvc, mockMvc.perform(post("/api/chat/stream").cookie(owner)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"What is the stream token?\"}")));

		int tokens = body.indexOf("event:token");
		int citations = body.indexOf("event:citations");
		int done = body.indexOf("event:done");
		assertThat(tokens).isGreaterThanOrEqualTo(0);
		assertThat(citations).isGreaterThan(tokens);
		assertThat(done).isGreaterThan(citations);
		assertThat(body).contains("cobalt");

		String messageId = body.substring(body.indexOf("\"messageId\":\"") + "\"messageId\":\"".length());
		messageId = messageId.substring(0, messageId.indexOf('"'));
		String conversationBody = mockMvc.perform(get("/api/conversations").cookie(owner))
				.andExpect(status().isOk())
				.andReturn()
				.getResponse()
				.getContentAsString();
		String conversationId = JsonPath.read(conversationBody, "$[0].id");
		mockMvc.perform(get("/api/conversations/" + conversationId).cookie(owner))
				.andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.messages[1].id").value(messageId))
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.messages[1].content")
						.value(org.hamcrest.Matchers.containsString("[1]")))
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.messages[1].content")
						.value(org.hamcrest.Matchers.not(org.hamcrest.Matchers.containsString("[99]"))));
	}

	@Test
	void streamErrorDoesNotPersistTheAnswer() throws Exception {
		Cookie owner = register("stream-error@example.com");
		upload(owner, "This text should not be required.");
		chatModel.failNextStream();

		String body = SseBodies.read(mockMvc, mockMvc.perform(post("/api/chat/stream").cookie(owner)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"Tell me something\"}")));

		assertThat(body).contains("event:error");
		assertThat(body).contains(ChatService.STREAM_ERROR);
		assertThat(body).doesNotContain("model failure");
		mockMvc.perform(get("/api/conversations").cookie(owner))
				.andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath("$.length()").value(0));
	}

	private String upload(Cookie cookie, String text) throws Exception {
		MvcResult result = mockMvc.perform(multipart("/api/documents")
				.file(new MockMultipartFile("file", "notes.txt", "text/plain", text.getBytes(StandardCharsets.UTF_8)))
				.cookie(cookie))
				.andExpect(status().isAccepted())
				.andReturn();
		return JsonPath.read(result.getResponse().getContentAsString(), "$.id");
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
