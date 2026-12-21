package com.budgeton.common.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import ch.qos.logback.classic.Level;
import ch.qos.logback.classic.Logger;
import ch.qos.logback.classic.spi.ILoggingEvent;
import ch.qos.logback.core.read.ListAppender;
import com.budgeton.common.exception.BusinessException;
import com.budgeton.common.exception.ErrorCode;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.support.StaticListableBeanFactory;
import org.mockito.ArgumentCaptor;
import org.mockito.Mockito;
import software.amazon.awssdk.core.exception.ApiCallAttemptTimeoutException;
import software.amazon.awssdk.core.exception.ApiCallTimeoutException;
import software.amazon.awssdk.core.exception.SdkClientException;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;
import software.amazon.awssdk.services.cognitoidentityprovider.model.AttributeType;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.DeleteUserResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserRequest;
import software.amazon.awssdk.services.cognitoidentityprovider.model.GetUserResponse;
import software.amazon.awssdk.services.cognitoidentityprovider.model.NotAuthorizedException;
import software.amazon.awssdk.services.cognitoidentityprovider.model.TooManyRequestsException;

// SDK 클라이언트를 가짜로 둔다. 실제 Cognito·네트워크를 쓰지 않는다.
class AwsCognitoClientTest {

	// sdk: 이메일 읽기(GetUser)용, deleteSdk: 삭제(DeleteUser) 전용. 둘이 섞이면 시험이 실패한다
	CognitoIdentityProviderClient sdk = mock(CognitoIdentityProviderClient.class);
	CognitoIdentityProviderClient deleteSdk = mock(CognitoIdentityProviderClient.class);
	AwsCognitoClient client = new AwsCognitoClient(sdk, provider(deleteSdk), false);

	static ObjectProvider<CognitoIdentityProviderClient> provider(CognitoIdentityProviderClient deleteSdk) {
		StaticListableBeanFactory beans = new StaticListableBeanFactory(
				deleteSdk == null ? Map.of() : Map.of("cognitoDeleteClient", deleteSdk));
		return beans.getBeanProvider(CognitoIdentityProviderClient.class);
	}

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

	@Test
	void 받은_토큰으로_DeleteUser를_부른다() {
		when(deleteSdk.deleteUser(any(DeleteUserRequest.class))).thenReturn(DeleteUserResponse.builder().build());

		client.deleteUser("token-1");

		ArgumentCaptor<DeleteUserRequest> request = ArgumentCaptor.forClass(DeleteUserRequest.class);
		Mockito.verify(deleteSdk).deleteUser(request.capture());
		assertThat(request.getValue().accessToken()).isEqualTo("token-1");
	}

	@Test
	void 삭제할_때_토큰이_거부되면_UNAUTHORIZED() {
		when(deleteSdk.deleteUser(any(DeleteUserRequest.class)))
				.thenThrow(NotAuthorizedException.builder().message("Access Token has been revoked").build());

		assertThatThrownBy(() -> client.deleteUser("token-1"))
				.isInstanceOfSatisfying(BusinessException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.UNAUTHORIZED));
	}

	@Test
	void 삭제할_때_Cognito_오류나_연결_실패는_EXTERNAL_CALL_FAILED() {
		when(deleteSdk.deleteUser(any(DeleteUserRequest.class)))
				.thenThrow(TooManyRequestsException.builder().message("slow down").build())
				.thenThrow(SdkClientException.create("connection refused"));

		for (int i = 0; i < 2; i++) {
			assertThatThrownBy(() -> client.deleteUser("token-1"))
					.isInstanceOfSatisfying(BusinessException.class,
							e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EXTERNAL_CALL_FAILED));
		}
	}

	@Test
	void 삭제는_삭제_전용_클라이언트만_쓰고_이메일_읽기는_기존_클라이언트만_쓴다() {
		when(deleteSdk.deleteUser(any(DeleteUserRequest.class))).thenReturn(DeleteUserResponse.builder().build());
		when(sdk.getUser(any(GetUserRequest.class)))
				.thenReturn(GetUserResponse.builder().userAttributes(attribute("email", "a@test.invalid")).build());

		client.deleteUser("token-1");
		Mockito.verifyNoInteractions(sdk);
		client.getUserAttributes("token-1");
		Mockito.verify(deleteSdk, Mockito.never()).getUser(any(GetUserRequest.class));
	}

	@Test
	void 삭제_전용_클라이언트가_없으면_기존_클라이언트로_바꿔_쓰지_않고_SDK_호출_없이_EXTERNAL_CALL_FAILED() {
		AwsCognitoClient withoutDeleter = new AwsCognitoClient(sdk, provider(null), false);

		assertThatThrownBy(() -> withoutDeleter.deleteUser("token-1"))
				.isInstanceOfSatisfying(BusinessException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EXTERNAL_CALL_FAILED));
		verifyNoInteractions(sdk, deleteSdk);
	}

	@Test
	void 삭제가_시간_초과되면_EXTERNAL_CALL_FAILED이고_결과_불명을_ERROR로_남긴다() {
		when(deleteSdk.deleteUser(any(DeleteUserRequest.class)))
				.thenThrow(ApiCallTimeoutException.create(10_000))
				.thenThrow(ApiCallAttemptTimeoutException.create(10_000));
		Logger logger = (Logger) LoggerFactory.getLogger(AwsCognitoClient.class);
		ListAppender<ILoggingEvent> logs = new ListAppender<>();
		logs.start();
		logger.addAppender(logs);
		try {
			for (int i = 0; i < 2; i++) {
				assertThatThrownBy(() -> client.deleteUser("secret-token-xyz"))
						.isInstanceOfSatisfying(BusinessException.class,
								e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EXTERNAL_CALL_FAILED));
			}
		} finally {
			logger.detachAppender(logs);
		}

		assertThat(logs.list).hasSize(2).allSatisfy(event -> {
			assertThat(event.getLevel()).isEqualTo(Level.ERROR);
			assertThat(event.getFormattedMessage()).contains("결과를 알 수 없어요").doesNotContain("secret-token-xyz");
		});
	}

	@Test
	void 삭제가_일반_SDK_오류로_실패하면_토큰을_로그에_남기지_않는다() {
		when(deleteSdk.deleteUser(any(DeleteUserRequest.class)))
				.thenThrow(SdkClientException.create("connection refused secret-token-xyz"));
		Logger logger = (Logger) LoggerFactory.getLogger(AwsCognitoClient.class);
		ListAppender<ILoggingEvent> logs = new ListAppender<>();
		logs.start();
		logger.addAppender(logs);
		try {
			assertThatThrownBy(() -> client.deleteUser("secret-token-xyz")).isInstanceOf(BusinessException.class);
		} finally {
			logger.detachAppender(logs);
		}

		assertThat(logs.list).isNotEmpty().allSatisfy(event -> {
			assertThat(event.getFormattedMessage()).doesNotContain("secret-token-xyz");
			assertThat(event.getThrowableProxy()).isNull();
		});
	}

	@Test
	void 가짜_삭제가_켜져_있으면_Cognito를_부르지_않고_EXTERNAL_CALL_FAILED로_실패한다() {
		AwsCognitoClient fakeOn = new AwsCognitoClient(sdk, provider(deleteSdk), true);

		assertThatThrownBy(() -> fakeOn.deleteUser("token-1"))
				.isInstanceOfSatisfying(BusinessException.class,
						e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.EXTERNAL_CALL_FAILED));
		verifyNoInteractions(sdk, deleteSdk);
	}

	@Test
	void 가짜_삭제가_켜져_있어도_이메일_읽기는_그대로_된다() {
		when(sdk.getUser(any(GetUserRequest.class)))
				.thenReturn(GetUserResponse.builder().userAttributes(attribute("email", "a@test.invalid")).build());

		assertThat(new AwsCognitoClient(sdk, provider(deleteSdk), true).getUserAttributes("token-1").email()).isEqualTo("a@test.invalid");
	}
}
