package com.documind.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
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

import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = { "app.rate-limit.login-per-minute=2", "app.rate-limit.chat-per-minute=1" })
class RateLimitTest extends PostgresTestSupport {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void loginReturns429WithRetryAfter() throws Exception {
		register("limit-login@example.com");
		login("limit-login@example.com");
		login("limit-login@example.com");
		mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"limit-login@example.com\",\"password\":\"correct-horse\"}"))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"))
				.andExpect(jsonPath("$.message").value("Too many requests. Try again later."));
	}

	@Test
	void chatReturns429WithRetryAfter() throws Exception {
		Cookie cookie = register("limit-chat@example.com");
		mockMvc.perform(multipart("/api/documents")
				.file(new MockMultipartFile("file", "notes.txt", "text/plain", "A short note.".getBytes(StandardCharsets.UTF_8)))
				.cookie(cookie))
				.andExpect(status().isAccepted());
		mockMvc.perform(post("/api/chat").cookie(cookie).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"What is the note?\"}"))
				.andExpect(status().isOk());
		mockMvc.perform(post("/api/chat").cookie(cookie).contentType(MediaType.APPLICATION_JSON)
				.content("{\"question\":\"Again?\"}"))
				.andExpect(status().isTooManyRequests())
				.andExpect(header().exists("Retry-After"));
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

	private void login(String email) throws Exception {
		mockMvc.perform(post("/api/auth/login").contentType(MediaType.APPLICATION_JSON)
				.content("{\"email\":\"" + email + "\",\"password\":\"correct-horse\"}"))
				.andExpect(status().isOk());
	}
}
