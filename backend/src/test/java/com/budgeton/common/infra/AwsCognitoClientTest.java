package com.budgeton.common.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.NotAuthorizedException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.TooManyRequestsException;

// SDK 클라이언트를 가짜로 둔다. 실제 Cognito·네트워크를 쓰지 않는다.
class AwsCognitoClientTest {

	CognitoIdentityProviderClient sdk = mock(CognitoIdentityProviderClient.class);
	AwsCognitoClient client = new AwsCognitoClient(sdk);

	static AttributeType attribute(String name, String value) {
		return AttributeType.builder().name(name).value(value).build();
	}

	@Test
	void 받은_토큰으로_GetUser를_부르고_이메일과_속성을_꺼낸다() {
		when(sdk.getUser(any(GetUserRequest.class))).thenReturn(GetUserResponse.builder()
				.username("sub-1")
				.userAttributes(attribute("sub", "sub-1"), attribute("email", "a@test.invalid"),
						attribute("email_verified", "true"), attribute("name", "홍길동"),
						attribute("phone_number", "+821012345678"), attribute("nickname", "길동"))
				.build());

		CognitoUserAttributes result = client.getUserAttributes("token-1");

		assertThat(result).isEqualTo(new CognitoUserAttributes("a@test.invalid", "홍길동", "+821012345678", "길동"));
		ArgumentCaptor<GetUserRequest> request = ArgumentCaptor.forClass(GetUserRequest.class);
		Mockito.verify(sdk).getUser(request.capture());
		assertThat(request.getValue().accessToken()).isEqualTo("token-1");
	}

	@Test
	void 없는_속성은_null이다() {
		when(sdk.getUser(any(GetUserRequest.class))).thenReturn(GetUserResponse.builder()
				.userAttributes(attribute("email", "a@test.invalid")).build());

		assertThat(client.getUserAttributes("token-1"))
				.isEqualTo(new CognitoUserAttributes("a@test.invalid", null, null, null));
	}

	@Test
	void 토큰이_거부되면_UNAUTHORIZED() {
		when(sdk.getUser(any(GetUserRequest.class)))
				.thenThrow(NotAuthorizedException.builder().message("Access Token has been revoked").build());

		assertThatThrownBy(() -> client.getUserAttributes("token-1"))
				.isInstanceOfSatisfying(BusinessException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
	}

	@Test
	void Cognito_오류나_연결_실패는_EXTERNAL_CALL_FAILED() {
		when(sdk.getUser(any(GetUserRequest.class)))
				.thenThrow(TooManyRequestsException.builder().message("slow down").build())
				.thenThrow(SdkClientException.create("connection refused"));

		for (int i = 0; i < 2; i++) {
			assertThatThrownBy(() -> client.getUserAttributes("token-1"))
					.isInstanceOfSatisfying(BusinessException.class,
							e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EXTERNAL_CALL_FAILED));
		}
	}
}
