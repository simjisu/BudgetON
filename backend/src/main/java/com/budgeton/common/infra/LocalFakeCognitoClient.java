package com.budgeton.common.infra;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

/**
 * 로컬용 가짜 Cognito 삭제(budgeton.local-fake-cognito-delete=true일 때만). 탈퇴(USR-10)를 로컬에서 시험할 때
 * 실제 Cognito 계정이 지워지지 않게 한다. 정보 읽기는 실제 클라이언트에 그대로 넘기고, 삭제는 로그만 남긴다.
 * 배포 서버에서는 켜지지 않는다(LocalFakeCognitoDeleteGuard). 토큰은 로그에 남기지 않는다.
 */
@Component
@Primary
@ConditionalOnProperty(name = "budgeton.local-fake-cognito-delete", havingValue = "true")
public class LocalFakeCognitoClient implements CognitoClient {

	private static final Logger log = LoggerFactory.getLogger(LocalFakeCognitoClient.class);

	// CognitoClient로 받으면 자기 자신이 들어오므로 실제 클라이언트 클래스로 받는다
	private final AwsCognitoClient delegate;

	public LocalFakeCognitoClient(AwsCognitoClient delegate) {
		this.delegate = delegate;
	}

	@Override
	public CognitoUserAttributes getUserAttributes(String accessToken) {
		return delegate.getUserAttributes(accessToken);
	}

	@Override
	public void deleteUser(String accessToken) {
		log.info("로컬 가짜 Cognito 삭제: 실제 Cognito 계정은 지우지 않았어요");
	}

}
