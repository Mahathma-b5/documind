package com.documind.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.documind.PostgresTestSupport;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.Cookie;

@SpringBootTest
@AutoConfigureMockMvc
class AuthIntegrationTest extends PostgresTestSupport {

	@Autowired
	private MockMvc mockMvc;

	@Test
	void registerStoresALowercaseEmailAndSetsAnHttpOnlyCookie() throws Exception {
		MvcResult result = mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body("Test@Example.com", "correct-horse")))
				.andExpect(status().isCreated())
				.andExpect(jsonPath("$.email").value("test@example.com"))
				.andExpect(jsonPath("$.id").isNotEmpty())
				.andExpect(jsonPath("$.password").doesNotExist())
				.andReturn();

		String setCookie = setCookie(result);
		assertThat(setCookie).contains("HttpOnly", "SameSite=Lax").doesNotContain("Secure");

		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body("test@example.com", "correct-horse")))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("test@example.com"))
				.andExpect(header().exists(HttpHeaders.SET_COOKIE));
	}

	@Test
	void duplicateRegisterReturns409() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body("taken@example.com", "correct-horse")))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body("Taken@Example.com", "another-password")))
				.andExpect(status().isConflict())
				.andExpect(jsonPath("$.status").value(409))
				.andExpect(jsonPath("$.message").value("An account with that email already exists"));
	}

	@Test
	void loginFailureUsesTheSameMessageForAnUnknownEmailAndAWrongPassword() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body("known@example.com", "correct-horse")))
				.andExpect(status().isCreated());

		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body("missing@example.com", "correct-horse")))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("Invalid email or password"));

		mockMvc.perform(post("/api/auth/login")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body("known@example.com", "wrong-password")))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("Invalid email or password"));
	}

	@Test
	void protectedEndpointRequiresTheCookie() throws Exception {
		mockMvc.perform(get("/api/auth/me"))
				.andExpect(status().isUnauthorized())
				.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
				.andExpect(jsonPath("$.status").value(401))
				.andExpect(jsonPath("$.message").value("Authentication required"));

		MvcResult registered = mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body("member@example.com", "correct-horse")))
				.andExpect(status().isCreated())
				.andReturn();

		mockMvc.perform(get("/api/auth/me").cookie(accessCookie(registered)))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.email").value("member@example.com"));
	}

	@Test
	void expiredTokenIsRejected() throws Exception {
		SecretKey key = Keys.hmacShaKeyFor(JWT_SECRET.getBytes(StandardCharsets.UTF_8));
		String token = Jwts.builder()
				.subject(UUID.randomUUID().toString())
				.expiration(Date.from(Instant.now().minusSeconds(120)))
				.signWith(key, Jwts.SIG.HS256)
				.compact();

		mockMvc.perform(get("/api/auth/me").cookie(new Cookie("documind_access", token)))
				.andExpect(status().isUnauthorized())
				.andExpect(jsonPath("$.message").value("Authentication required"));
	}

	@Test
	void cookieIsSecureOffLocalhostAndLogoutClearsIt() throws Exception {
		MvcResult registered = mockMvc.perform(post("/api/auth/register")
				.with(request -> {
					request.setServerName("example.com");
					return request;
				})
				.contentType(MediaType.APPLICATION_JSON)
				.content(body("secure@example.com", "correct-horse")))
				.andExpect(status().isCreated())
				.andReturn();
		assertThat(setCookie(registered)).contains("Secure", "HttpOnly", "SameSite=Lax");

		mockMvc.perform(post("/api/auth/logout").cookie(accessCookie(registered)))
				.andExpect(status().isNoContent())
				.andExpect(header().string(HttpHeaders.SET_COOKIE, org.hamcrest.Matchers.containsString("Max-Age=0")));
	}

	@Test
	void shortPasswordIsRejected() throws Exception {
		mockMvc.perform(post("/api/auth/register")
				.contentType(MediaType.APPLICATION_JSON)
				.content(body("short@example.com", "short")))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.status").value(400))
				.andExpect(jsonPath("$.fields.password").isNotEmpty());
	}

	@Test
	void healthStaysPublic() throws Exception {
		mockMvc.perform(get("/api/health"))
				.andExpect(status().isOk())
				.andExpect(jsonPath("$.status").value("ok"));
	}

	private static String body(String email, String password) {
		return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
	}

	private static String setCookie(MvcResult result) {
		String header = result.getResponse().getHeader(HttpHeaders.SET_COOKIE);
		assertThat(header).isNotNull();
		return header;
	}

	private static Cookie accessCookie(MvcResult result) {
		String header = setCookie(result);
		int equals = header.indexOf('=');
		int semicolon = header.indexOf(';');
		return new Cookie("documind_access", header.substring(equals + 1, semicolon));
	}
}
