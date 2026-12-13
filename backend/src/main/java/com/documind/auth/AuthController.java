package com.documind.auth;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import com.documind.security.AuthCookie;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final AuthService authService;
	private final AuthCookie cookies;

	public AuthController(AuthService authService, AuthCookie cookies) {
		this.authService = authService;
		this.cookies = cookies;
	}

	@PostMapping("/register")
	ResponseEntity<UserResponse> register(@Valid @RequestBody AuthRequest request, HttpServletRequest http,
			HttpServletResponse response) {
		AuthService.AuthResult result = authService.register(request.email(), request.password());
		cookies.write(http, response, result.token());
		return ResponseEntity.status(HttpStatus.CREATED).body(result.user());
	}

	@PostMapping("/login")
	UserResponse login(@Valid @RequestBody AuthRequest request, HttpServletRequest http, HttpServletResponse response) {
		AuthService.AuthResult result = authService.login(request.email(), request.password());
		cookies.write(http, response, result.token());
		return result.user();
	}

	@PostMapping("/logout")
	ResponseEntity<Void> logout(HttpServletRequest http, HttpServletResponse response) {
		cookies.clear(http, response);
		return ResponseEntity.noContent().build();
	}

	@GetMapping("/me")
	UserResponse me(@AuthenticationPrincipal UUID userId) {
		return authService.currentUser(userId);
	}
}
