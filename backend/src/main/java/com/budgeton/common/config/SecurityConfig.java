package com.budgeton.common.config;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;

/**
 * 임시 보안 설정 (feature/server-init).
 * 지금은 /api/health만 열고 나머지는 막아 둔다.
 * Cognito 토큰 검증(OAuth2 Resource Server)과 공개 API(ACC-01·02, PUB-01)는
 * 공통 뼈대 작업(12/5까지, 심지수)에서 이 파일에 채운다.
 */
@Configuration
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http) throws Exception {
		http
			.csrf(csrf -> csrf.disable())
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/api/health").permitAll()
				.anyRequest().authenticated());
		return http.build();
	}

}
