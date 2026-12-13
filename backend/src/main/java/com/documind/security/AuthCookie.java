package com.documind.security;

import java.time.Duration;

import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

import com.documind.config.JwtProperties;

import jakarta.servlet.http.Cookie;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

@Component
public class AuthCookie {

	private final String name;
	private final String secureMode;

	public AuthCookie(JwtProperties properties) {
		if (properties.cookieName() == null || properties.cookieName().isBlank()) {
			throw new IllegalStateException("app.jwt.cookie-name is required");
		}
		this.name = properties.cookieName();
		this.secureMode = properties.cookieSecure();
	}

	public String name() {
		return name;
	}

	public String read(HttpServletRequest request) {
		Cookie[] cookies = request.getCookies();
		if (cookies == null) {
			return null;
		}
		for (Cookie cookie : cookies) {
			if (name.equals(cookie.getName()) && !cookie.getValue().isBlank()) {
				return cookie.getValue();
			}
		}
		return null;
	}

	public void write(HttpServletRequest request, HttpServletResponse response, String token) {
		response.addHeader(HttpHeaders.SET_COOKIE, build(request, token, JwtService.LIFETIME).toString());
	}

	public void clear(HttpServletRequest request, HttpServletResponse response) {
		response.addHeader(HttpHeaders.SET_COOKIE, build(request, "", Duration.ZERO).toString());
	}

	private ResponseCookie build(HttpServletRequest request, String value, Duration maxAge) {
		return ResponseCookie.from(name, value)
				.httpOnly(true)
				.secure(secure(secureMode, request.getServerName()))
				.sameSite("Lax")
				.path("/")
				.maxAge(maxAge)
				.build();
	}

	static boolean secure(String mode, String serverName) {
		return switch (mode) {
			case "true" -> true;
			case "false" -> false;
			default -> !isLocalhost(serverName);
		};
	}

	static boolean isLocalhost(String serverName) {
		return "localhost".equalsIgnoreCase(serverName) || "127.0.0.1".equals(serverName) || "::1".equals(serverName);
	}
}
