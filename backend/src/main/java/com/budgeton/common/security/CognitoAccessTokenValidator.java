package com.budgeton.common.security;

import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.util.StringUtils;

/** Cognito access token인지 확인한다. 서명·만료·발급자 검사에 더해서 쓴다. */
public class CognitoAccessTokenValidator implements OAuth2TokenValidator<Jwt> {

	private final String clientId;

	public CognitoAccessTokenValidator(String clientId) {
		this.clientId = clientId;
	}

	@Override
	public OAuth2TokenValidatorResult validate(Jwt token) {
		boolean valid = StringUtils.hasText(clientId)
				&& "access".equals(token.getClaimAsString("token_use"))
				&& clientId.equals(token.getClaimAsString("client_id"))
				&& StringUtils.hasText(token.getSubject());
		return valid ? OAuth2TokenValidatorResult.success()
				: OAuth2TokenValidatorResult.failure(new OAuth2Error("invalid_token"));
	}

}
