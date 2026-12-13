package com.documind.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;

import com.documind.PostgresTestSupport;

@SpringBootTest
class UserRepositoryTest extends PostgresTestSupport {

	@Autowired
	private UserRepository users;

	@Test
	void savesAndFindsByEmail() {
		UUID id = UUID.randomUUID();
		users.saveAndFlush(new UserAccount(id, "ada@example.com", "hash", Instant.parse("2026-01-01T00:00:00Z")));

		UserAccount found = users.findByEmail("ada@example.com").orElseThrow();

		assertThat(found.getId()).isEqualTo(id);
		assertThat(found.getPasswordHash()).isEqualTo("hash");
		assertThat(found.getCreatedAt()).isEqualTo(Instant.parse("2026-01-01T00:00:00Z"));
	}

	@Test
	void rejectsADuplicateEmail() {
		users.saveAndFlush(new UserAccount(UUID.randomUUID(), "dup@example.com", "hash", Instant.now()));

		assertThatThrownBy(() -> users.saveAndFlush(
				new UserAccount(UUID.randomUUID(), "dup@example.com", "hash", Instant.now())))
				.isInstanceOf(DataIntegrityViolationException.class);
	}
}
