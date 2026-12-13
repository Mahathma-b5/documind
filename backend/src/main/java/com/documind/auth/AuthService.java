package com.documind.auth;

import java.time.Clock;
import java.util.Locale;
import java.util.UUID;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import com.documind.error.EmailAlreadyUsedException;
import com.documind.error.InvalidCredentialsException;
import com.documind.security.JwtService;
import com.documind.user.UserAccount;
import com.documind.user.UserRepository;

@Service
public class AuthService {

	private final UserRepository users;
	private final PasswordEncoder passwordEncoder;
	private final JwtService tokens;
	private final Clock clock;
	private final String dummyHash;

	public AuthService(UserRepository users, PasswordEncoder passwordEncoder, JwtService tokens, Clock clock) {
		this.users = users;
		this.passwordEncoder = passwordEncoder;
		this.tokens = tokens;
		this.clock = clock;
		this.dummyHash = passwordEncoder.encode("documind-timing-placeholder");
	}

	@Transactional
	public AuthResult register(String email, String password) {
		String normalized = normalize(email);
		if (users.existsByEmail(normalized)) {
			throw new EmailAlreadyUsedException();
		}
		UserAccount user = new UserAccount(UUID.randomUUID(), normalized, passwordEncoder.encode(password),
				clock.instant());
		try {
			users.saveAndFlush(user);
		}
		catch (DataIntegrityViolationException ex) {
			throw new EmailAlreadyUsedException();
		}
		return new AuthResult(toResponse(user), tokens.sign(user.getId()));
	}

	@Transactional(readOnly = true)
	public AuthResult login(String email, String password) {
		UserAccount user = users.findByEmail(normalize(email)).orElse(null);
		String hash = user == null ? dummyHash : user.getPasswordHash();
		boolean matches = passwordEncoder.matches(password, hash);
		if (user == null || !matches) {
			throw new InvalidCredentialsException();
		}
		return new AuthResult(toResponse(user), tokens.sign(user.getId()));
	}

	@Transactional(readOnly = true)
	public UserResponse currentUser(UUID userId) {
		return users.findById(userId).map(AuthService::toResponse).orElseThrow(
				() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authentication required"));
	}

	private static UserResponse toResponse(UserAccount user) {
		return new UserResponse(user.getId(), user.getEmail());
	}

	static String normalize(String email) {
		return email.trim().toLowerCase(Locale.ROOT);
	}

	public record AuthResult(UserResponse user, String token) {
	}
}
