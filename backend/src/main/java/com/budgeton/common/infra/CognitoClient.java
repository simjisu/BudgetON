package com.budgeton.common.infra;

/** Cognito 호출. 회원 본인의 access token으로 부른다(AT-09). */
public interface CognitoClient {

	/**
	 * Cognito GetUser로 이메일과 name·phone_number·nickname 속성을 읽는다(USR-01).
	 * 토큰이 거부되면 UNAUTHORIZED, 그 밖의 호출 실패는 EXTERNAL_CALL_FAILED.
	 */
	CognitoUserAttributes getUserAttributes(String accessToken);

	/**
	 * Cognito DeleteUser로 토큰 주인의 계정을 지운다(탈퇴, USR-10). 지우면 되돌릴 수 없다.
	 * 토큰이 거부되면 UNAUTHORIZED, 그 밖의 호출 실패는 EXTERNAL_CALL_FAILED.
	 */
	void deleteUser(String accessToken);
}
