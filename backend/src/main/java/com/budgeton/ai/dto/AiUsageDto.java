package com.budgeton.ai.dto;

/** AI 도우미 사용 횟수(03_DTO명세 AiUsageDto). remaining*는 0 아래로 내려가지 않는다. */
public record AiUsageDto(int usedToday, int usedMonth, int remainingToday, int remainingMonth,
		AiStopReason stopReason) {
}
