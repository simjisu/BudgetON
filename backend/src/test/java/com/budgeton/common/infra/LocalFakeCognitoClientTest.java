package com.budgeton.common.infra;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import software.amazon.awssdk.services.cognitoidentityprovider.CognitoIdentityProviderClient;

// 로컬용 가짜 Cognito 삭제. 실제 Cognito·네트워크를 쓰지 않는다.
class LocalFakeCognitoClientTest {

	final AwsCognitoClient real = mock(AwsCognitoClient.class);
	final LocalFakeCognitoClient fake = new LocalFakeCognitoClient(real);

	final ApplicationContextRunner runner = new ApplicationContextRunner()
			.withBean(CognitoIdentityProviderClient.class, () -> mock(CognitoIdentityProviderClient.class))
			.withUserConfiguration(AwsCognitoClient.class, LocalFakeCognitoClient.class);

	@Test
	void 정보_읽기는_실제_클라이언트에_그대로_넘긴다() {
		CognitoUserAttributes attributes = new CognitoUserAttributes("a@test.invalid", "홍길동", "+821012345678", null);
		when(real.getUserAttributes("token")).thenReturn(attributes);

		assertThat(fake.getUserAttributes("token")).isSameAs(attributes);
	}

	@Test
	void 삭제는_실제_클라이언트를_부르지_않는다() {
		fake.deleteUser("token");

		verify(real, never()).deleteUser("token");
	}

	@Test
	void 설정이_켜져_있으면_CognitoClient_자리에_가짜가_들어간다() {
		runner.withPropertyValues("budgeton.local-fake-cognito-delete=true")
				.run(context -> assertThat(context.getBean(CognitoClient.class)).isInstanceOf(LocalFakeCognitoClient.class));
	}

	@Test
	void 설정이_꺼져_있거나_없으면_실제_클라이언트가_들어간다() {
		runner.withPropertyValues("budgeton.local-fake-cognito-delete=false").run(context -> {
			assertThat(context).doesNotHaveBean(LocalFakeCognitoClient.class);
			assertThat(context.getBean(CognitoClient.class)).isInstanceOf(AwsCognitoClient.class);
		});
		runner.run(context -> assertThat(context.getBean(CognitoClient.class)).isInstanceOf(AwsCognitoClient.class));
	}

}
