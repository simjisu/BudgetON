package com.budgeton.common.config;

import com.budgeton.common.dto.ApiResultDto;
import com.budgeton.common.dto.ErrorResponseDto;
import com.budgeton.common.exception.ErrorCode;
import com.budgeton.common.security.CognitoAccessTokenValidator;
import com.budgeton.common.security.PublicApiBearerTokenResolver;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidators;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.security.web.util.matcher.OrRequestMatcher;
import org.springframework.security.web.util.matcher.RequestMatcher;
import org.springframework.util.StringUtils;
import tools.jackson.databind.json.JsonMapper;

/**
 * Cognito access token 검증. 여기서는 토큰만 확인하고 users 테이블은 보지 않는다.
 * 회원 조회는 @LoginUser를 쓰는 곳에서 한다.
 */
@Configuration
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http, JwtDecoder jwtDecoder, JsonMapper jsonMapper)
			throws Exception {
		PathPatternRequestMatcher.Builder path = PathPatternRequestMatcher.withDefaults();
		// API 설계서의 공개 API: CMN-01, PUB-01, ACC-01, ACC-02
		RequestMatcher publicApi = new OrRequestMatcher(List.of(
				path.matcher(HttpMethod.GET, "/api/health"),
				path.matcher(HttpMethod.GET, "/api/public-rooms/**"),
				path.matcher(HttpMethod.POST, "/api/accounts/find-id"),
				path.matcher(HttpMethod.POST, "/api/accounts/availability")));
		AuthenticationEntryPoint unauthorized = unauthorizedEntryPoint(jsonMapper);

		http
			.csrf(csrf -> csrf.disable())
			.sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers(publicApi).permitAll()
				// 연결만 열어 둔다. 토큰 검사는 WebSocket을 만들 때 CONNECT·SUBSCRIBE에서 따로 한다.
				.requestMatchers("/ws").permitAll()
				.anyRequest().authenticated())
			.exceptionHandling(handling -> handling.authenticationEntryPoint(unauthorized))
			.oauth2ResourceServer(server -> server
				.bearerTokenResolver(new PublicApiBearerTokenResolver(publicApi, jwtDecoder))
				.authenticationEntryPoint(unauthorized)
				.jwt(jwt -> jwt.decoder(jwtDecoder)));
		return http.build();
	}

	/** Cognito 설정이 비어 있으면 모든 토큰을 거절한다. 공개 키는 첫 요청 때 가져온다. */
	@Bean
	public JwtDecoder jwtDecoder(AwsProperties aws) {
		if (!StringUtils.hasText(aws.cognitoUserPoolId()) || !StringUtils.hasText(aws.cognitoClientId())) {
			return token -> {
				throw new BadJwtException("Cognito 설정이 비어 있습니다");
			};
		}
		String issuer = "https://cognito-idp.%s.amazonaws.com/%s".formatted(aws.region(), aws.cognitoUserPoolId());
		NimbusJwtDecoder decoder = NimbusJwtDecoder.withJwkSetUri(issuer + "/.well-known/jwks.json").build();
		decoder.setJwtValidator(tokenValidator(issuer, aws.cognitoClientId()));
		return decoder;
	}

	/** 만료·발급자 검사(Spring Security 기본) + Cognito access token 검사. 서명은 decoder가 확인한다. */
	static OAuth2TokenValidator<Jwt> tokenValidator(String issuer, String clientId) {
		return new DelegatingOAuth2TokenValidator<>(
				JwtValidators.createDefaultWithIssuer(issuer),
				new CognitoAccessTokenValidator(clientId));
	}

	private AuthenticationEntryPoint unauthorizedEntryPoint(JsonMapper jsonMapper) {
		return (request, response, exception) -> {
			ErrorCode code = ErrorCode.UNAUTHORIZED;
			response.setStatus(code.getStatus().value());
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			response.setCharacterEncoding(StandardCharsets.UTF_8.name());
			response.getWriter().write(jsonMapper.writeValueAsString(ApiResultDto.fail(
					new ErrorResponseDto(code.name(), code.getDefaultMessage(), List.of(), null, null))));
		};
	}

}
