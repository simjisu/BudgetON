package com.budgeton.ai.dto;

import java.util.List;

/** AIC-01 AI 도우미 기록. recent: 답을 받은(DONE) 최근 12개. 동의를 꺼도 지난 기록은 준다. */
public record AiChatHistoryResponseDto(boolean consent, AiUsageDto usage, List<AiChatResponseDto> recent) {
}
