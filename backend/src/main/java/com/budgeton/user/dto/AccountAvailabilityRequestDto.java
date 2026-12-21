package com.budgeton.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * ACC-02 가입 전 중복 확인. 전화번호 형식(하이픈·공백을 뺀 숫자가 ^01\d{8,9}$)은
 * 하이픈을 뺀 뒤에 봐야 하므로 AccountLookupService에서 본다.
 */
public record AccountAvailabilityRequestDto(
		@NotNull(message = "필수 값입니다") @Email(message = "이메일 형식이 아니에요")
		@Size(max = 255, message = "255자 이하로 입력해 주세요") String email,
		@NotNull(message = "필수 값입니다") String phone) {
}
