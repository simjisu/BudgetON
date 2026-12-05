package com.budgeton.common.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.server.resource.web.BearerTokenResolver;
import org.springframework.security.oauth2.server.resource.web.DefaultBearerTokenResolver;
import org.springframework.security.web.util.matcher.RequestMatcher;

/** 공개 API에서만 만료·잘못된 토큰을 없는 것으로 본다. 그 밖의 주소는 그대로 거절된다. */
public class PublicApiBearerTokenResolver implements BearerTokenResolver {

	private final BearerTokenResolver delegate = new DefaultBearerTokenResolver();
	private final RequestMatcher publicApi;
	private final JwtDecoder jwtDecoder;

	public PublicApiBearerTokenResolver(RequestMatcher publicApi, JwtDecoder jwtDecoder) {
		this.publicApi = publicApi;
		this.jwtDecoder = jwtDecoder;
	}

	@Override
	public String resolve(HttpServletRequest request) {
		if (!publicApi.matches(request)) {
			return delegate.resolve(request);
		}
		try {
			String token = delegate.resolve(request);
			if (token != null) {
				jwtDecoder.decode(token);
			}
			return token;
		} catch (OAuth2AuthenticationException | JwtException e) {
			return null;
		}
	}

}
