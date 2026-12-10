package com.budgeton.user.dto;

import jakarta.validation.constraints.NotNull;

/** USR-07 AI 분석 동의 변경 */
public record AiConsentRequestDto(@NotNull Boolean consent) {
}
