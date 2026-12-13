package com.documind.security;

import java.util.List;

import jakarta.servlet.DispatcherType;

import org.springframework.context.annotation.Bean;
import org.springframework.security.web.util.matcher.DispatcherTypeRequestMatcher;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import com.documind.config.CorsProperties;
import com.documind.error.ApiErrorWriter;

@Configuration
public class SecurityConfig {

	@Bean
	PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	@Bean
	CorsConfigurationSource corsConfigurationSource(CorsProperties properties) {
		String origin = properties.allowedOrigin();
		if (origin == null || origin.isBlank() || "*".equals(origin)) {
			throw new IllegalStateException("FRONTEND_ORIGIN must be a single origin");
		}
		CorsConfiguration cors = new CorsConfiguration();
		cors.setAllowedOrigins(List.of(origin));
		cors.setAllowedMethods(List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS"));
		cors.setAllowedHeaders(List.of("Content-Type", "Accept"));
		cors.setAllowCredentials(true);
		cors.setMaxAge(3600L);
		UrlBasedCorsConfigurationSource source = new UrlBasedCorsConfigurationSource();
		source.registerCorsConfiguration("/api/**", cors);
		return source;
	}

	@Bean
	SecurityFilterChain securityFilterChain(HttpSecurity http, JwtService tokens, AuthCookie cookies,
			ApiErrorWriter errors, RateLimitProperties rateLimits) throws Exception {
		JwtAuthenticationFilter jwt = new JwtAuthenticationFilter(tokens, cookies);
		http.csrf(AbstractHttpConfigurer::disable)
				.cors(Customizer.withDefaults())
				.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
				.anonymous(AbstractHttpConfigurer::disable)
				.exceptionHandling(handling -> handling.authenticationEntryPoint(errors::unauthorized)
						.accessDeniedHandler(errors::forbidden))
				.authorizeHttpRequests(auth -> auth
						.requestMatchers(new DispatcherTypeRequestMatcher(DispatcherType.ASYNC))
						.permitAll()
						.requestMatchers(HttpMethod.POST, "/api/auth/register", "/api/auth/login", "/api/auth/logout")
						.permitAll()
						.requestMatchers("/api/health", "/actuator/health", "/actuator/health/**").permitAll()
						.anyRequest().authenticated())
				.addFilterBefore(new RequestIdFilter(), UsernamePasswordAuthenticationFilter.class)
				.addFilterBefore(jwt, UsernamePasswordAuthenticationFilter.class)
				.addFilterAfter(new RateLimitFilter(rateLimits, errors), JwtAuthenticationFilter.class);
		return http.build();
	}
}
