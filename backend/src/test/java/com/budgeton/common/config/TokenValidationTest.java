package com.budgeton.common.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPublicKey;
import java.time.Instant;
import java.util.Date;
import java.util.function.Consumer;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;

// 시험용 열쇠로 직접 서명한 토큰으로 검증 규칙을 확인한다. 실제 Cognito와 DB가 필요 없다.
class TokenValidationTest {

	private static final String ISSUER = "https://cognito-idp.us-east-1.amazonaws.com/test-pool";

	private final KeyPair key = newKey();
	private final NimbusJwtDecoder decoder = decoder();

	@Test
	void 올바른_access_token은_통과한다() throws Exception {
		assertThat(decoder.decode(token(key, claims -> {
		})).getSubject()).isEqualTo("sub-1");
	}

	@Test
	void 서명_만료_발급자가_틀리면_거절한다() throws Exception {
		assertRejected(token(newKey(), claims -> {
		}));
		assertRejected(token(key, claims -> claims.expirationTime(Date.from(Instant.now().minusSeconds(3600)))));
		assertRejected(token(key, claims -> claims.issuer(ISSUER + "-other")));
	}

	@Test
	void token_use_client_id_sub가_틀리면_거절한다() throws Exception {
		assertRejected(token(key, claims -> claims.claim("token_use", "id")));
		assertRejected(token(key, claims -> claims.claim("token_use", null)));
		assertRejected(token(key, claims -> claims.claim("client_id", "other-client")));
		assertRejected(token(key, claims -> claims.claim("client_id", null)));
		assertRejected(token(key, claims -> claims.subject(null)));
		assertRejected(token(key, claims -> claims.subject(" ")));
	}

	@Test
	void Cognito_설정이_하나라도_비어_있으면_모든_토큰을_거절한다() throws Exception {
		String token = token(key, claims -> {
		});
		SecurityConfig config = new SecurityConfig();
		for (String[] ids : new String[][] { { "", "" }, { "test-pool", "" }, { "", "test-client" } }) {
			AwsProperties aws = new AwsProperties("us-east-1", "", ids[0], ids[1], null);
			assertThatThrownBy(() -> config.jwtDecoder(aws).decode(token)).isInstanceOf(BadJwtException.class);
		}
	}

	private void assertRejected(String token) {
		assertThatThrownBy(() -> decoder.decode(token)).isInstanceOf(JwtException.class);
	}

	private NimbusJwtDecoder decoder() {
		NimbusJwtDecoder result = NimbusJwtDecoder.withPublicKey((RSAPublicKey) key.getPublic()).build();
		result.setJwtValidator(SecurityConfig.tokenValidator(ISSUER, "test-client"));
		return result;
	}

	private static String token(KeyPair signingKey, Consumer<JWTClaimsSet.Builder> change) throws Exception {
		JWTClaimsSet.Builder claims = new JWTClaimsSet.Builder()
				.issuer(ISSUER)
				.subject("sub-1")
				.issueTime(new Date())
				.expirationTime(Date.from(Instant.now().plusSeconds(600)))
				.claim("token_use", "access")
				.claim("client_id", "test-client");
		change.accept(claims);
		SignedJWT jwt = new SignedJWT(new JWSHeader(JWSAlgorithm.RS256), claims.build());
		jwt.sign(new RSASSASigner(signingKey.getPrivate()));
		return jwt.serialize();
	}

	private static KeyPair newKey() {
		try {
			KeyPairGenerator generator = KeyPairGenerator.getInstance("RSA");
			generator.initialize(2048);
			return generator.generateKeyPair();
		} catch (Exception e) {
			throw new IllegalStateException(e);
		}
	}

}
