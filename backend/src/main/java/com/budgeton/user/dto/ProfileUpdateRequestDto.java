package com.budgeton.user.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * USR-03 프로필 수정. 전화번호 형식(하이픈·공백을 뺀 숫자가 ^01\d{8,9}$)과 빈 닉네임 → null은
 * 하이픈을 뺀 뒤에 봐야 하므로 UserSettingService.updateProfile에서 한다.
 * 작성·관리: 장환희(심지수 승인).
 */
public record ProfileUpdateRequestDto(
		/** 0~12자. 빈 문자열은 null로 저장 */
		@Size(max = 12, message = "12자 이내로 입력해 주세요") String nickname,
		@NotNull(message = "필수 값입니다") @Size(min = 1, max = 20, message = "1~20자로 입력해 주세요") String name,
		@NotNull(message = "필수 값입니다") String phone) {
}
