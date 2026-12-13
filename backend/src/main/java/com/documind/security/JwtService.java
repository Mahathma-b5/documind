package com.documind.security;

import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.UUID;

import javax.crypto.SecretKey;

import org.springframework.stereotype.Service;

import com.documind.config.JwtProperties;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

@Service
public class JwtService {

	static final Duration LIFETIME = Duration.ofHours(1);

	private final SecretKey key;
	private final Clock clock;

	public JwtService(JwtProperties properties, Clock clock) {
		byte[] secret = requireSecret(properties.secret());
		this.key = Keys.hmacShaKeyFor(secret);
		this.clock = clock;
	}

	public String sign(UUID userId) {
		Instant issuedAt = clock.instant();
		return Jwts.builder()
				.subject(userId.toString())
				.issuedAt(Date.from(issuedAt))
				.expiration(Date.from(issuedAt.plus(LIFETIME)))
				.signWith(key, Jwts.SIG.HS256)
				.compact();
	}

	public UUID subject(String token) {
		String value = Jwts.parser()
				.verifyWith(key)
				.clock(() -> Date.from(clock.instant()))
				.build()
				.parseSignedClaims(token)
				.getPayload()
				.getSubject();
		return UUID.fromString(value);
	}

	private static byte[] requireSecret(String secret) {
		if (secret == null || secret.isBlank()) {
			throw new IllegalStateException("JWT_SECRET is required");
		}
		byte[] bytes = secret.getBytes(StandardCharsets.UTF_8);
		if (bytes.length < 32) {
			throw new IllegalStateException("JWT_SECRET must be at least 32 bytes");
		}
		return bytes;
	}
}
