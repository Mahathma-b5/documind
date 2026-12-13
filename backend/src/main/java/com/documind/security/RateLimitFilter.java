package com.documind.security;

import java.io.IOException;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.documind.error.ApiErrorWriter;

import io.github.bucket4j.Bandwidth;
import io.github.bucket4j.Bucket;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

public class RateLimitFilter extends OncePerRequestFilter {

	private final RateLimitProperties limits;
	private final ApiErrorWriter errors;
	private final ConcurrentHashMap<String, Bucket> buckets = new ConcurrentHashMap<>();

	public RateLimitFilter(RateLimitProperties limits, ApiErrorWriter errors) {
		this.limits = limits;
		this.errors = errors;
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		String key = key(request);
		if (key == null) {
			chain.doFilter(request, response);
			return;
		}
		int perMinute = key.startsWith("login:") ? limits.loginPerMinute() : limits.chatPerMinute();
		Bucket bucket = buckets.computeIfAbsent(key, ignored -> newBucket(perMinute));
		var probe = bucket.tryConsumeAndReturnRemaining(1);
		if (probe.isConsumed()) {
			chain.doFilter(request, response);
			return;
		}
		long retryAfter = Math.max(1, TimeUnit.NANOSECONDS.toSeconds(probe.getNanosToWaitForRefill()));
		response.setHeader("Retry-After", Long.toString(retryAfter));
		errors.write(request, response, HttpStatus.TOO_MANY_REQUESTS, "Too many requests. Try again later.");
	}

	private String key(HttpServletRequest request) {
		if (!"POST".equalsIgnoreCase(request.getMethod())) {
			return null;
		}
		String path = request.getRequestURI();
		if ("/api/auth/login".equals(path)) {
			return "login:" + request.getRemoteAddr();
		}
		if ("/api/chat".equals(path) || "/api/chat/stream".equals(path)) {
			Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
			if (authentication != null && authentication.getPrincipal() instanceof UUID userId) {
				return "chat:" + userId;
			}
		}
		return null;
	}

	private static Bucket newBucket(int perMinute) {
		Bandwidth bandwidth = Bandwidth.builder().capacity(perMinute).refillGreedy(perMinute, Duration.ofMinutes(1)).build();
		return Bucket.builder().addLimit(bandwidth).build();
	}
}
