package com.budgeton.ai.dto;

/** AI 도우미 입력란이 막힌 이유(04_코드값 AiStopReason). 쓸 수 있으면 AiUsageDto.stopReason은 null. */
public enum AiStopReason {
	DAILY,
	MONTHLY,
	CONSENT_OFF
}
