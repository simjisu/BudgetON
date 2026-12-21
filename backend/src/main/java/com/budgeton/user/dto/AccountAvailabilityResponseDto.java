package com.budgeton.user.dto;

/** false면 그 칸 밑에 '이미 가입된 이메일이에요' / '이미 다른 계정에서 쓰는 전화번호예요'를 보여 준다(AT-16) */
public record AccountAvailabilityResponseDto(boolean emailAvailable, boolean phoneAvailable) {
}
