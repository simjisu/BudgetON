package com.budgeton.user.dto;

import jakarta.validation.constraints.AssertTrue;

/**
 * USR-01 가입 등록. 본문은 없어도 된다. 비어 있는(null) 값은 Cognito 속성으로 채운다(AT-03).
 * 이름·전화번호·닉네임 검증은 Cognito에서 읽은 값에도 같게 적용하려고 UserService.register에서 한다.
 */
public record UserRegisterRequestDto(
		String name,
		String phone,
		String nickname,
		/** 보내면 true만 허용 */
		@AssertTrue Boolean termsAgreed) {
}
