package com.budgeton.common.infra;

/** Cognito 사용자 속성. 없는 속성은 null. phoneNumber는 Cognito 형식(+8210…) 그대로다. */
public record CognitoUserAttributes(String email, String name, String phoneNumber, String nickname) {
}
