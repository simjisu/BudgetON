package com.budgeton.common.security;

/** 로그인한 회원. 컨트롤러에서 @LoginUser CurrentUser로 받는다. */
public record CurrentUser(Long userId, String cognitoSub, String accessToken) {

	/** 토큰이 로그에 남지 않게 한다. */
	@Override
	public String toString() {
		return "CurrentUser[userId=" + userId + "]";
	}

}
